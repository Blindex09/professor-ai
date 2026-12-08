#!/usr/bin/env python3
"""Persistent Brazilian Portuguese speech-to-text worker backed by faster-whisper."""

from __future__ import annotations

import argparse
import json
import os
import re
import sys


HALLUCINATION_PHRASES = {
    "obrigado por assistir",
    "obrigada por assistir",
    "obrigado por assistirem",
    "muito obrigado por assistir",
    "legendas pela comunidade",
    "legendas pela comunidade amara.org",
    "amara.org",
    "inscreva-se",
    "inscreva-se no canal",
    "deixe seu like",
    "curta e compartilhe",
    "subtitulos",
    "subtítulos",
    "tchau tchau"
}


def clean_transcript(raw_text: str, max_no_speech_prob: float, avg_logprob: float) -> str:
    text = re.sub(r"\s+", " ", (raw_text or "").strip())
    if not text:
        return ""
    norm = re.sub(r"[.,!?;:…\"'()\-]+$", "", text.lower()).strip()
    if norm in HALLUCINATION_PHRASES:
        return ""
    # Suppress single short guesses when Whisper thinks audio was silence/noise.
    if max_no_speech_prob >= 0.78 and len(norm.split()) <= 3:
        return ""
    if max_no_speech_prob >= 0.72 and avg_logprob <= -1.25:
        return ""
    return text


def load_model():
    from faster_whisper import WhisperModel

    threads = min(8, os.cpu_count() or 4)
    try:
        return WhisperModel(
            "small",
            device="cpu",
            compute_type="int8",
            cpu_threads=threads,
            local_files_only=True,
        )
    except Exception:
        return WhisperModel(
            "small",
            device="cpu",
            compute_type="int8",
            cpu_threads=threads,
        )


def transcribe_file(model, wav_path: str) -> dict:
    if not wav_path or not os.path.exists(wav_path):
        return {
            "ok": False,
            "error": "Arquivo de áudio não encontrado para transcrição.",
        }

    segments, _info = model.transcribe(
        wav_path,
        language="pt",
        beam_size=1,
        best_of=1,
        temperature=0.0,
        condition_on_previous_text=False,
        no_speech_threshold=0.65,
        vad_filter=True,
        vad_parameters={
            "min_silence_duration_ms": 450,
            "speech_pad_ms": 180,
        },
        initial_prompt=(
            "Estudante brasileiro conversando em português do Brasil com seu professor "
            "sobre matérias escolares como Matemática, Português, Ciências, História, Geografia, Física, Química e Biologia."
        ),
    )

    parts = []
    no_speech_probs = []
    logprobs = []
    for seg in segments:
        seg_text = (getattr(seg, "text", "") or "").strip()
        if seg_text:
            parts.append(seg_text)
        no_speech_probs.append(float(getattr(seg, "no_speech_prob", 0.0) or 0.0))
        logprobs.append(float(getattr(seg, "avg_logprob", -0.3) or -0.3))

    raw_text = " ".join(parts).strip()
    max_no_speech = max(no_speech_probs) if no_speech_probs else 1.0
    avg_logprob = (sum(logprobs) / len(logprobs)) if logprobs else -1.5
    text = clean_transcript(raw_text, max_no_speech, avg_logprob)
    return {
        "ok": True,
        "text": text,
        "speechDetected": bool(text),
        "noSpeechProb": round(max_no_speech, 4),
        "avgLogprob": round(avg_logprob, 4),
    }


def main() -> int:
    if hasattr(sys.stdin, "reconfigure"):
        sys.stdin.reconfigure(encoding="utf-8", errors="replace")
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")

    parser = argparse.ArgumentParser(add_help=False)
    parser.add_argument("--wav", default="")
    args, _unknown = parser.parse_known_args()

    try:
        model = load_model()
    except Exception as exc:
        msg = json.dumps({"ready": False, "error": f"Falha ao iniciar reconhecedor de voz: {exc}"}, ensure_ascii=False)
        print(msg, flush=True)
        return 1

    if args.wav:
        result = transcribe_file(model, args.wav)
        print(json.dumps(result, ensure_ascii=False), flush=True)
        return 0 if result.get("ok") else 1

    print(json.dumps({"ready": True}, ensure_ascii=False), flush=True)

    for raw_line in sys.stdin:
        line = raw_line.strip()
        if not line:
            continue
        req_id = None
        try:
            payload = json.loads(line)
            req_id = payload.get("id")
            wav_path = str(payload.get("wavPath") or "")
            res = transcribe_file(model, wav_path)
            res["id"] = req_id
        except Exception as exc:
            res = {
                "id": req_id,
                "ok": False,
                "error": str(exc),
            }
        print(json.dumps(res, ensure_ascii=False), flush=True)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
