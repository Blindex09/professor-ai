#!/usr/bin/env python3
import argparse
import asyncio
import glob
import json
import os
import shutil
import subprocess
import tempfile
import wave
from pathlib import Path


def find_ffmpeg():
    from_path = shutil.which("ffmpeg")
    if from_path:
        return from_path
    local_app = os.environ.get("LOCALAPPDATA", "")
    if local_app:
        pattern = os.path.join(
            local_app,
            "Microsoft",
            "WinGet",
            "Packages",
            "Gyan.FFmpeg*",
            "*",
            "bin",
            "ffmpeg.exe",
        )
        matches = glob.glob(pattern)
        if matches:
            return matches[0]
    for fixed in [r"C:\ffmpeg\bin\ffmpeg.exe", "/usr/bin/ffmpeg", "/usr/local/bin/ffmpeg"]:
        if os.path.exists(fixed):
            return fixed
    return None


def write_silent_wav(path, duration_seconds=3.5, sample_rate=22050):
    os.makedirs(os.path.dirname(os.path.abspath(path)), exist_ok=True)
    num_frames = max(1, int(duration_seconds * sample_rate))
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(b"\x00\x00" * num_frames)


def measure_wav_seconds(path):
    try:
        with wave.open(path, "rb") as wf:
            frames = wf.getnframes()
            rate = wf.getframerate()
            if rate > 0:
                return frames / float(rate)
    except Exception:
        pass
    return 3.5


def convert_audio(ffmpeg, src_path, dst_path):
    os.makedirs(os.path.dirname(os.path.abspath(dst_path)), exist_ok=True)
    if Path(src_path).resolve() == Path(dst_path).resolve():
        return True
    if not ffmpeg:
        shutil.copyfile(src_path, dst_path)
        return True
    cmd = [ffmpeg, "-y", "-i", src_path]
    if dst_path.lower().endswith(".wav"):
        cmd += ["-ar", "22050", "-ac", "1", "-c:a", "pcm_s16le", dst_path]
    else:
        cmd += ["-ar", "44100", "-ac", "2", "-c:a", "libmp3lame", "-q:a", "4", dst_path]
    proc = subprocess.run(cmd, capture_output=True, text=True, timeout=45)
    return proc.returncode == 0 and os.path.exists(dst_path) and os.path.getsize(dst_path) > 256


def format_rate_percent(rate_float):
    try:
        r = float(rate_float)
    except (TypeError, ValueError):
        r = 1.0
    r = max(0.7, min(1.5, r))
    pct = int(round((r - 1.0) * 100))
    return f"+{pct}%" if pct >= 0 else f"{pct}%"


def synthesize_elevenlabs_batch(items, voice_id, speed, ffmpeg):
    import urllib.request
    key = os.environ.get("ELEVENLABS_API_KEY", "").strip()
    if not key or not voice_id:
        raise RuntimeError("sem chave ou voz da ElevenLabs")
    with tempfile.TemporaryDirectory() as tmp:
        for idx, item in enumerate(items):
            out_path = item["output"]
            os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
            mp3_tmp = out_path if out_path.lower().endswith(".mp3") else os.path.join(tmp, f"el_{idx}.mp3")
            body = json.dumps({
                "text": item["text"][:2500],
                "model_id": "eleven_flash_v2_5",
                "language_code": "pt",
                "voice_settings": {"speed": max(0.7, min(1.2, float(speed or 1.0)))},
            }).encode("utf-8")
            req = urllib.request.Request(
                f"https://api.elevenlabs.io/v1/text-to-speech/{voice_id}?output_format=mp3_44100_64",
                data=body, headers={"xi-api-key": key, "Content-Type": "application/json"}, method="POST")
            with urllib.request.urlopen(req, timeout=30) as resp:
                data = resp.read()
            if len(data) < 512:
                raise RuntimeError("ElevenLabs retornou áudio vazio")
            with open(mp3_tmp, "wb") as fh:
                fh.write(data)
            if mp3_tmp != out_path and not convert_audio(ffmpeg, mp3_tmp, out_path):
                raise RuntimeError("ffmpeg falhou ao converter a voz da ElevenLabs")


