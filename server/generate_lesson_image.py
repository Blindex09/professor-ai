#!/usr/bin/env python3
import argparse
import json
import os
import textwrap
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

from lesson_illustrator import (
    classify_visual_theme,
    draw_thematic_illustration,
)


WIDTH = 1200
HEIGHT = 675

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


def render_diagram(spec, output_path):
    high_contrast = bool(spec.get("highContrast", False))
    diagram_type = (spec.get("diagramType") or "esquema").strip().lower()
    elements = [e for e in (spec.get("elements") or []) if isinstance(e, dict)][:4]
    if not elements:
        elements = [
            {
                "label": spec.get("title") or "Ideia central",
                "detail": spec.get("highlight") or "Resumo organizado para estudar passo a passo.",
            }
        ]

    bg = (0, 0, 0) if high_contrast else (15, 23, 42)
    top_bar = (18, 18, 18) if high_contrast else (29, 78, 216)
    card_bg = (16, 16, 16) if high_contrast else (30, 41, 59)
    card_border = (255, 214, 0) if high_contrast else (56, 189, 248)
    title_color = (255, 214, 0) if high_contrast else (255, 255, 255)
    body_color = (255, 255, 255) if high_contrast else (226, 232, 240)
    accent_color = (255, 214, 0) if high_contrast else (254, 240, 138)
    stroke_w = 3 if high_contrast else 2

    img = Image.new("RGB", (WIDTH, HEIGHT), bg)
    draw = ImageDraw.Draw(img)

    font_header = load_font(FONT_CANDIDATES_BOLD, 22)
    font_title = load_font(FONT_CANDIDATES_BOLD, 34 if high_contrast else 30)
    font_box_title = load_font(FONT_CANDIDATES_BOLD, 23 if high_contrast else 21)
    font_box_body = load_font(FONT_CANDIDATES_REGULAR, 20 if high_contrast else 18)
    font_highlight = load_font(FONT_CANDIDATES_BOLD, 20)

    draw.rectangle([(0, 0), (WIDTH, 66)], fill=top_bar)
    if high_contrast:
        draw.line([(0, 66), (WIDTH, 66)], fill=card_border, width=3)

    subject = (spec.get("subject") or "Aula").strip()
    grade = (spec.get("grade") or "").strip()
    teacher = (spec.get("teacherName") or "Professor AI").strip()
    header_left = f"{subject}  •  {grade}" if grade else subject
    draw.text((34, 19), header_left, font=font_header, fill=(255, 255, 255))

    tb = draw.textbbox((0, 0), teacher, font=font_header)
    tw = tb[2] - tb[0]
    draw.text((max(36, WIDTH - tw - 34), 19), teacher, font=font_header, fill=accent_color)

    title = (spec.get("title") or "Esquema visual da aula").strip()
    y_cursor = 84
    for tline in textwrap.wrap(title, width=48)[:2]:
        draw.text((38, y_cursor), tline, font=font_title, fill=title_color)
        y_cursor += 38

    top_area = y_cursor + 12
    bottom_area = HEIGHT - 96

    # Left half: structured steps; Right half: real thematic educational illustration
    left_x0 = 36
    left_x1 = 684
    illus_box = (706, top_area, WIDTH - 36, bottom_area)

    all_text = " ".join(f"{e.get('label', '')} {e.get('detail', '')}" for e in elements)
    theme = classify_visual_theme(subject, title, all_text)
    draw_thematic_illustration(
        img,
        illus_box,
        theme,
        title=title,
        bullets=[e.get("label", "") for e in elements],
        high_contrast=high_contrast,
        progress_step=len(elements) - 1,
    )

    count = len(elements)
    row_gap = 12
    box_h = max(72, (bottom_area - top_area - row_gap * (count - 1)) // count)
    for i, elem in enumerate(elements):
        y0 = top_area + i * (box_h + row_gap)
        y1 = y0 + box_h
        draw.rounded_rectangle([(left_x0, y0), (left_x1, y1)], radius=14, fill=card_bg, outline=card_border, width=stroke_w)
        ey = y0 + 12
        lbl = f"{i + 1}. {(elem.get('label') or '').strip()}"
        draw.text((left_x0 + 16, ey), lbl[:44], font=font_box_title, fill=accent_color)
        ey += 28
        detail = (elem.get("detail") or "").strip()
        for line in textwrap.wrap(detail, width=52)[:2]:
            if ey > y1 - 24:
                break
            draw.text((left_x0 + 16, ey), line, font=font_box_body, fill=body_color)
            ey += 22
        if diagram_type == "fluxo" and i < count - 1:
            ax = (left_x0 + left_x1) // 2
            draw.line([(ax, y1), (ax, y1 + row_gap - 2)], fill=accent_color, width=3)

    highlight = (spec.get("highlight") or "").strip()
    if highlight:
        draw.rounded_rectangle([(36, HEIGHT - 76), (WIDTH - 36, HEIGHT - 22)], radius=12, fill=card_bg, outline=accent_color, width=2)
        htext = textwrap.shorten("Destaque: " + highlight, width=96, placeholder="...")
        draw.text((54, HEIGHT - 60), htext, font=font_highlight, fill=accent_color)

    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    img.save(output_path, "PNG")
    return {
        "ok": True,
        "outputPath": str(Path(output_path).resolve()),
        "width": WIDTH,
        "height": HEIGHT,
    }


def main():
    parser = argparse.ArgumentParser(description="Gerador de imagem/esquema escolar do Professor AI")
    parser.add_argument("--spec", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()

    with open(args.spec, "r", encoding="utf-8") as sf:
        spec = json.load(sf)

    result = render_diagram(spec, args.output)
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
