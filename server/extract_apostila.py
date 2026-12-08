import argparse
import json
import os
import subprocess
import sys
import tempfile

IMAGE_EXTENSIONS = {".jpg", ".jpeg", ".png", ".webp", ".bmp"}
MAX_PDF_OCR_PAGES = 12
MIN_PDF_TEXT_CHARS = 40
OCR_SCRIPT_PATH = os.path.join(os.path.dirname(os.path.abspath(__file__)), "ocr_windows.ps1")


def emit_error(message, code=1):
    sys.stdout.write(json.dumps({"ok": False, "error": message}, ensure_ascii=False))
    sys.exit(code)


def parse_pages(spec, total_pages):
    if not spec or not spec.strip():
        return list(range(total_pages))
    selected = set()
    for part in spec.split(","):
        token = part.strip()
        if not token:
            continue
        if "-" in token:
            pieces = token.split("-", 1)
            try:
                start = int(pieces[0].strip())
                end = int(pieces[1].strip())
            except ValueError:
                raise ValueError(f"Faixa de páginas inválida: {token}")
            if start < 1 or end < start:
                raise ValueError(f"Faixa de páginas inválida: {token}")
            for p in range(start, min(end, total_pages) + 1):
                selected.add(p - 1)
        else:
            try:
                page_num = int(token)
            except ValueError:
                raise ValueError(f"Número de página inválido: {token}")
            if page_num < 1:
                raise ValueError(f"Número de página inválido: {token}")
            if page_num <= total_pages:
                selected.add(page_num - 1)
    return sorted(selected)


def run_windows_ocr(image_path):
    if not os.path.isfile(OCR_SCRIPT_PATH):
        raise RuntimeError(f"Script OCR não encontrado: {OCR_SCRIPT_PATH}")

    cmd = [
        "powershell",
        "-NoProfile",
        "-ExecutionPolicy",
        "Bypass",
        "-File",
        OCR_SCRIPT_PATH,
        "-ImagePath",
        os.path.abspath(image_path),
    ]
    proc = subprocess.run(
        cmd,
        capture_output=True,
        text=True,
        encoding="utf-8",
        errors="replace",
        timeout=45,
    )
    raw = (proc.stdout or "").strip()
    if not raw:
        err_msg = (proc.stderr or "").strip() or f"código {proc.returncode}"
        raise RuntimeError(f"Falha no OCR do Windows: {err_msg}")
    try:
        parsed = json.loads(raw)
    except json.JSONDecodeError as exc:
        raise RuntimeError(f"Saída inválida do OCR do Windows: {exc}") from exc
    if not parsed.get("ok"):
        raise RuntimeError(parsed.get("error") or "Erro desconhecido ao ler texto da imagem.")
    return (parsed.get("text") or "").strip()


def extract_image(file_path):
    from PIL import Image, ImageOps  # type: ignore

    with Image.open(file_path) as raw_img:
        img = ImageOps.exif_transpose(raw_img).convert("RGB")
        width, height = img.size
        if width < 1000 and width > 0:
            scale = min(2.2, 1200.0 / float(width))
            img = img.resize((int(round(width * scale)), int(round(height * scale))), Image.Resampling.LANCZOS)
        elif width > 2200:
            scale = 2200.0 / float(width)
            img = img.resize((2200, max(1, int(round(height * scale)))), Image.Resampling.LANCZOS)

        fd, tmp_png = tempfile.mkstemp(prefix="prof-ai-ocr-", suffix=".png")
        os.close(fd)
        try:
            img.save(tmp_png, format="PNG")
            ocr_text = run_windows_ocr(tmp_png)
        finally:
            try:
                os.unlink(tmp_png)
            except OSError:
                pass

    return 1, 1, ocr_text, True


