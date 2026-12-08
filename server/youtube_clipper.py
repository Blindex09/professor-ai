#!/usr/bin/env python3
import argparse
import json
import os
import re
import subprocess
import tempfile
import unicodedata
from pathlib import Path

from synthesize_speech import find_ffmpeg


def _norm(text):
    raw = str(text or "").lower()
    raw = unicodedata.normalize("NFD", raw)
    raw = "".join(ch for ch in raw if unicodedata.category(ch) != "Mn")
    return re.sub(r"[^a-z0-9]+", " ", raw).strip()


STOPWORDS = {
    "para", "como", "sobre", "entre", "mais", "menos", "muito", "pelo", "pela",
    "este", "esta", "esse", "essa", "isso", "aqui", "onde", "quando", "qual",
    "quais", "aula", "hoje", "escola", "materia", "disciplina", "professor",
    "professora", "duvida", "estudo", "estudar", "ensino", "fundamental",
    "medio", "serie", "video", "curto", "explicacao", "passo", "parte",
}

OFFTOPIC_BLOCKED_TERMS = {
    "minecraft", "roblox", "gameplay", "meme", "pegadinha", "react",
    "clipe oficial", "cortes podcast", "podcast", "tiktok", "shorts engracado",
    "free fire", "fortnite", "trollagem", "unboxing", "vlog", "musica oficial",
    "parodia", "trailer", "fifa",
}

EF_BLOCKED_PATTERNS = [
    r"\benem\b", r"\bvestibular(?:es)?\b", r"\bensino medio\b",
    r"\b(?:1a|2a|3a) serie\b", r"\bfisica\b", r"\bquimica\b", r"\bbiologia\b",
    r"\bfilosofia\b", r"\bsociologia\b", r"\bestequiometria\b",
    r"\blogaritmo(?:s)?\b", r"\btrigonometria\b", r"\bcinematica\b",
    r"\bmru\b", r"\bmruv\b", r"\bmatrix(?:es)?\b", r"\bmitose\b", r"\bmeiose\b",
]

PRE9_BLOCKED_PATTERNS = [
    r"\b9o? ano\b", r"\bbhaskara\b", r"\bpitagoras\b",
    r"\bteorema de tales\b", r"\bmendel\b", r"\bhereditariedade\b",
    r"\blamarck\b", r"\bdarwin\b",
]

EDU_BONUS_TERMS = {
    "aula", "explicacao", "resumo", "educacao", "escola", "brasil escola",
    "mundo educacao", "khan academy", "professora", "professor", "dica",
    "aprenda", "matematica", "portugues", "ciencias", "historia", "geografia",
}


def _meaningful_tokens(text):
    tokens = []
    for tok in _norm(text).split():
        if len(tok) >= 4 and tok not in STOPWORDS and not tok.isdigit():
            if tok not in tokens:
                tokens.append(tok)
    return tokens


def score_and_filter_candidate(entry, grade, subject, topic_text):
    if not isinstance(entry, dict):
        return {"accepted": False, "score": -1, "reason": "invalid_entry"}

    duration = entry.get("duration")
    try:
        dur = float(duration)
    except (TypeError, ValueError):
        dur = 0.0
    if dur < 15 or dur > 210:
        return {"accepted": False, "score": -1, "reason": "duration_out_of_range"}

    title = str(entry.get("title") or "").strip()
    channel = str(entry.get("channel") or entry.get("uploader") or "").strip()
    description = str(entry.get("description") or "")[:300]
    if not title:
        return {"accepted": False, "score": -1, "reason": "missing_title"}

    combined_norm = f" {_norm(title)} {_norm(channel)} {_norm(description)} "
    cleaned_for_grade = combined_norm.replace(" educacao fisica ", " ").replace(" atividade fisica ", " ")

    for bad in OFFTOPIC_BLOCKED_TERMS:
        if f" {bad} " in combined_norm:
            return {"accepted": False, "score": -1, "reason": f"offtopic:{bad}"}

    grade_norm = _norm(grade)
    is_fundamental = any(f"{g}o ano" in grade_norm or f"{g} ano" in grade_norm for g in ["5", "6", "7", "8", "9"])
    is_pre9 = any(f"{g}o ano" in grade_norm or f"{g} ano" in grade_norm for g in ["5", "6", "7", "8"])

    if is_fundamental:
        for pat in EF_BLOCKED_PATTERNS:
            if re.search(pat, cleaned_for_grade):
                return {"accepted": False, "score": -1, "reason": "grade_lock_em"}
    if is_pre9:
        for pat in PRE9_BLOCKED_PATTERNS:
            if re.search(pat, cleaned_for_grade):
                return {"accepted": False, "score": -1, "reason": "grade_lock_9ano"}

    topic_tokens = _meaningful_tokens(topic_text)
    subj_tokens = _meaningful_tokens(subject)
    title_norm = f" {_norm(title)} "

    topic_hits = [tok for tok in topic_tokens if f" {tok} " in combined_norm]
    subj_hits = [tok for tok in subj_tokens if f" {tok} " in combined_norm]
    topic_phrase_norm = _norm(topic_text)
    exact_phrase = bool(topic_phrase_norm and len(topic_phrase_norm.split()) >= 2 and f" {topic_phrase_norm} " in combined_norm)

    if not exact_phrase:
        if len(topic_tokens) >= 2 and len(topic_hits) < 2:
            return {"accepted": False, "score": -1, "reason": "weak_topic_match"}
        if len(topic_tokens) == 1 and not (topic_hits and (subj_hits or topic_tokens[0] in title_norm)):
            return {"accepted": False, "score": -1, "reason": "weak_single_token_match"}
        if not topic_tokens and not subj_hits:
            return {"accepted": False, "score": -1, "reason": "no_subject_or_topic_match"}

    score = len(topic_hits) * 12 + len(subj_hits) * 8 + (20 if exact_phrase else 0)
    for edu in EDU_BONUS_TERMS:
        if f" {edu} " in combined_norm:
            score += 5
    if 30 <= dur <= 120:
        score += 10

    return {"accepted": True, "score": score, "reason": "ok", "duration": dur}