async def synthesize_edge_tts_batch(items, neural_voice, rate_str, pitch_str, ffmpeg):
    import edge_tts

    with tempfile.TemporaryDirectory() as tmp:
        for idx, item in enumerate(items):
            out_path = item["output"]
            os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
            mp3_tmp = out_path if out_path.lower().endswith(".mp3") else os.path.join(tmp, f"edge_{idx}.mp3")
            communicate = edge_tts.Communicate(
                text=item["text"],
                voice=neural_voice,
                rate=rate_str,
                pitch=pitch_str,
            )
            await communicate.save(mp3_tmp)
            if not os.path.exists(mp3_tmp) or os.path.getsize(mp3_tmp) < 256:
                raise RuntimeError("edge-tts retornou áudio vazio")
            if mp3_tmp != out_path:
                if not convert_audio(ffmpeg, mp3_tmp, out_path):
                    raise RuntimeError("ffmpeg falhou ao converter áudio neural")


def synthesize_windows_sapi_batch(items, gender, hints, ffmpeg):
    used_voice = "silencioso"
    if os.name == "nt":
        with tempfile.TemporaryDirectory() as tmp:
            wav_items = []
            for idx, item in enumerate(items):
                wav_tmp = item["output"] if item["output"].lower().endswith(".wav") else os.path.join(tmp, f"sapi_{idx}.wav")
                os.makedirs(os.path.dirname(os.path.abspath(item["output"])), exist_ok=True)
                wav_items.append({"wav": wav_tmp, "target": item["output"], "text": item["text"]})

            manifest_path = os.path.join(tmp, "sapi_manifest.json")
            with open(manifest_path, "w", encoding="utf-8") as mf:
                json.dump(
                    {
                        "gender": gender or "male",
                        "hints": hints or [],
                        "items": [{"wav": x["wav"], "text": x["text"]} for x in wav_items],
                    },
                    mf,
                    ensure_ascii=False,
                )
            ps_script = os.path.join(tmp, "synth.ps1")
            ps_code = r"""
param([string]$ManifestPath)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Speech
$spec = Get-Content -Raw -Encoding UTF8 $ManifestPath | ConvertFrom-Json
$synth = New-Object System.Speech.Synthesis.SpeechSynthesizer
$synth.Rate = 0
$voices = @($synth.GetInstalledVoices() | Where-Object { $_.Enabled } | ForEach-Object { $_.VoiceInfo })
$ptVoices = @($voices | Where-Object { $_.Culture.Name -eq 'pt-BR' })
$chosen = $null
foreach ($hint in $spec.hints) {
    $match = $ptVoices | Where-Object { $_.Name -like "*$hint*" } | Select-Object -First 1
    if ($match) { $chosen = $match; break }
}
if (-not $chosen -and $spec.gender -eq 'female') {
    $chosen = $ptVoices | Where-Object { $_.Gender -eq 'Female' -or $_.Name -like '*Maria*' } | Select-Object -First 1
}
if (-not $chosen -and $spec.gender -ne 'female') {
    $chosen = $ptVoices | Where-Object { $_.Name -notlike '*Maria*' -and $_.Name -notlike '*Eloquence*' } | Select-Object -First 1
    if (-not $chosen) {
        $chosen = $ptVoices | Where-Object { $_.Name -notlike '*Maria*' } | Select-Object -First 1
    }
}
if (-not $chosen) {
    $chosen = $ptVoices | Select-Object -First 1
}
if ($chosen) {
    $synth.SelectVoice($chosen.Name)
    Write-Output ("USED_VOICE=" + $chosen.Name)
}
foreach ($item in $spec.items) {
    $synth.SetOutputToWaveFile($item.wav)
    $synth.Speak([string]$item.text)
    $synth.SetOutputToNull()
}
$synth.Dispose()
"""
            with open(ps_script, "w", encoding="utf-8") as pf:
                pf.write(ps_code)
            try:
                proc = subprocess.run(
                    ["powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", ps_script, manifest_path],
                    capture_output=True,
                    text=True,
                    timeout=90,
                )
                if proc.returncode == 0:
                    for line in proc.stdout.splitlines():
                        if line.startswith("USED_VOICE="):
                            used_voice = line.split("=", 1)[1].strip() or used_voice
            except Exception:
                pass

            for x in wav_items:
                if os.path.exists(x["wav"]) and os.path.getsize(x["wav"]) >= 512:
                    if x["wav"] != x["target"]:
                        convert_audio(ffmpeg, x["wav"], x["target"])

    for item in items:
        out_path = item["output"]
        if not os.path.exists(out_path) or os.path.getsize(out_path) < 256:
            word_count = max(6, len(item["text"].split()))
            dur = max(2.8, min(8.0, word_count * 0.4))
            if out_path.lower().endswith(".wav"):
                write_silent_wav(out_path, duration_seconds=dur)
            else:
                with tempfile.TemporaryDirectory() as tmp:
                    tmp_wav = os.path.join(tmp, "silent.wav")
                    write_silent_wav(tmp_wav, duration_seconds=dur)
                    convert_audio(ffmpeg, tmp_wav, out_path)
    return used_voice


