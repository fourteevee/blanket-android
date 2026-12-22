#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-or-later
"""
Build the app's sound and icon assets from the upstream Blanket files.

Every sound type gets its original loop plus derived variants. Derived
variants are rendered from two back-to-back copies of the loop and only the
second copy is kept, so filter and reverb state carries across the loop
point and the result still loops without a click.

Generated noises are synthesised in the frequency domain, which makes them
exactly periodic: they loop with no seam at all.

Requires: ffmpeg (with libvorbis), rsvg-convert, python3 + numpy.
Usage:    python3 tools/make_assets.py
"""

import shutil
import subprocess
import wave
from pathlib import Path

import numpy as np

ROOT = Path(__file__).resolve().parent.parent
UP = ROOT / "upstream"
ASSETS = ROOT / "app/src/main/assets/sounds"
RES = ROOT / "app/src/main/res"
TMP = ROOT / "build/asset-tmp"

RATE = 44100

# Filter chains for derived variants (applied to the doubled loop).
MUFFLED = "lowpass=f=700,lowpass=f=700"
DISTANT = (
    "lowpass=f=1800,highpass=f=80,"
    "aecho=0.8:0.7:60|130|210:0.35|0.25|0.15"
)
INSIDE = "lowpass=f=380,lowpass=f=380,bass=g=4"

# type -> list of (variant id, kind, arg)
# kind: "orig" copies the upstream file, "fx" applies a filter chain,
#       "thick" layers the loop with a half-period shifted copy of itself,
#       "noise" synthesises a noise with the given spectral exponent.
PLAN = {
    "birds": [("original", "orig", None), ("distant", "fx", DISTANT)],
    "boat": [("original", "orig", None), ("below-deck", "fx", INSIDE)],
    "city": [("original", "orig", None), ("window", "fx", MUFFLED),
             ("distant", "fx", DISTANT)],
    "coffee-shop": [("original", "orig", None), ("window", "fx", MUFFLED),
                    ("busy", "thick", None)],
    "fireplace": [("original", "orig", None), ("soft", "fx", MUFFLED),
                  ("roaring", "thick", None)],
    "rain": [("original", "orig", None), ("roof", "fx", MUFFLED),
             ("heavy", "thick", None), ("distant", "fx", DISTANT)],
    "storm": [("original", "orig", None), ("indoors", "fx", MUFFLED),
              ("distant", "fx", DISTANT)],
    "stream": [("original", "orig", None), ("distant", "fx", DISTANT)],
    "summer-night": [("original", "orig", None), ("window", "fx", MUFFLED)],
    "train": [("original", "orig", None), ("inside", "fx", INSIDE)],
    "waves": [("original", "orig", None), ("distant", "fx", DISTANT),
              ("rough", "thick", None)],
    "wind": [("original", "orig", None), ("indoors", "fx", MUFFLED),
             ("gusty", "thick", None)],
    "white-noise": [("original", "orig", None), ("generated", "noise", 0.0),
                    ("blue", "noise", 1.0), ("violet", "noise", 2.0)],
    "pink-noise": [("original", "orig", None), ("brown", "noise", -2.0),
                   ("deep-brown", "noise", -3.0), ("grey", "noise", "grey")],
}


def run(*cmd):
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL,
                   stderr=subprocess.PIPE)


def decode(path: Path) -> np.ndarray:
    """Decode any audio file to float32 stereo at RATE, shape (n, 2)."""
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-i", str(path), "-f", "f32le",
         "-ac", "2", "-ar", str(RATE), "-"],
        check=True, capture_output=True).stdout
    return np.frombuffer(raw, "<f4").reshape(-1, 2).copy()


def ffilter(sig: np.ndarray, chain: str) -> np.ndarray:
    """Run a float32 stereo signal through an ffmpeg filter chain."""
    raw = subprocess.run(
        ["ffmpeg", "-v", "error", "-f", "f32le", "-ac", "2",
         "-ar", str(RATE), "-i", "-", "-af", chain, "-f", "f32le",
         "-ac", "2", "-ar", str(RATE), "-"],
        input=sig.astype("<f4").tobytes(), check=True,
        capture_output=True).stdout
    return np.frombuffer(raw, "<f4").reshape(-1, 2).copy()


def rms(sig: np.ndarray) -> float:
    return float(np.sqrt(np.mean(sig ** 2)))


