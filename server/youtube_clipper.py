#!/usr/bin/env python3
import argparse
import json
import os
import subprocess
import tempfile
from pathlib import Path

from synthesize_speech import find_ffmpeg


def candidate_info(entry):
    """Dados de um resultado da busca; quem julga se serve para a aula é o modelo (no servidor)."""
    if not isinstance(entry, dict):
        return None
    try:
        dur = float(entry.get("duration"))
    except (TypeError, ValueError):
        return None
    title = str(entry.get("title") or "").strip()
    url = str(entry.get("webpage_url") or "").strip()
    if dur < 15 or dur > 210 or not title or not url:
        return None
    return {
        "title": title,
        "channel": str(entry.get("channel") or entry.get("uploader") or "").strip(),
        "description": str(entry.get("description") or "")[:300],
        "duration": dur,
        "url": url,
    }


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

    best = spec.get("chosen")
    if not best:
        query = f"ytsearch5:{topic} {subject} {grade} aula curta em português"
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
        found = [candidate_info(e) for e in ((info or {}).get("entries") or [])]
        return {"ok": True, "matched": False, "candidates": [c for c in found if c]}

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
                ydl.download([best["url"]])
        except Exception:
            return {"ok": False, "matched": False, "reason": "download_failed"}

        candidates = list(Path(tmp).glob("yt_raw.*"))
        if not candidates:
            return {"ok": False, "matched": False, "reason": "downloaded_file_missing"}
        raw_file = str(candidates[0])

        dur = float(best.get("duration") or 60.0)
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
            "youtubeChannel": str(best.get("channel") or "YouTube Educacional").strip(),
            "youtubeUrl": str(best.get("url") or "").strip(),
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