def extract_pdf(file_path, pages_spec):
    ocr_used = False
    try:
        import pymupdf  # type: ignore

        doc = pymupdf.open(file_path)
        try:
            total = len(doc)
            indices = parse_pages(pages_spec, total)
            chunks = []
            ocr_pages_done = 0
            for idx in indices:
                page_text = (doc[idx].get_text("text") or "").strip()
                if len(page_text) >= MIN_PDF_TEXT_CHARS:
                    chunks.append(f"[Página {idx + 1}]\n{page_text}")
                    continue

                if ocr_pages_done < MAX_PDF_OCR_PAGES:
                    fd, tmp_png = tempfile.mkstemp(prefix="prof-ai-pdf-ocr-", suffix=".png")
                    os.close(fd)
                    try:
                        pix = doc[idx].get_pixmap(dpi=220)
                        pix.save(tmp_png)
                        ocr_text = run_windows_ocr(tmp_png)
                    finally:
                        try:
                            os.unlink(tmp_png)
                        except OSError:
                            pass
                    ocr_pages_done += 1
                    if ocr_text:
                        ocr_used = True
                        if page_text:
                            chunks.append(f"[Página {idx + 1} (OCR)]\n{page_text}\n{ocr_text}")
                        else:
                            chunks.append(f"[Página {idx + 1} (OCR)]\n{ocr_text}")
                        continue

                if page_text:
                    chunks.append(f"[Página {idx + 1}]\n{page_text}")
            return total, len(indices), "\n\n".join(chunks), ocr_used
        finally:
            doc.close()
    except ImportError:
        from pypdf import PdfReader  # type: ignore

        reader = PdfReader(file_path)
        total = len(reader.pages)
        indices = parse_pages(pages_spec, total)
        chunks = []
        for idx in indices:
            page_text = reader.pages[idx].extract_text() or ""
            if page_text.strip():
                chunks.append(f"[Página {idx + 1}]\n{page_text.strip()}")
        return total, len(indices), "\n\n".join(chunks), False


def extract_docx(file_path):
    import docx  # type: ignore

    document = docx.Document(file_path)
    paragraphs = [p.text.strip() for p in document.paragraphs if p.text and p.text.strip()]
    return 1, 1, "\n\n".join(paragraphs), False


def extract_text_file(file_path):
    with open(file_path, "r", encoding="utf-8", errors="replace") as f:
        return 1, 1, f.read(), False


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")

    parser = argparse.ArgumentParser(description="Extrai texto de apostilas oficiais (PDF, DOCX, TXT, MD).")
    parser.add_argument("--file", required=True, help="Caminho do arquivo da apostila")
    parser.add_argument("--pages", default="", help="Faixa de páginas para PDF, ex: 1-15 ou 3,5-8")
    parser.add_argument("--max-chars", type=int, default=45000, help="Limite máximo de caracteres extraídos")
    args = parser.parse_args()

    file_path = os.path.abspath(args.file)
    if not os.path.isfile(file_path):
        emit_error(f"Arquivo não encontrado: {file_path}")

    ext = os.path.splitext(file_path)[1].lower()
    ocr_used = False
    try:
        if ext == ".pdf":
            pages_total, pages_extracted, raw_text, ocr_used = extract_pdf(file_path, args.pages)
        elif ext == ".docx":
            pages_total, pages_extracted, raw_text, ocr_used = extract_docx(file_path)
        elif ext in (".txt", ".md"):
            pages_total, pages_extracted, raw_text, ocr_used = extract_text_file(file_path)
        elif ext in IMAGE_EXTENSIONS:
            pages_total, pages_extracted, raw_text, ocr_used = extract_image(file_path)
        else:
            emit_error(f"Formato não suportado ({ext}). Use PDF, DOCX, TXT, MD ou foto (JPG, PNG, WEBP, BMP).")
            return
    except Exception as exc:
        emit_error(f"Falha ao extrair apostila: {exc}")
        return

    cleaned = raw_text.strip()
    if not cleaned:
        emit_error("Nenhum texto legível encontrado no arquivo ou na foto enviada. Tente uma imagem com boa iluminação e texto nítido.")

    max_chars = max(500, args.max_chars)
    truncated = len(cleaned) > max_chars
    final_text = cleaned[:max_chars] if truncated else cleaned

    sys.stdout.write(
        json.dumps(
            {
                "ok": True,
                "pagesTotal": pages_total,
                "pagesExtracted": pages_extracted,
                "charCount": len(final_text),
                "truncated": truncated,
                "ocrUsed": ocr_used,
                "text": final_text,
            },
            ensure_ascii=False,
        )
    )


if __name__ == "__main__":
    main()
