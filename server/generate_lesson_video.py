#!/usr/bin/env python3
import argparse
import json
import os
import shutil
import subprocess
import tempfile
import textwrap
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from generate_lesson_image import render_figure_image
from synthesize_speech import (
    find_ffmpeg,
    measure_wav_seconds,
    synthesize_batch,
    write_silent_wav,
)


WIDTH = 1280
HEIGHT = 720

FONT_CANDIDATES_BOLD = [
    r"C:\Windows\Fonts\segoeuib.ttf",
    r"C:\Windows\Fonts\arialbd.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]
FONT_CANDIDATES_REGULAR = [
    r"C:\Windows\Fonts\segoeui.ttf",
    r"C:\Windows\Fonts\arial.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
]


def load_font(candidates, size):
    for candidate in candidates:
        if os.path.exists(candidate):
            try:
                return ImageFont.truetype(candidate, size)
            except Exception:
                continue
    return ImageFont.load_default()


def _resolve_scene_bullets(scene):
    bullets = [str(b).strip() for b in (scene.get("bulletPoints") or []) if str(b).strip()]
    if not bullets and scene.get("narration"):
        bullets = textwrap.wrap(scene["narration"], width=42)[:4]
    return bullets[:4]


def dividir_legenda(texto, largura=56, linhas_por_quadro=3):
    """Divide a fala da cena em quadros de legenda de até 3 linhas, para aparecer inteira, trecho a trecho."""
    linhas = textwrap.wrap((texto or "").strip(), width=largura)
    return [linhas[i:i + linhas_por_quadro] for i in range(0, len(linhas), linhas_por_quadro)] or [[]]


def render_scene_frame(scene, idx, total, spec, out_png, reveal_count=4, caption_lines=None, caption_total=1):
    high_contrast = bool(spec.get("highContrast", False))
    bg_color = (0, 0, 0) if high_contrast else (15, 23, 42)
    bar_color = (18, 18, 18) if high_contrast else (30, 64, 175)
    card_fill = (16, 16, 16) if high_contrast else (30, 41, 59)
    card_outline = (255, 214, 0) if high_contrast else (71, 85, 105)
    accent_color = (255, 214, 0) if high_contrast else (254, 240, 138)
    line_color = (255, 214, 0) if high_contrast else (56, 189, 248)
    body_color = (255, 255, 255) if high_contrast else (226, 232, 240)

    img = Image.new("RGB", (WIDTH, HEIGHT), bg_color)
    draw = ImageDraw.Draw(img)

    draw.rectangle([(0, 0), (WIDTH, 76)], fill=bar_color)
    if high_contrast:
        draw.line([(0, 76), (WIDTH, 76)], fill=accent_color, width=3)
    font_meta = load_font(FONT_CANDIDATES_BOLD, 24)
    font_title = load_font(FONT_CANDIDATES_BOLD, 34 if high_contrast else 32)
    font_body = load_font(FONT_CANDIDATES_REGULAR, 25 if high_contrast else 23)
    font_small = load_font(FONT_CANDIDATES_BOLD, 19)

    subject = (spec.get("subject") or "Aula").strip()
    grade = (spec.get("grade") or "").strip()
    teacher_name = (spec.get("teacherName") or "Professor AI").strip()

    draw.text((36, 22), f"{subject}  •  {grade}", font=font_meta, fill=(255, 255, 255))
    bbox = draw.textbbox((0, 0), teacher_name, font=font_meta)
    tw = bbox[2] - bbox[0]
    draw.text((max(40, WIDTH - tw - 36), 22), teacher_name, font=font_meta, fill=accent_color)

    # Left chalkboard column (narration bullets revealed progressively)
    left_box = (34, 98, 724, HEIGHT - 268)
    draw.rounded_rectangle(
        [(left_box[0], left_box[1]), (left_box[2], left_box[3])],
        radius=18,
        fill=card_fill,
        outline=card_outline,
        width=3 if high_contrast else 2,
    )

    scene_title = (scene.get("title") or spec.get("title") or f"Parte {idx + 1}").strip()
    y = left_box[1] + 22
    for line in textwrap.wrap(scene_title, width=32)[:2]:
        draw.text((58, y), line, font=font_title, fill=accent_color if high_contrast else (255, 255, 255))
        y += 40

    draw.line([(58, y + 6), (left_box[2] - 24, y + 6)], fill=line_color, width=3)
    y += 24

    bullets = _resolve_scene_bullets(scene)
    visible_bullets = bullets[:max(1, min(len(bullets), reveal_count))]
    for b_idx, bullet in enumerate(visible_bullets):
        is_latest = b_idx == len(visible_bullets) - 1
        wrapped = textwrap.wrap(bullet, width=42)
        for line_i, line in enumerate(wrapped[:2]):
            prefix = "•  " if line_i == 0 else "   "
            text_col = accent_color if is_latest else body_color
            draw.text((62, y), prefix + line, font=font_body, fill=text_col)
            y += 32
        y += 8
        if y > left_box[3] - 32:
            break

    # Right illustration panel
    illus_box = (746, 98, WIDTH - 34, HEIGHT - 268)
    panel_w = illus_box[2] - illus_box[0]
    panel_h = illus_box[3] - illus_box[1]
    figure = scene.get("figure")
    drawn = False
    if isinstance(figure, dict):
        try:
            fig_img = render_figure_image(figure)
            scale = min(panel_w / fig_img.width, panel_h / fig_img.height)   # mantem a proporcao (circulo continua circulo)
            new_w, new_h = max(1, int(fig_img.width * scale)), max(1, int(fig_img.height * scale))
            fig_img = fig_img.resize((new_w, new_h))
            draw.rectangle([(illus_box[0], illus_box[1]), (illus_box[2], illus_box[3])], fill=fig_img.getpixel((2, 2)))
            img.paste(fig_img, (illus_box[0] + (panel_w - new_w) // 2, illus_box[1] + (panel_h - new_h) // 2))
            draw.rounded_rectangle([(illus_box[0], illus_box[1]), (illus_box[2], illus_box[3])],
                                   radius=14, outline=accent_color, width=3)
            drawn = True
        except Exception:
            drawn = False
    if not drawn:
        # Sem figura do modelo: o painel mostra a descricao visual (tambem escrita pelo modelo), nunca um desenho pronto.
        draw.rounded_rectangle([(illus_box[0], illus_box[1]), (illus_box[2], illus_box[3])],
                               radius=14, fill=card_fill, outline=card_outline, width=2)
        ty = illus_box[1] + 20
        for line in textwrap.wrap((scene.get("visualNote") or scene_title), width=30)[:9]:
            draw.text((illus_box[0] + 18, ty), line, font=font_body, fill=body_color)
            ty += 34

    # Legenda sincronizada: o que o professor fala nesta cena aparece escrito (WCAG 1.2.2); a audiodescrição visual vai na voz
    # e no painel da figura.
    linhas = caption_lines if caption_lines is not None else dividir_legenda(scene.get("narration") or scene.get("visualNote") or "")[0]
    if linhas:
        font_legenda = load_font(FONT_CANDIDATES_BOLD, 38)
        alto = 24 + 48 * len(linhas)
        topo = HEIGHT - 84 - alto
        draw.rounded_rectangle(
            [(34, topo), (WIDTH - 34, HEIGHT - 84)],
            radius=12,
            fill=(0, 0, 0) if high_contrast else card_fill,
            outline=accent_color,
            width=2,
        )
        for k, linha in enumerate(linhas):
            draw.text((52, topo + 10 + 48 * k), linha, font=font_legenda, fill=(255, 255, 255) if high_contrast else accent_color)

    draw.text((40, HEIGHT - 54), f"Cena {idx + 1} de {total}", font=font_small, fill=body_color if high_contrast else (148, 163, 184))
    bar_x0, bar_y0 = 210, HEIGHT - 46
    bar_x1, bar_y1 = WIDTH - 40, HEIGHT - 30
    draw.rounded_rectangle([(bar_x0, bar_y0), (bar_x1, bar_y1)], radius=8, fill=(38, 38, 38) if high_contrast else (51, 65, 85))
    sub_progress = ((idx + min(1.0, reveal_count / float(max(1, caption_total)))) / float(max(1, total)))
    progress_w = int(sub_progress * (bar_x1 - bar_x0))
    draw.rounded_rectangle([(bar_x0, bar_y0), (bar_x0 + max(16, progress_w), bar_y1)], radius=8, fill=line_color)

    img.save(out_png, "PNG")


def build_video(spec, output_path):
    ffmpeg = find_ffmpeg()
    if not ffmpeg:
        raise RuntimeError("ffmpeg não encontrado no computador para gerar o vídeo.")

    scenes = spec.get("scenes") or []
    if not scenes:
        raise ValueError("Nenhuma cena informada para gerar o vídeo.")

    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    include_audio_desc = bool(spec.get("includeAudioDescription", True))
    high_contrast = bool(spec.get("highContrast", False))

    with tempfile.TemporaryDirectory() as temp_dir:
        synth_items = []
        falas = []
        wav_paths = []
        for idx, scene in enumerate(scenes):
            wav_path = os.path.join(temp_dir, f"scene_{idx}.wav")
            narration = (scene.get("narration") or "").strip()
            visual_note = (scene["audioNote"] if "audioNote" in scene else scene.get("visualNote") or "").strip()
            spoken = narration
            if include_audio_desc and visual_note and visual_note.lower() not in narration.lower():
                fim = "" if spoken.endswith((".", "!", "?")) else "."
                spoken = f"{spoken}{fim} Descrição visual: {visual_note}" if spoken else visual_note
            if not spoken:
                spoken = scene.get("title") or "Aula do Professor AI"
            falas.append(spoken)
            synth_items.append({"text": spoken, "output": wav_path})
            wav_paths.append(wav_path)

        synth_result = synthesize_batch(
            {
                "gender": spec.get("teacherGender", "male"),
                "neuralVoice": spec.get("neuralVoice", ""),
                "neuralPitch": spec.get("neuralPitch", "+0Hz"),
                "sapiHints": spec.get("sapiHints", []),
                "elevenVoice": spec.get("elevenVoice", ""),
                "rate": 1.0,
                "items": synth_items,
            }
        )
        used_voice = synth_result.get("usedVoice") or "Professor AI"
        voice_engine = synth_result.get("engine") or "local"

        seg_paths = []
        total_duration = 0.0
        for idx, scene in enumerate(scenes):
            wav_path = wav_paths[idx]
            if not os.path.exists(wav_path) or os.path.getsize(wav_path) < 512:
                write_silent_wav(wav_path, duration_seconds=3.8)
            dur = max(2.0, measure_wav_seconds(wav_path))
            total_duration += dur

            bullets = _resolve_scene_bullets(scene)
            quadros = dividir_legenda(falas[idx] or scene.get("narration") or scene.get("visualNote") or "")
            steps = max(len(quadros), 2 if len(quadros) < 2 and bullets else len(quadros))
            pesos = [max(1, sum(len(l) for l in q)) for q in quadros]
            while len(pesos) < steps:
                pesos.append(1)
                quadros.append(quadros[-1])
            soma_pesos = float(sum(pesos))

            frame_list_path = os.path.join(temp_dir, f"frames_{idx}.txt")
            frame_paths = []
            with open(frame_list_path, "w", encoding="utf-8") as flf:
                for step_i in range(steps):
                    png_path = os.path.join(temp_dir, f"frame_{idx}_{step_i}.png")
                    render_scene_frame(
                        scene,
                        idx,
                        len(scenes),
                        spec,
                        png_path,
                        reveal_count=step_i + 1,
                        caption_lines=quadros[step_i],
                        caption_total=steps,
                    )
                    frame_paths.append(png_path)
                    escaped_png = png_path.replace("'", "'\\''")
                    flf.write(f"file '{escaped_png}'\n")
                    flf.write(f"duration {dur * pesos[step_i] / soma_pesos:.3f}\n")
                escaped_last = frame_paths[-1].replace("'", "'\\''")
                flf.write(f"file '{escaped_last}'\n")

            seg_path = os.path.join(temp_dir, f"seg_{idx}.mp4")
            fade_out_start = max(0.2, dur - 0.3)
            vf = (
                f"fps=24,format=yuv420p,"
                f"fade=t=in:st=0:d=0.25,"
                f"fade=t=out:st={fade_out_start:.2f}:d=0.25"
            )
            cmd = [
                ffmpeg,
                "-y",
                "-f",
                "concat",
                "-safe",
                "0",
                "-i",
                frame_list_path,
                "-i",
                wav_path,
                "-vf",
                vf,
                "-c:v",
                "libx264",
                "-pix_fmt",
                "yuv420p",
                "-profile:v",
                "baseline",
                "-level",
                "3.0",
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
                "-shortest",
                "-movflags",
                "+faststart",
                seg_path,
            ]
            proc = subprocess.run(cmd, capture_output=True, text=True, timeout=60)
            if proc.returncode != 0:
                raise RuntimeError(f"ffmpeg falhou na cena {idx + 1}: {proc.stderr[-300:]}")
            seg_paths.append(seg_path)

        if len(seg_paths) == 1:
            shutil.copyfile(seg_paths[0], output_path)
        else:
            concat_file = os.path.join(temp_dir, "concat.txt")
            with open(concat_file, "w", encoding="utf-8") as cf:
                for sp in seg_paths:
                    escaped = sp.replace("'", "'\\''")
                    cf.write(f"file '{escaped}'\n")
            concat_cmd = [
                ffmpeg,
                "-y",
                "-f",
                "concat",
                "-safe",
                "0",
                "-i",
                concat_file,
                "-c",
                "copy",
                "-movflags",
                "+faststart",
                output_path,
            ]
            proc = subprocess.run(concat_cmd, capture_output=True, text=True, timeout=60)
            if proc.returncode != 0:
                raise RuntimeError(f"ffmpeg falhou ao juntar cenas: {proc.stderr[-300:]}")

    return {
        "ok": True,
        "durationSeconds": round(total_duration, 1),
        "usedVoice": used_voice,
        "voiceEngine": voice_engine,
        "outputPath": str(Path(output_path).resolve()),
    }


def main():
    parser = argparse.ArgumentParser(description="Gerador de vídeo educativo do Professor AI")
    parser.add_argument("--spec", required=True, help="Caminho para JSON com cenas do vídeo")
    parser.add_argument("--output", required=True, help="Caminho do MP4 de saída")
    args = parser.parse_args()

    with open(args.spec, "r", encoding="utf-8") as sf:
        spec = json.load(sf)

    result = build_video(spec, args.output)
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