def search_and_clip_youtube(spec, output_path):
    if os.environ.get("PROFESSOR_AI_OFFLINE_MEDIA") == "1":
        return {"ok": False, "matched": False, "reason": "offline_mode"}

    ffmpeg = find_ffmpeg()
    if not ffmpeg:
        return {"ok": False, "matched": False, "reason": "no_ffmpeg"}

    try:
        import yt_dlp
    except ImportError:
        return {"ok": False, "matched": False, "reason": "no_yt_dlp"}

    grade = (spec.get("grade") or "").strip()
    subject = (spec.get("subject") or "").strip()
    topic = (spec.get("topic") or spec.get("title") or "").strip()
    if not topic:
        return {"ok": False, "matched": False, "reason": "missing_topic"}

    query = f"ytsearch5:{topic} {subject} aula curta em português"
    ydl_search_opts = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "extract_flat": False,
        "socket_timeout": 8,
        "noplaylist": True,
    }
    try:
        with yt_dlp.YoutubeDL(ydl_search_opts) as ydl:
            info = ydl.extract_info(query, download=False)
    except Exception:
        return {"ok": False, "matched": False, "reason": "search_failed"}

    entries = (info or {}).get("entries") or []
    best = None
    best_eval = None
    for entry in entries:
        ev = score_and_filter_candidate(entry, grade, subject, topic)
        if ev["accepted"] and (best_eval is None or ev["score"] > best_eval["score"]):
            best = entry
            best_eval = ev

    if not best or not best.get("webpage_url"):
        return {"ok": False, "matched": False, "reason": "no_matching_short_video"}

    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        raw_tpl = os.path.join(tmp, "yt_raw.%(ext)s")
        ydl_dl_opts = {
            "quiet": True,
            "no_warnings": True,
            "format": "best[height<=720][ext=mp4]/bestvideo[height<=720]+bestaudio/best[height<=720]",
            "outtmpl": raw_tpl,
            "socket_timeout": 10,
            "max_filesize": 28 * 1024 * 1024,
            "merge_output_format": "mp4",
        }
        try:
            with yt_dlp.YoutubeDL(ydl_dl_opts) as ydl:
                ydl.download([best["webpage_url"]])
        except Exception:
            return {"ok": False, "matched": False, "reason": "download_failed"}

        candidates = list(Path(tmp).glob("yt_raw.*"))
        if not candidates:
            return {"ok": False, "matched": False, "reason": "downloaded_file_missing"}
        raw_file = str(candidates[0])

        dur = float(best_eval.get("duration") or 60.0)
        clip_dur = min(dur, 60.0) if dur > 75.0 else dur
        cmd = [
            ffmpeg,
            "-y",
            "-i",
            raw_file,
        ]
        if dur > 75.0:
            cmd += ["-t", "60"]
        cmd += [
            "-vf",
            "scale='min(1280,iw)':-2",
            "-c:v",
            "libx264",
            "-profile:v",
            "baseline",
            "-level",
            "3.0",
            "-pix_fmt",
            "yuv420p",
            "-r",
            "24",
            "-c:a",
            "aac",
            "-ar",
            "44100",
            "-ac",
            "2",
            "-b:a",
            "96k",
            "-movflags",
            "+faststart",
            output_path,
        ]
        proc = subprocess.run(cmd, capture_output=True, text=True, timeout=45)
        if proc.returncode != 0 or not os.path.exists(output_path) or os.path.getsize(output_path) < 4096:
            return {"ok": False, "matched": False, "reason": "transcode_failed"}

        return {
            "ok": True,
            "matched": True,
            "source": "youtube",
            "youtubeTitle": str(best.get("title") or "").strip(),
            "youtubeChannel": str(best.get("channel") or best.get("uploader") or "YouTube Educacional").strip(),
            "youtubeUrl": str(best.get("webpage_url") or "").strip(),
            "durationSeconds": round(clip_dur, 1),
            "outputPath": str(Path(output_path).resolve()),
        }


def main():
    parser = argparse.ArgumentParser(description="Buscador rigoroso de vídeos curtos educativos no YouTube")
    parser.add_argument("--spec", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    with open(args.spec, "r", encoding="utf-8") as sf:
        spec = json.load(sf)

    result = search_and_clip_youtube(spec, args.output)
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
