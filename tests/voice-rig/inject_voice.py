"""Injeta um WAV (mono, 16-bit) no microfone do emulador via gRPC, em tempo real.
Uso: python inject_voice.py STUBS_DIR fala.wav [--lead 0.5] [--tail 6] [--port 8554]
Cada argumento extra: --wav2 outro.wav --gap 2.0 (fala 2 depois de uma pausa).
Imprime o instante (epoch) em que o ultimo audio de fala terminou.
"""
import sys, time, wave, argparse
ap = argparse.ArgumentParser()
ap.add_argument("stubs"); ap.add_argument("wav", nargs="+")
ap.add_argument("--lead", type=float, default=0.5)
ap.add_argument("--tail", type=float, default=8.0)
ap.add_argument("--gap", type=float, default=1.5, help="pausa entre WAVs")
ap.add_argument("--port", type=int, default=8554)
a = ap.parse_args()
sys.path.insert(0, a.stubs)
import grpc, emulator_controller_pb2 as pb, emulator_controller_pb2_grpc as rpc

RATE = 16000; STEP = 0.02; BYTES = int(RATE*STEP)*2
def pcm(path):
    w = wave.open(path); assert w.getnchannels()==1 and w.getsampwidth()==2
    d = w.readframes(w.getnframes()); r = w.getframerate()
    if r != RATE: raise SystemExit(f"{path}: precisa {RATE}Hz, tem {r}")
    return d
silence = lambda s: b"\0"*(int(RATE*s)*2)
data = silence(a.lead); marks = []
for i, p in enumerate(a.wav):
    if i: data += silence(a.gap)
    data += pcm(p); marks.append(len(data)/2/RATE)
data += silence(a.tail)
fmt = pb.AudioFormat(samplingRate=RATE, channels=pb.AudioFormat.Mono, format=pb.AudioFormat.AUD_FMT_S16)
t0 = [None]
def gen():
    t0[0] = time.time()
    for n, off in enumerate(range(0, len(data), BYTES)):
        wait = t0[0] + n*STEP - time.time()
        if wait > 0: time.sleep(wait)
        yield pb.AudioPacket(format=fmt, timestamp=int(time.time()*1e6), audio=data[off:off+BYTES])
ch = grpc.insecure_channel(f"127.0.0.1:{a.port}")
stub = rpc.EmulatorControllerStub(ch)
print("START", time.time(), flush=True)
stub.injectAudio(gen())
print("SPEECH_END_OFFSETS", marks, "start", t0[0], flush=True)