def synthesize_batch(spec, default_output=None):
    ffmpeg = find_ffmpeg()
    gender = (spec.get("gender") or spec.get("teacherGender") or "male").strip().lower()
    neural_voice = (spec.get("neuralVoice") or "").strip()
    if not neural_voice:
        neural_voice = "pt-BR-FranciscaNeural" if gender == "female" else "pt-BR-AntonioNeural"
    neural_pitch = (spec.get("neuralPitch") or "+0Hz").strip()
    rate_str = format_rate_percent(spec.get("rate", 1.0))
    sapi_hints = spec.get("sapiHints") or []

    raw_items = spec.get("items")
    if not raw_items:
        text = (spec.get("text") or "").strip()
        if not text:
            raise ValueError("Nenhum texto informado para síntese de voz.")
        if not default_output:
            raise ValueError("Caminho de saída não informado.")
        items = [{"text": text, "output": default_output}]
    else:
        items = []
        for idx, it in enumerate(raw_items):
            txt = (it.get("text") or "").strip()
            out = (it.get("output") or "").strip()
            if txt and out:
                items.append({"text": txt, "output": out})
        if not items:
            raise ValueError("Lista de itens vazia para síntese de voz.")

    # Tier 0: voz da ElevenLabs (a mesma da conversa ao vivo), na voz do gênero do professor
    eleven_voice = (spec.get("elevenVoice") or "").strip()
    if eleven_voice and os.environ.get("PROFESSOR_AI_OFFLINE_MEDIA") != "1":
        try:
            synthesize_elevenlabs_batch(items, eleven_voice, spec.get("rate", 1.0), ffmpeg)
            total_dur = sum(measure_wav_seconds(x["output"]) for x in items if x["output"].lower().endswith(".wav"))
            return {
                "ok": True,
                "engine": "elevenlabs",
                "usedVoice": eleven_voice,
                "durationSeconds": round(total_dur, 2),
                "outputPath": str(Path(items[0]["output"]).resolve()),
            }
        except Exception:
            pass

    # Tier 1: Microsoft Edge Neural pt-BR voice (free, realistic human speech, no key)
    offline_mode = os.environ.get("PROFESSOR_AI_OFFLINE_MEDIA") == "1"
    if not offline_mode:
        try:
            asyncio.run(synthesize_edge_tts_batch(items, neural_voice, rate_str, neural_pitch, ffmpeg))
            total_dur = sum(measure_wav_seconds(x["output"]) for x in items if x["output"].lower().endswith(".wav"))
            return {
                "ok": True,
                "engine": "edge-tts-neural",
                "usedVoice": neural_voice,
                "durationSeconds": round(total_dur, 2),
                "outputPath": str(Path(items[0]["output"]).resolve()),
            }
        except Exception:
            pass

    # Tier 2: Windows SAPI offline fallback (+ silent WAV if needed)
    used_voice = synthesize_windows_sapi_batch(items, gender, sapi_hints, ffmpeg)
    total_dur = sum(measure_wav_seconds(x["output"]) for x in items if x["output"].lower().endswith(".wav"))
    return {
        "ok": True,
        "engine": "windows-sapi" if used_voice != "silencioso" else "silent-fallback",
        "usedVoice": used_voice,
        "durationSeconds": round(total_dur, 2),
        "outputPath": str(Path(items[0]["output"]).resolve()),
    }


def main():
    parser = argparse.ArgumentParser(description="Sintetizador de voz humana do Professor AI")
    parser.add_argument("--spec", required=True)
    parser.add_argument("--output", required=False, default="")
    args = parser.parse_args()

    with open(args.spec, "r", encoding="utf-8") as sf:
        spec = json.load(sf)

    result = synthesize_batch(spec, args.output or None)
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
