#!/usr/bin/env python3
"""Desenha a figura da aula a partir da especificacao feita pelo MODELO de IA.

Este script nao decide nada sobre o conteudo: nao ha temas, palavras-chave nem desenhos prontos.
Ele so traduz formas simples (retangulo, circulo, linha, poligono, texto...) em PNG.
"""
import argparse
import json
import math
import os
import re
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

WIDTH = 1200
HEIGHT = 675
MAX_ITEMS = 160

FONT_BOLD = [r"C:\Windows\Fonts\segoeuib.ttf", r"C:\Windows\Fonts\arialbd.ttf",
             "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"]
FONT_REGULAR = [r"C:\Windows\Fonts\segoeui.ttf", r"C:\Windows\Fonts\arial.ttf",
                "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"]
_font_cache = {}
_COLOR = re.compile(r"^#[0-9a-fA-F]{6}$")


def font(bold, size):
    key = (bold, size)
    if key not in _font_cache:
        loaded = None
        for cand in (FONT_BOLD if bold else FONT_REGULAR):
            if os.path.exists(cand):
                try:
                    loaded = ImageFont.truetype(cand, size)
                    break
                except Exception:
                    continue
        _font_cache[key] = loaded or ImageFont.load_default()
    return _font_cache[key]


def num(value, default=0.0, lo=-5000.0, hi=5000.0):
    try:
        v = float(value)
    except (TypeError, ValueError):
        return default
    if math.isnan(v) or math.isinf(v):
        return default
    return max(lo, min(hi, v))


def color(value, default):
    if isinstance(value, str) and _COLOR.match(value.strip()):
        return value.strip()
    return default


def points_of(item):
    out = []
    for p in (item.get("points") or [])[:80]:
        if isinstance(p, (list, tuple)) and len(p) >= 2:
            out.append((num(p[0], 0, -100, WIDTH + 100), num(p[1], 0, -100, HEIGHT + 100)))
    return out


def draw_arrow_head(draw, x1, y1, x2, y2, fill, width):
    ang = math.atan2(y2 - y1, x2 - x1)
    size = max(12, width * 4)
    left = (x2 - size * math.cos(ang - 0.45), y2 - size * math.sin(ang - 0.45))
    right = (x2 - size * math.cos(ang + 0.45), y2 - size * math.sin(ang + 0.45))
    draw.polygon([(x2, y2), left, right], fill=fill)


def dashed_line(draw, x1, y1, x2, y2, fill, width):
    length = math.hypot(x2 - x1, y2 - y1)
    if length < 1:
        return
    dash, gap = 14, 9
    pos = 0.0
    while pos < length:
        end = min(length, pos + dash)
        draw.line([(x1 + (x2 - x1) * pos / length, y1 + (y2 - y1) * pos / length),
                   (x1 + (x2 - x1) * end / length, y1 + (y2 - y1) * end / length)], fill=fill, width=width)
        pos += dash + gap


def render_figure_image(fig):
    fig = fig or {}
    items = [i for i in (fig.get("items") or []) if isinstance(i, dict)][:MAX_ITEMS]
    if not items:
        raise ValueError("A figura nao tem nenhum item para desenhar.")
    bg = color(fig.get("background"), "#0f172a")
    default_ink = color(fig.get("ink"), "#ffffff")
    img = Image.new("RGB", (WIDTH, HEIGHT), bg)
    draw = ImageDraw.Draw(img)

    for item in items:
        kind = str(item.get("type") or "").lower()
        fill = color(item.get("fill"), None) if item.get("fill") else None
        stroke = color(item.get("stroke"), default_ink if not fill else None) if (item.get("stroke") or not fill) else None
        sw = int(num(item.get("strokeWidth"), 3, 1, 14))
        if kind == "rect":
            x, y = num(item.get("x")), num(item.get("y"))
            w, h = num(item.get("w"), 10, 1, WIDTH), num(item.get("h"), 10, 1, HEIGHT)
            r = int(num(item.get("radius"), 0, 0, 60))
            if r:
                draw.rounded_rectangle([(x, y), (x + w, y + h)], radius=r, fill=fill, outline=stroke, width=sw)
            else:
                draw.rectangle([(x, y), (x + w, y + h)], fill=fill, outline=stroke, width=sw)
        elif kind in ("circle", "ellipse"):
            cx, cy = num(item.get("cx")), num(item.get("cy"))
            rx = num(item.get("rx", item.get("r")), 20, 1, WIDTH)
            ry = num(item.get("ry", item.get("r")), 20, 1, WIDTH)
            draw.ellipse([(cx - rx, cy - ry), (cx + rx, cy + ry)], fill=fill, outline=stroke, width=sw)
        elif kind == "arc":
            cx, cy, r = num(item.get("cx")), num(item.get("cy")), num(item.get("r"), 40, 1, WIDTH)
            draw.arc([(cx - r, cy - r), (cx + r, cy + r)], num(item.get("start"), 0, -720, 720),
                     num(item.get("end"), 90, -720, 720), fill=stroke or fill or default_ink, width=sw)
        elif kind == "line":
            x1, y1, x2, y2 = (num(item.get(k)) for k in ("x1", "y1", "x2", "y2"))
            ink = stroke or fill or default_ink
            if item.get("dash"):
                dashed_line(draw, x1, y1, x2, y2, ink, sw)
            else:
                draw.line([(x1, y1), (x2, y2)], fill=ink, width=sw)
            if item.get("arrow"):
                draw_arrow_head(draw, x1, y1, x2, y2, ink, sw)
        elif kind == "polygon":
            pts = points_of(item)
            if len(pts) >= 3:
                draw.polygon(pts, fill=fill, outline=stroke if stroke else None)
                if stroke:
                    draw.line(pts + [pts[0]], fill=stroke, width=sw)
        elif kind == "polyline":
            pts = points_of(item)
            if len(pts) >= 2:
                draw.line(pts, fill=stroke or fill or default_ink, width=sw, joint="curve")
        elif kind == "text":
            text = str(item.get("text") or "")[:160]
            size = int(num(item.get("size"), 28, 14, 72))
            f = font(bool(item.get("bold")), size)
            x, y = num(item.get("x")), num(item.get("y"))
            anchor = {"center": "ms", "right": "rs"}.get(str(item.get("anchor") or "left"), "ls")   # y = linha de base, como no SVG
            ink = color(item.get("fill"), default_ink)
            for n, line in enumerate(text.split("\n")[:6]):
                draw.text((x, y + n * (size + 6)), line, font=f, fill=ink, anchor=anchor)

    return img


def render_figure(spec, output_path):
    img = render_figure_image(spec.get("figure"))
    os.makedirs(os.path.dirname(os.path.abspath(output_path)), exist_ok=True)
    img.save(output_path, "PNG")
    return {"ok": True, "outputPath": str(Path(output_path).resolve()), "width": WIDTH, "height": HEIGHT}


def main():
    parser = argparse.ArgumentParser(description="Desenha a figura da aula a partir da especificacao do modelo")
    parser.add_argument("--spec", required=True)
    parser.add_argument("--output", required=True)
    args = parser.parse_args()
    with open(args.spec, "r", encoding="utf-8") as sf:
        spec = json.load(sf)
    print(json.dumps(render_figure(spec, args.output), ensure_ascii=False))


if __name__ == "__main__":
    main()
