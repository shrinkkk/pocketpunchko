"""Generates PocketPunch's original starter kit.

Every sound is synthesised here from scratch, so the kit contains no third-party
recordings. Output: one mono 16-bit WAV per filled slot plus kit.json, which
lists each slot's kind and, for drum slots, the 16 slice boundaries.

Layout mirrors the device's factory state: melodic slots 1-4 and drum slots 9-12
are filled; 5-8 and 13-16 stay empty for the user's own samples.

Usage: python generate_starter_kit.py <output-dir>
Requires numpy and scipy. Deterministic: the same script always gives the same files.
"""

import json
import sys
from pathlib import Path

import numpy as np
from scipy.signal import butter, sosfilt

SR = 48_000
RNG = np.random.default_rng(33)
DRUM_PEAK = 0.89  # about -1 dBFS
MELODIC_PEAK = 0.71  # about -3 dBFS
EDGE_FADE_S = 0.003


# ---------------------------------------------------------------- building blocks

def t_axis(seconds):
    return np.arange(int(seconds * SR)) / SR


def env_exp(seconds, decay):
    """Exponential decay envelope; `decay` is the time to fall to ~37%."""
    return np.exp(-t_axis(seconds) / decay)


def noise(seconds):
    return RNG.uniform(-1.0, 1.0, int(seconds * SR))


def filt(x, kind, cutoff, order=2):
    sos = butter(order, cutoff, btype=kind, fs=SR, output="sos")
    return sosfilt(sos, x)


def sweep_sine(seconds, f_start, f_end, sweep_time):
    """Sine whose frequency falls exponentially from f_start towards f_end."""
    t = t_axis(seconds)
    freq = f_end + (f_start - f_end) * np.exp(-t / sweep_time)
    return np.sin(2 * np.pi * np.cumsum(freq) / SR)


def metallic(seconds, base=1.0):
    """Six detuned square waves, the classic analog cymbal source."""
    t = t_axis(seconds)
    ratios = np.array([205.3, 304.4, 369.6, 522.7, 540.0, 800.0]) * base
    return sum(np.sign(np.sin(2 * np.pi * f * t)) for f in ratios) / len(ratios)


def saturate(x, drive):
    return np.tanh(x * drive) / np.tanh(drive)


def crush(x, bits, hold):
    """Lower bit depth and sample rate for a dusty, lo-fi edge."""
    held = np.repeat(x[::hold], hold)[: len(x)]
    steps = 2 ** (bits - 1)
    return np.round(held * steps) / steps


