#!/usr/bin/env python3
import math
import os
import re
import unicodedata

from PIL import Image, ImageDraw, ImageFont


def _normalize(text):
    raw = str(text or "").lower()
    raw = unicodedata.normalize("NFD", raw)
    raw = "".join(ch for ch in raw if unicodedata.category(ch) != "Mn")
    return re.sub(r"[^a-z0-9]+", " ", raw).strip()


def load_font(candidates, size):
    for candidate in candidates:
        if os.path.exists(candidate):
            try:
                return ImageFont.truetype(candidate, size)
            except Exception:
                continue
    return ImageFont.load_default()


FONT_BOLD = [
    r"C:\Windows\Fonts\segoeuib.ttf",
    r"C:\Windows\Fonts\arialbd.ttf",
    "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf",
]


def classify_visual_theme(subject="", title="", text=""):
    norm_subj = _normalize(subject)
    hay = _normalize(f"{subject} {title} {text}")

    rules = [
        ("solar_system", ["sistema solar", "planeta", "eclipse", "fases da lua", "lua", "astronomia", "sol", "orbita", "estrela", "galaxia"]),
        ("water_cycle", ["ciclo da agua", "ciclo hidrologico", "evaporacao", "condensacao", "precipitacao", "chuva", "agua", "hidrografia", "efeito estufa", "clima", "atmosfera"]),
        ("cell_bio", ["celula", "mitose", "meiose", "dna", "rna", "genetica", "mendel", "evolucao", "darwin", "vacina", "virus", "bacteria", "ecossistema", "bioma", "fotossintese", "corpo humano", "digestorio", "respiratorio", "circulatorio", "sistema nervoso", "endocrino"]),
        ("atom_chem", ["atomo", "atomico", "molecula", "tabela periodica", "estequiometria", "reacao quimica", "acido", "base", "ionica", "covalente", "mistura", "substancia", "solucao", "ph"]),
        ("fractions", ["fracao", "fracoes", "porcentagem", "juros", "proporcao", "regra de tres", "decimal", "decimais", "razao", "divisao", "dinheiro"]),
        ("geometry", ["triangulo", "pitagoras", "tales", "angulo", "poligono", "circunferencia", "perimetro", "area", "volume", "geometria", "simetria", "quadrilatero"]),
        ("graph_func", ["funcao", "grafico", "equacao", "bhaskara", "parabola", "reta", "estatistica", "media", "mediana", "probabilidade", "logaritmo", "exponencial", "matriz", "progressao"]),
        ("physics_motion", ["newton", "cinematica", "mru", "mruv", "velocidade", "aceleracao", "forca", "energia", "eletricidade", "circuito", "calor", "temperatura", "optica", "espelho", "lente", "maquinas simples", "gravidade", "onda", "som", "luz"]),
        ("timeline_history", ["historia", "guerra", "revolucao", "imperio", "republica", "colonia", "independencia", "vargas", "ditadura", "idade media", "renascimento", "feudalismo", "escravidao", "iluminismo", "egito", "grecia", "roma"]),
        ("geography_map", ["geografia", "mapa", "cartografia", "continente", "oceano", "relevo", "populacao", "migracao", "globalizacao", "urbanizacao", "territorio", "brasil", "regioes", "europa", "asia", "africa", "america"]),
    ]

    for theme, keywords in rules:
        for kw in keywords:
            if f" {kw} " in f" {hay} ":
                return theme

    if "matematica" in norm_subj:
        return "graph_func"
    if "ciencias" in norm_subj or "biologia" in norm_subj:
        return "cell_bio"
    if "fisica" in norm_subj:
        return "physics_motion"
    if "quimica" in norm_subj:
        return "atom_chem"
    if "historia" in norm_subj:
        return "timeline_history"
    if "geografia" in norm_subj:
        return "geography_map"
    return "literature_lang"


