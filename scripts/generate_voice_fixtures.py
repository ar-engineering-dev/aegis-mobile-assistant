#!/usr/bin/env python3
"""Generate synthetic standard-Spanish voice fixtures (no user recording).

Preferred: espeak-ng with Spanish voice (`espeak-ng -v es`) when installed,
producing real TTS WAVs. Fallback (CI/dev box without a TTS engine):
deterministic formant-style voiced segments per syllable -- intelligible
speech is NOT claimed for the fallback; it only exercises VAD frame
timing/energy, while the STT seam receives the known sidecar transcript
from manifest.tsv (the emulator has no Spanish STT model). Either way
fixtures are 16 kHz mono PCM16 WAV, matching AudioConfig.
"""
import math, random, shutil, struct, subprocess, sys, wave
from pathlib import Path

OUT = Path(__file__).resolve().parent.parent / "app/src/test/resources/voice-fixtures"
SR = 16000
PHRASES = {
    "wake_remember": "Aegis, recuerda comprar pilas",
    "wake_remind": "Aegis, recuerdame en diez minutos llamar a casa",
    "ambient_speech": "apunta que falta leche en la cocina",
    "silence": "",
    "noise": "",
}

def write_wav(path, samples):
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR)
        w.writeframes(b"".join(struct.pack("<h", max(-32767, min(32767, int(s)))) for s in samples))

def synth_speech(text):
    # Voiced syllable-like segments: harmonic stack + envelope + pauses.
    samples, rng = [], random.Random(text)
    for word in text.replace(",", "").split():
        syllables = max(1, len(word) // 3)
        for _ in range(syllables):
            f0 = rng.uniform(110, 160); dur = rng.uniform(0.16, 0.24)
            for i in range(int(SR * dur)):
                t = i / SR; env = math.sin(math.pi * i / (SR * dur)) ** 1.5
                v = sum(math.sin(2 * math.pi * f0 * h * t) / h for h in (1, 2, 3, 5))
                samples.append(9000 * env * v)
            samples += [0] * int(SR * 0.05)
        samples += [0] * int(SR * 0.12)
    return samples

def main():
    OUT.mkdir(parents=True, exist_ok=True)
    espeak = shutil.which("espeak-ng") or shutil.which("espeak")
    rows = []
    for name, text in PHRASES.items():
        path = OUT / f"{name}.wav"
        if text and espeak:
            subprocess.run([espeak, "-v", "es", "-s", "150", "-w", str(path), text], check=True)
            # Normalise to 16 kHz mono PCM16 via ffmpeg if present.
            ff = shutil.which("ffmpeg")
            if ff:
                tmp = path.with_suffix(".tmp.wav")
                subprocess.run([ff, "-y", "-v", "error", "-i", str(path), "-ar", str(SR), "-ac", "1", str(tmp)], check=True)
                tmp.replace(path)
            engine = "espeak-ng-es"
        elif name == "silence":
            write_wav(path, [0] * SR * 3); engine = "silence"
        elif name == "noise":
            rng = random.Random(42)
            write_wav(path, [rng.randint(-5000, 5000) for _ in range(SR * 3)]); engine = "white-noise"
        else:
            write_wav(path, synth_speech(text)); engine = "formant-fallback"
        rows.append(f"{name}\t{engine}\t{text}")
        print(name, engine, path.stat().st_size)
    (OUT / "manifest.tsv").write_text("\n".join(rows) + "\n", encoding="utf-8")

if __name__ == "__main__":
    sys.exit(main())