def finish(x, peak):
    """Click-free edges, then normalise to `peak`."""
    fade = min(int(EDGE_FADE_S * SR), len(x) // 2)
    x = x.copy()
    x[:fade] *= np.linspace(0.0, 1.0, fade)
    x[-fade:] *= np.linspace(1.0, 0.0, fade)
    return x / (np.max(np.abs(x)) + 1e-12) * peak


# ---------------------------------------------------------------- drum voices

def kick(seconds=0.35, f_start=150, f_end=48, sweep=0.03, decay=0.12, click=0.4):
    body = sweep_sine(seconds, f_start, f_end, sweep) * env_exp(seconds, decay)
    tick = filt(noise(seconds), "highpass", 2000) * env_exp(seconds, 0.003) * click
    return body + tick


def snare(seconds=0.25, tone=190, tone_decay=0.05, noise_decay=0.08, snap=0.7):
    body = sweep_sine(seconds, tone * 1.5, tone, 0.01) * env_exp(seconds, tone_decay)
    rattle = filt(noise(seconds), "bandpass", [1500, 9000]) * env_exp(seconds, noise_decay)
    return body * (1 - snap) + rattle * snap


def clap(seconds=0.3, tail=0.09):
    t = t_axis(seconds)
    bursts = sum(np.where((t >= d) & (t < d + 0.008), 1.0, 0.0) for d in (0.0, 0.011, 0.023))
    shape = np.maximum(bursts, np.exp(-np.maximum(t - 0.03, 0) / tail) * (t >= 0.03))
    return filt(noise(seconds), "bandpass", [900, 3500]) * shape


def hat(seconds=0.09, decay=0.025, base=1.0):
    src = metallic(seconds, base) * 0.6 + noise(seconds) * 0.4
    return filt(src, "highpass", 7000, order=4) * env_exp(seconds, decay)


def cymbal(seconds=0.8, decay=0.3):
    src = metallic(seconds, 1.3) * 0.5 + noise(seconds) * 0.5
    return filt(src, "highpass", 5000, order=4) * env_exp(seconds, decay)


def tom(freq, seconds=0.3, decay=0.12):
    return sweep_sine(seconds, freq * 1.6, freq, 0.04) * env_exp(seconds, decay)


def rim(seconds=0.06):
    t = t_axis(seconds)
    ring = np.sin(2 * np.pi * 1700 * t) + 0.5 * np.sin(2 * np.pi * 480 * t)
    return ring * env_exp(seconds, 0.008)


def cowbell(seconds=0.25):
    t = t_axis(seconds)
    sq = np.sign(np.sin(2 * np.pi * 540 * t)) + np.sign(np.sin(2 * np.pi * 800 * t))
    return filt(sq, "bandpass", [600, 2500]) * env_exp(seconds, 0.07)


def shaker(seconds=0.12):
    t = t_axis(seconds)
    shape = np.minimum(t / 0.02, 1.0) * np.exp(-t / 0.035)
    return filt(noise(seconds), "highpass", 5500, order=4) * shape


def conga(freq, seconds=0.22):
    return sweep_sine(seconds, freq * 1.25, freq, 0.01) * env_exp(seconds, 0.06)


def clave(seconds=0.08):
    return np.sin(2 * np.pi * 2500 * t_axis(seconds)) * env_exp(seconds, 0.015)


def zap(seconds=0.18, f_start=3000, f_end=80):
    return sweep_sine(seconds, f_start, f_end, 0.03) * env_exp(seconds, 0.06)


def blip(freq, seconds=0.08):
    t = t_axis(seconds)
    return np.sign(np.sin(2 * np.pi * freq * t)) * env_exp(seconds, 0.025) * 0.6


def fm_ping(freq, ratio, index, seconds=0.2):
    t = t_axis(seconds)
    env = env_exp(seconds, 0.05)
    return np.sin(2 * np.pi * freq * t + index * env * np.sin(2 * np.pi * freq * ratio * t)) * env


def noise_burst(seconds=0.1, low=300, high=4000):
    return filt(noise(seconds), "bandpass", [low, high]) * env_exp(seconds, 0.03)


# ---------------------------------------------------------------- melodic voices

def midi_hz(note):
    return 440.0 * 2 ** ((note - 69) / 12)


def saw(freq, t, detune_cents=0.0):
    f = freq * 2 ** (detune_cents / 1200)
    return 2 * ((t * f) % 1.0) - 1


def keys(note=60, seconds=1.4):
    """Electric-piano style FM tone."""
    f = midi_hz(note)
    t = t_axis(seconds)
    env = env_exp(seconds, 0.6)
    mod = np.sin(2 * np.pi * f * 14 * t) * env_exp(seconds, 0.08) * 1.2
    tone = np.sin(2 * np.pi * f * t + np.sin(2 * np.pi * f * t) * env * 1.4 + mod)
    return tone * env


def bass(note=36, seconds=1.0):
    f = midi_hz(note)
    t = t_axis(seconds)
    raw = saw(f, t) * 0.7 + np.sin(2 * np.pi * f * t) * 0.5
    sweep = 180 + 1600 * env_exp(seconds, 0.07)
    out = np.zeros_like(raw)
    # Short blocks with their own cutoff give a decaying filter sweep; the
    # filter state carries over between blocks so there are no clicks.
    block = 64
    state = np.zeros((1, 2))
    for i in range(0, len(raw), block):
        sos = butter(2, sweep[i], btype="lowpass", fs=SR, output="sos")
        out[i:i + block], state = sosfilt(sos, raw[i:i + block], zi=state)
    return saturate(out, 1.8) * env_exp(seconds, 0.45)


def pluck(note=60, seconds=1.2):
    """Karplus-Strong plucked string."""
    period = int(round(SR / midi_hz(note)))
    buf = RNG.uniform(-1.0, 1.0, period)
    out = np.empty(int(seconds * SR))
    damping = 0.996
    for i in range(len(out)):
        j = i % period
        out[i] = buf[j]
        buf[j] = damping * 0.5 * (buf[j] + buf[(j + 1) % period])
    return filt(out, "lowpass", 6000)


def chord(root=48, seconds=1.6):
    """Warm major-seventh pad stab from detuned saws."""
    t = t_axis(seconds)
    voices = []
    for interval in (0, 4, 7, 11, 12):
        f = midi_hz(root + interval)
        voices.append(saw(f, t, -7) + saw(f, t, 7))
    raw = sum(voices) / len(voices)
    attack = np.minimum(t / 0.015, 1.0)
    return filt(raw, "lowpass", 2400) * attack * env_exp(seconds, 0.7)


# ---------------------------------------------------------------- slot layout

MELODIC = {
    1: ("keys", keys, 60),
    2: ("bass", bass, 36),
    3: ("pluck", pluck, 60),
    4: ("chord", chord, 48),
}


def kit_punch():
    return [
        ("kick", kick()), ("snare", snare()), ("clap", clap()), ("closed hat", hat()),
        ("open hat", hat(0.3, 0.12)), ("low tom", tom(90)), ("mid tom", tom(130)),
        ("high tom", tom(180)), ("rim", rim()), ("cowbell", cowbell()), ("shaker", shaker()),
        ("crash", cymbal(0.6, 0.22)), ("short kick", kick(0.18, 180, 60, 0.015, 0.05)),
        ("tight snare", snare(0.15, 230, 0.03, 0.04)), ("tambourine", hat(0.15, 0.05, 1.6)),
        ("zap", zap()),
    ]


def kit_boom():
    return [
        ("long kick", kick(0.6, 110, 42, 0.05, 0.35, 0.15)),
        ("boom snare", snare(0.3, 170, 0.06, 0.12, 0.55)), ("wide clap", clap(0.35, 0.13)),
        ("closed hat", hat(0.07, 0.018, 0.9)), ("open hat", hat(0.35, 0.15, 0.9)),
        ("low conga", conga(180)), ("high conga", conga(290)), ("clave", clave()),
        ("maracas", shaker(0.08)), ("cowbell", cowbell()), ("sub kick", kick(0.4, 70, 38, 0.06, 0.25, 0.0)),
        ("rim", rim()), ("low tom", tom(75, 0.4, 0.18)), ("high tom", tom(140, 0.35, 0.15)),
        ("ride", cymbal(0.5, 0.25)), ("snap", noise_burst(0.07, 1800, 6000)),
    ]


def kit_dust():
    dry = [
        ("dusty kick", kick(0.3, 130, 50, 0.025, 0.1)), ("dusty snare", snare(0.22, 200, 0.04, 0.07)),
        ("rim knock", rim()), ("closed hat", hat(0.08, 0.02, 0.8)), ("open hat", hat(0.25, 0.09, 0.8)),
        ("soft kick", kick(0.25, 100, 45, 0.02, 0.08, 0.1)), ("brush", shaker(0.18)), ("clap", clap(0.25, 0.07)),
        ("low tom", tom(85, 0.25, 0.1)), ("high tom", tom(160, 0.22, 0.08)), ("cowbell", cowbell(0.2)),
        ("vinyl tick", noise_burst(0.04, 1000, 8000)), ("thud", kick(0.2, 90, 40, 0.01, 0.05, 0.0)),
        ("ghost snare", snare(0.12, 210, 0.02, 0.03)), ("shaker", shaker(0.1)), ("knock", conga(240, 0.12)),
    ]
    return [(name, filt(crush(saturate(x, 2.5), 8, 3), "lowpass", 7000)) for name, x in dry]


def kit_glitch():
    return [
        ("blip low", blip(220)), ("blip mid", blip(440)), ("blip high", blip(880)),
        ("zap down", zap(0.15, 4000, 100)), ("zap up", sweep_sine(0.12, 200, 3000, 0.05) * env_exp(0.12, 0.05)),
        ("fm bell", fm_ping(660, 3.5, 4.0, 0.3)), ("fm wood", fm_ping(300, 1.41, 3.0)),
        ("fm metal", fm_ping(520, 2.76, 6.0)), ("noise hit", noise_burst()),
        ("crush kick", crush(kick(0.25), 6, 4)), ("crush snare", crush(snare(0.18), 5, 6)),
        ("tick", clave(0.03)), ("buzz", blip(110, 0.15)), ("laser", zap(0.25, 6000, 400)),
        ("hat burst", hat(0.06, 0.012, 1.4)), ("drop", sweep_sine(0.3, 600, 40, 0.08) * env_exp(0.3, 0.12)),
    ]


DRUMS = {9: kit_punch, 10: kit_boom, 11: kit_dust, 12: kit_glitch}


# ---------------------------------------------------------------- output

def write_wav(path, x):
    from scipy.io import wavfile
    wavfile.write(path, SR, (np.clip(x, -1, 1) * 32767).astype(np.int16))


def main(out_dir):
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    slots = []
    total = 0

    for slot, (name, fn, root) in MELODIC.items():
        audio = finish(fn(root), MELODIC_PEAK)
        file = f"slot{slot:02d}.wav"
        write_wav(out / file, audio)
        total += len(audio)
        slots.append({"slot": slot, "kind": "melodic", "name": name, "file": file, "rootMidiNote": root})

    for slot, make_kit in DRUMS.items():
        sounds = make_kit()
        assert len(sounds) == 16, f"slot {slot} needs 16 sounds"
        parts, slices, start = [], [], 0
        for name, x in sounds:
            x = finish(x, DRUM_PEAK)
            parts.append(x)
            slices.append({"name": name, "start": start, "length": len(x)})
            start += len(x)
        file = f"slot{slot:02d}.wav"
        write_wav(out / file, np.concatenate(parts))
        total += start
        slots.append({"slot": slot, "kind": "drum", "file": file, "slices": slices})

    manifest = {"version": 1, "sampleRate": SR, "slots": slots}
    (out / "kit.json").write_text(json.dumps(manifest, indent=2) + "\n")
    print(f"Wrote {len(slots)} slots, {total / SR:.1f} s of audio")


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "starter_kit")