def _draw_solar_system(draw, box, c, step):
    x0, y0, x1, y1 = box
    cx = (x0 + x1) // 2
    cy = (y0 + y1) // 2
    w = x1 - x0
    h = y1 - y0
    # Stars
    for sx, sy in [(0.15, 0.16), (0.82, 0.18), (0.2, 0.8), (0.86, 0.74), (0.68, 0.14), (0.12, 0.45)]:
        px, py = int(x0 + w * sx), int(y0 + h * sy)
        draw.ellipse([(px - 2, py - 2), (px + 2, py + 2)], fill=c["white"])
    # Orbits
    for idx, factor in enumerate([0.24, 0.36, 0.46]):
        rx, ry = int(w * factor), int(h * factor * 0.68)
        col = c["accent"] if idx == (step % 3) else c["muted"]
        draw.ellipse([(cx - rx, cy - ry), (cx + rx, cy + ry)], outline=col, width=2)
    # Sun
    sun_r = max(18, min(w, h) // 9)
    draw.ellipse([(cx - sun_r, cy - sun_r), (cx + sun_r, cy + sun_r)], fill=c["warm"], outline=c["accent"], width=3)
    # Planets
    planets = [
        (0.24, 0.4, 9, c["coral"]),
        (0.36, 2.3, 13, c["primary"]),
        (0.46, -0.7, 15, c["secondary"]),
    ]
    for idx, (fac, angle, pr, pcol) in enumerate(planets):
        rx, ry = w * fac, h * fac * 0.68
        px = int(cx + rx * math.cos(angle + step * 0.35))
        py = int(cy + ry * math.sin(angle + step * 0.35))
        draw.ellipse([(px - pr, py - pr), (px + pr, py + pr)], fill=pcol, outline=c["white"], width=2)
        if idx == 2:
            draw.arc([(px - pr - 9, py - 6), (px + pr + 9, py + 6)], 0, 360, fill=c["accent"], width=2)


def _draw_water_cycle(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    # Sun top-right
    sx, sy = x1 - w // 5, y0 + h // 5
    draw.ellipse([(sx - 24, sy - 24), (sx + 24, sy + 24)], fill=c["warm"], outline=c["accent"], width=2)
    # Cloud top-left
    clx, cly = x0 + w // 3, y0 + h // 4
    for dx, dy, rr in [(-24, 6, 20), (0, -4, 26), (26, 6, 20)]:
        draw.ellipse([(clx + dx - rr, cly + dy - rr), (clx + dx + rr, cly + dy + rr)], fill=c["white"], outline=c["primary"], width=2)
    # Mountain left bottom
    draw.polygon([(x0 + 20, y1 - 36), (x0 + int(w * 0.28), y0 + int(h * 0.48)), (x0 + int(w * 0.54), y1 - 36)], fill=c["muted"], outline=c["white"])
    # Water lake right bottom
    draw.rounded_rectangle([(x0 + int(w * 0.42), y1 - 68), (x1 - 20, y1 - 24)], radius=14, fill=c["primary"], outline=c["accent"], width=2)
    # Rain drops
    for i in range(4):
        rx = clx - 24 + i * 16
        ry = cly + 32 + ((step * 8 + i * 7) % 24)
        draw.line([(rx, ry), (rx - 4, ry + 14)], fill=c["primary"], width=3)
    # Evaporation arrows up
    for i in range(2):
        ax = x0 + int(w * (0.64 + i * 0.14))
        ay_bot = y1 - 76
        ay_top = sy + 40
        col = c["accent"] if step % 2 == 0 else c["secondary"]
        draw.line([(ax, ay_bot), (ax, ay_top)], fill=col, width=3)
        draw.polygon([(ax, ay_top), (ax - 7, ay_top + 12), (ax + 7, ay_top + 12)], fill=col)
    draw.text((x0 + 24, y1 - 28), "Evaporação  •  Condensação  •  Chuva", font=font, fill=c["accent"])


def _draw_cell_bio(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
    rx, ry = int((x1 - x0) * 0.38), int((y1 - y0) * 0.34)
    draw.ellipse([(cx - rx, cy - ry), (cx + rx, cy + ry)], fill=c["panel"], outline=c["secondary"], width=4)
    # Nucleus
    nr = max(24, min(rx, ry) // 3)
    draw.ellipse([(cx - nr, cy - nr), (cx + nr, cy + nr)], fill=c["primary"], outline=c["accent"], width=3)
    draw.ellipse([(cx - nr // 3, cy - nr // 3), (cx + nr // 3, cy + nr // 3)], fill=c["accent"])
    # Organelles
    orgs = [(-0.55, -0.35), (0.55, -0.3), (-0.48, 0.42), (0.52, 0.38)]
    for i, (ox, oy) in enumerate(orgs):
        px, py = int(cx + rx * ox), int(cy + ry * oy)
        col = c["accent"] if i == (step % len(orgs)) else c["coral"]
        draw.rounded_rectangle([(px - 22, py - 10), (px + 22, py + 10)], radius=9, fill=col, outline=c["white"], width=2)
    draw.text((x0 + 24, y1 - 30), "Membrana  •  Núcleo  •  Organelas", font=font, fill=c["accent"])


def _draw_atom_chem(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2
    w, h = x1 - x0, y1 - y0
    rx, ry = int(w * 0.38), int(h * 0.16)
    for idx, angle_deg in enumerate([0, 60, 120]):
        pts = []
        rad = math.radians(angle_deg)
        for deg in range(0, 361, 10):
            t = math.radians(deg)
            ex = rx * math.cos(t)
            ey = ry * math.sin(t)
            px = cx + ex * math.cos(rad) - ey * math.sin(rad)
            py = cy + ex * math.sin(rad) + ey * math.cos(rad)
            pts.append((px, py))
        draw.line(pts, fill=c["primary"] if idx != step % 3 else c["accent"], width=2)
        t_el = math.radians(idx * 110 + step * 45)
        ex = rx * math.cos(t_el)
        ey = ry * math.sin(t_el)
        px = int(cx + ex * math.cos(rad) - ey * math.sin(rad))
        py = int(cy + ex * math.sin(rad) + ey * math.cos(rad))
        draw.ellipse([(px - 7, py - 7), (px + 7, py + 7)], fill=c["accent"], outline=c["white"], width=2)
    for dx, dy, col in [(-9, -6, c["coral"]), (9, -4, c["primary"]), (0, 8, c["coral"]), (-7, 7, c["primary"])]:
        draw.ellipse([(cx + dx - 10, cy + dy - 10), (cx + dx + 10, cy + dy + 10)], fill=col, outline=c["white"], width=1)
    draw.text((x0 + 24, y1 - 30), "Núcleo (prótons/nêutrons) + Elétrons", font=font, fill=c["accent"])


def _draw_fractions(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    cx = (x0 + x1) // 2
    cy = y0 + int(h * 0.42)
    r = max(44, min(w, h) // 4)
    total_slices = 4
    filled = ((step % 3) + 1)
    for i in range(total_slices):
        start = -90 + i * (360 / total_slices)
        end = start + (360 / total_slices)
        col = c["accent"] if i < filled else c["panel"]
        draw.pieslice([(cx - r, cy - r), (cx + r, cy + r)], start, end, fill=col, outline=c["white"], width=3)
    # Bar below
    bx0, by0 = x0 + 36, y1 - 76
    bw = (x1 - x0) - 72
    seg_w = bw // total_slices
    for i in range(total_slices):
        sx0 = bx0 + i * seg_w
        col = c["primary"] if i < filled else c["panel"]
        draw.rectangle([(sx0, by0), (sx0 + seg_w - 4, by0 + 28)], fill=col, outline=c["white"], width=2)
    draw.text((x0 + 36, y1 - 36), f"Partes destacadas: {filled} de {total_slices} ({int(filled * 100 / total_slices)}%)", font=font, fill=c["accent"])


def _draw_geometry(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    ax, ay = x0 + int(w * 0.2), y1 - int(h * 0.24)
    bx, by = x1 - int(w * 0.2), ay
    cx, cy = ax, y0 + int(h * 0.22)
    draw.polygon([(ax, ay), (bx, by), (cx, cy)], fill=c["panel"], outline=c["primary"], width=4)
    draw.rectangle([(ax, ay - 22), (ax + 22, ay)], outline=c["accent"], width=3)
    draw.text((ax - 22, (ay + cy) // 2 - 12), "a", font=font, fill=c["accent"])
    draw.text(((ax + bx) // 2 - 6, ay + 10), "b", font=font, fill=c["accent"])
    draw.text(((bx + cx) // 2 + 12, (by + cy) // 2 - 14), "c", font=font, fill=c["secondary"])
    draw.text((x0 + 24, y1 - 30), "Ângulos, lados e medidas geométricas", font=font, fill=c["accent"])


def _draw_graph_func(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    ox, oy = x0 + 52, y1 - 56
    gx1, gy0 = x1 - 34, y0 + 34
    for gx in range(ox + 45, gx1, 45):
        draw.line([(gx, gy0), (gx, oy)], fill=c["grid"], width=1)
    for gy in range(gy0, oy, 40):
        draw.line([(ox, gy), (gx1, gy)], fill=c["grid"], width=1)
    draw.line([(ox, oy), (gx1, oy)], fill=c["white"], width=3)
    draw.line([(ox, oy), (ox, gy0)], fill=c["white"], width=3)
    pts = []
    span = max(1, gx1 - ox - 16)
    for i in range(0, 25):
        u = i / 24.0
        px = ox + 10 + int(u * span)
        val = 0.2 + 0.65 * (u if step % 2 == 0 else (4 * (u - 0.5) ** 2))
        py = oy - int(val * (oy - gy0 - 16))
        pts.append((px, py))
    draw.line(pts, fill=c["accent"], width=4)
    for idx in [4, 12, 20]:
        px, py = pts[idx]
        draw.ellipse([(px - 6, py - 6), (px + 6, py + 6)], fill=c["coral"], outline=c["white"], width=2)
    draw.text((x0 + 24, y1 - 30), "Eixos, variação e análise de valores", font=font, fill=c["accent"])


def _draw_physics_motion(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    w, h = x1 - x0, y1 - y0
    rx0, ry0 = x0 + 38, y1 - 56
    rx1, ry1 = x1 - 44, ry0
    tx, ty = rx1 - 24, y0 + int(h * 0.28)
    draw.polygon([(rx0, ry0), (rx1, ry1), (tx, ty)], fill=c["panel"], outline=c["primary"], width=3)
    t = 0.35 + (step % 3) * 0.14
    bx = int(rx0 + (tx - rx0) * t)
    by = int(ry0 + (ty - ry0) * t)
    draw.rounded_rectangle([(bx - 22, by - 30), (bx + 22, by + 2)], radius=6, fill=c["secondary"], outline=c["white"], width=2)
    draw.line([(bx + 22, by - 14), (bx + 76, by - 40)], fill=c["accent"], width=4)
    draw.text((bx + 42, by - 62), "Força", font=font, fill=c["accent"])
    draw.text((x0 + 24, y1 - 30), "Direção, movimento e energia", font=font, fill=c["accent"])


def _draw_timeline_history(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    cy = (y0 + y1) // 2
    lx0, lx1 = x0 + 46, x1 - 46
    draw.line([(lx0, cy), (lx1, cy)], fill=c["primary"], width=5)
    labels = ["Origem", "Fatos", "Consequências"]
    for i in range(3):
        nx = lx0 + int(i * (lx1 - lx0) / 2)
        active = i <= (step % 3)
        col = c["accent"] if active else c["panel"]
        draw.ellipse([(nx - 20, cy - 20), (nx + 20, cy + 20)], fill=col, outline=c["white"], width=3)
        draw.text((nx - 32, cy + 32), labels[i], font=font, fill=c["white"] if active else c["muted"])
    draw.text((x0 + 24, y1 - 30), "Linha do tempo dos acontecimentos", font=font, fill=c["accent"])


def _draw_geography_map(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) // 2 - 20, (y0 + y1) // 2 - 10
    r = max(48, min(x1 - x0, y1 - y0) // 3)
    draw.ellipse([(cx - r, cy - r), (cx + r, cy + r)], fill=c["primary"], outline=c["white"], width=3)
    draw.ellipse([(cx - r // 2, cy - r), (cx + r // 2, cy + r)], outline=c["white"], width=1)
    draw.line([(cx - r, cy), (cx + r, cy)], fill=c["white"], width=1)
    draw.polygon([(cx - r // 3, cy - r // 2), (cx + r // 6, cy - r // 4), (cx, cy + r // 2), (cx - r // 2, cy + r // 6)], fill=c["secondary"], outline=c["accent"])
    # Compass right side
    comp_x, comp_y = x1 - 54, y0 + 54
    draw.ellipse([(comp_x - 24, comp_y - 24), (comp_x + 24, comp_y + 24)], outline=c["accent"], width=2)
    draw.polygon([(comp_x, comp_y - 18), (comp_x - 7, comp_y), (comp_x + 7, comp_y)], fill=c["coral"])
    draw.text((comp_x - 5, comp_y - 42), "N", font=font, fill=c["accent"])
    draw.text((x0 + 24, y1 - 30), "Território, regiões e orientação", font=font, fill=c["accent"])


def _draw_literature_lang(draw, box, c, step, font):
    x0, y0, x1, y1 = box
    cx, cy = (x0 + x1) // 2, (y0 + y1) // 2 - 8
    bw, bh = int((x1 - x0) * 0.72), int((y1 - y0) * 0.48)
    bx0, by0 = cx - bw // 2, cy - bh // 2
    draw.rounded_rectangle([(bx0, by0), (cx - 4, by0 + bh)], radius=10, fill=c["panel"], outline=c["primary"], width=3)
    draw.rounded_rectangle([(cx + 4, by0), (bx0 + bw, by0 + bh)], radius=10, fill=c["panel"], outline=c["accent"], width=3)
    for row in range(4):
        ly = by0 + 22 + row * 24
        if ly < by0 + bh - 16:
            draw.line([(bx0 + 16, ly), (cx - 18, ly)], fill=c["white"], width=3)
            col = c["accent"] if row == (step % 4) else c["secondary"]
            draw.line([(cx + 18, ly), (bx0 + bw - 16, ly)], fill=col, width=3)
    draw.text((x0 + 24, y1 - 30), "Ideias principais, sentido e expressão", font=font, fill=c["accent"])


def draw_thematic_illustration(img, box, theme, title="", bullets=None, high_contrast=False, progress_step=0):
    draw = ImageDraw.Draw(img)
    x0, y0, x1, y1 = box
    if high_contrast:
        c = {
            "bg": (8, 8, 8),
            "panel": (22, 22, 22),
            "primary": (255, 214, 0),
            "secondary": (255, 255, 255),
            "accent": (255, 214, 0),
            "warm": (255, 214, 0),
            "coral": (255, 255, 255),
            "white": (255, 255, 255),
            "muted": (180, 180, 180),
            "grid": (55, 55, 55),
        }
    else:
        c = {
            "bg": (15, 23, 42),
            "panel": (30, 41, 59),
            "primary": (56, 189, 248),
            "secondary": (52, 211, 153),
            "accent": (253, 224, 71),
            "warm": (251, 191, 36),
            "coral": (248, 113, 113),
            "white": (248, 250, 252),
            "muted": (148, 163, 184),
            "grid": (51, 65, 85),
        }

    draw.rounded_rectangle([(x0, y0), (x1, y1)], radius=18, fill=c["bg"], outline=c["primary"], width=2)
    font = load_font(FONT_BOLD, 17)

    if theme == "solar_system":
        _draw_solar_system(draw, box, c, progress_step)
    elif theme == "water_cycle":
        _draw_water_cycle(draw, box, c, progress_step, font)
    elif theme == "cell_bio":
        _draw_cell_bio(draw, box, c, progress_step, font)
    elif theme == "atom_chem":
        _draw_atom_chem(draw, box, c, progress_step, font)
    elif theme == "fractions":
        _draw_fractions(draw, box, c, progress_step, font)
    elif theme == "geometry":
        _draw_geometry(draw, box, c, progress_step, font)
    elif theme == "graph_func":
        _draw_graph_func(draw, box, c, progress_step, font)
    elif theme == "physics_motion":
        _draw_physics_motion(draw, box, c, progress_step, font)
    elif theme == "timeline_history":
        _draw_timeline_history(draw, box, c, progress_step, font)
    elif theme == "geography_map":
        _draw_geography_map(draw, box, c, progress_step, font)
    else:
        _draw_literature_lang(draw, box, c, progress_step, font)
