"""Worker persistente de voz neural (edge-tts): evita reiniciar o Python a cada frase.
Protocolo: uma linha JSON por pedido em stdin -> uma linha JSON por resposta em stdout.
Pedido:   {"id": 1, "text": "...", "voice": "pt-BR-AntonioNeural", "rate": "+0%", "pitch": "+0Hz", "output": "x.mp3"}
Resposta: {"id": 1, "ok": true} ou {"id": 1, "ok": false, "error": "..."}
"""
import asyncio
import json
import os
import sys


async def handle(line, out_lock):
    req = {}
    try:
        import edge_tts
        req = json.loads(line)
        out = req["output"]
        os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True)
        comm = edge_tts.Communicate(text=req["text"], voice=req["voice"],
                                    rate=req.get("rate", "+0%"), pitch=req.get("pitch", "+0Hz"))
        await comm.save(out)
        ok = os.path.exists(out) and os.path.getsize(out) >= 256
        resp = {"id": req.get("id"), "ok": ok}
        if not ok:
            resp["error"] = "audio vazio"
    except Exception as exc:  # noqa: BLE001
        resp = {"id": req.get("id"), "ok": False, "error": str(exc)[:300]}
    async with out_lock:
        sys.stdout.write(json.dumps(resp) + "\n")
        sys.stdout.flush()


async def main():
    loop = asyncio.get_running_loop()
    stdin = sys.stdin.buffer
    out_lock = asyncio.Lock()
    try:
        import edge_tts  # noqa: F401  (pre-carrega)
    except Exception:
        pass
    sys.stdout.write(json.dumps({"ready": True}) + "\n")
    sys.stdout.flush()
    tasks = set()
    while True:
        line = await loop.run_in_executor(None, stdin.readline)
        if not line:
            break
        line = line.decode("utf-8").strip()
        if not line:
            continue
        t = asyncio.create_task(handle(line, out_lock))
        tasks.add(t)
        t.add_done_callback(tasks.discard)


if __name__ == "__main__":
    asyncio.run(main())