def write(sig: np.ndarray, out: Path, quality: int, ref_rms=None):
    """Loudness-match to ref_rms (peak capped), then encode to Vorbis."""
    if ref_rms:
        sig = sig * (ref_rms / max(rms(sig), 1e-9))
    peak = float(np.max(np.abs(sig)))
    if peak > 0.97:
        sig = sig * (0.97 / peak)
    wav = TMP / f"{out.parent.name}-{out.stem}.wav"
    pcm = (np.clip(sig, -1, 1) * 32767).astype("<i2")
    with wave.open(str(wav), "wb") as w:
        w.setnchannels(2)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())
    run("ffmpeg", "-i", str(wav), "-c:a", "libvorbis", "-q:a",
        str(quality), "-y", str(out))


def make_fx(src: Path, chain: str, out: Path):
    sig = decode(src)
    n = len(sig)
    doubled = ffilter(np.concatenate([sig, sig]), chain)
    # Keep the second period exactly: its start already carries the
    # filter/reverb state left by the end of the first period.
    write(doubled[n:2 * n], out, 3, ref_rms=rms(sig) * 0.8)


def make_thick(src: Path, out: Path):
    sig = decode(src)
    shifted = np.roll(sig, len(sig) // 2, axis=0)
    write(sig + shifted, out, 4, ref_rms=rms(sig) * 1.25)


def make_noise(exponent, out: Path, seconds=20.0, seed=7):
    """Periodic coloured noise: power spectrum ~ f^exponent."""
    n = int(RATE * seconds)
    rng = np.random.default_rng(seed)
    freqs = np.fft.rfftfreq(n, 1 / RATE)
    f = np.maximum(freqs, 20.0)  # tame the sub-bass for red noises
    if exponent == "grey":
        # Rough inverse of the equal-loudness curve: boost lows and highs.
        amp = 1 + 6 * np.exp(-((np.log10(f) - 1.6) ** 2) / 0.3) \
            + 2 * np.exp(-((np.log10(f) - 4.1) ** 2) / 0.05)
        amp /= np.sqrt(f / 1000) ** 0.5
    else:
        amp = (f / 1000.0) ** (exponent / 2)
    amp[0] = 0
    chans = []
    for _ in range(2):
        phase = rng.uniform(0, 2 * np.pi, len(freqs))
        chans.append(np.fft.irfft(amp * np.exp(1j * phase), n))
    sig = np.stack(chans, axis=1)
    sig *= 0.5 / np.max(np.abs(sig))
    write(sig, out, 4, ref_rms=0.12)


def sounds():
    if ASSETS.exists():
        shutil.rmtree(ASSETS)
    TMP.mkdir(parents=True, exist_ok=True)
    for kind_id, variants in PLAN.items():
        src = UP / "sounds" / f"{kind_id}.ogg"
        dest = ASSETS / kind_id
        dest.mkdir(parents=True)
        for vid, kind, arg in variants:
            out = dest / f"{vid}.ogg"
            print(f"  {kind_id}/{vid}")
            if kind == "orig":
                # Re-encode at RATE so every variant shares one format.
                write(decode(src), out, 5)
            elif kind == "fx":
                make_fx(src, arg, out)
            elif kind == "thick":
                make_thick(src, out)
            elif kind == "noise":
                make_noise(arg, out)


def icons():
    out = RES / "drawable-nodpi"
    out.mkdir(parents=True, exist_ok=True)
    for svg in sorted((UP / "icons").glob("blanket-*-symbolic.svg")):
        name = svg.stem.replace("blanket-", "ic_sound_") \
            .replace("-symbolic", "").replace("-", "_")
        run("rsvg-convert", "-w", "144", "-h", "144", str(svg),
            "-o", str(out / f"{name}.png"))
    for density, size in [("mdpi", 48), ("hdpi", 72), ("xhdpi", 96),
                          ("xxhdpi", 144), ("xxxhdpi", 192)]:
        d = RES / f"mipmap-{density}"
        d.mkdir(parents=True, exist_ok=True)
        run("rsvg-convert", "-w", str(size), "-h", str(size),
            str(UP / "logo.svg"), "-o", str(d / "ic_launcher.png"))
    # Monochrome logo for the notification.
    run("rsvg-convert", "-w", "96", "-h", "96",
        str(UP / "com.rafaelmardojai.Blanket-symbolic.svg"),
        "-o", str(out / "ic_notification.png"))


if __name__ == "__main__":
    print("Sounds:")
    sounds()
    print("Icons:")
    icons()
    total = sum(p.stat().st_size for p in ASSETS.rglob("*.ogg"))
    print(f"Done, sound assets: {total / 1e6:.1f} MB")
