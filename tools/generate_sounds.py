#!/usr/bin/env python3
"""Genereert de ingebouwde wekkergeluiden van TringTring.

Alle 8 geluiden worden volledig gesynthetiseerd (eigen melodieen, geen samples)
en weggeschreven als mono 16-bit PCM WAV, 22050 Hz, naar
app/src/main/res/raw/snd_<id>.wav.

Naadloos loopen
---------------
Elk geluid wordt opgebouwd in een *circulaire* buffer met exact de looplengte:
noten/klanken die voorbij het einde uitklinken lopen door aan het begin
(wrap-around), en alle filters, ruis en galm worden via FFT circulair toegepast.
Het laatste sample sluit daardoor precies aan op het eerste, zoals ieder ander
paar opeenvolgende samples. Tot slot wordt de buffer zo gedraaid dat hij op een
opgaande nuldoorgang begint. De app regelt zelf het infaden van het volume, dus
er zit geen fade-in in de bestanden.

Gebruik:  python3 tools/generate_sounds.py            (genereer + verifieer)
          python3 tools/generate_sounds.py --check    (alleen verifieer)
          python3 tools/generate_sounds.py marimba    (alleen dit geluid)

Vereist: Python 3 + numpy. Uitvoer is deterministisch (vaste seeds).
"""

import os
import sys
import wave

import numpy as np

SR = 22050
TAU = 2 * np.pi
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "res", "raw")


# --------------------------------------------------------------------------
# Basisgereedschap
# --------------------------------------------------------------------------

def mtof(m):
    return 440.0 * 2 ** ((m - 69) / 12.0)


def secs(n):
    return np.arange(n) / SR


def place(buf, start, sig):
    """Tel sig op in buf vanaf sample start, circulair (wrap-around)."""
    n_buf = len(buf)
    pos = int(start) % n_buf
    i = 0
    while i < len(sig):
        n = min(n_buf - pos, len(sig) - i)
        buf[pos:pos + n] += sig[i:i + n]
        i += n
        pos = 0


def fade_tail(sig, ms=30):
    """Laat een eindig signaal netjes naar nul lopen (geen afkapklik)."""
    n = min(len(sig), int(ms * SR / 1000))
    if n > 1:
        sig[-n:] *= 0.5 + 0.5 * np.cos(np.pi * np.arange(n) / n)
    return sig


def adsr(gate, a, d, s, r):
    """Envelope met raised-cosine attack, exponentiele decay naar sustain en
    cosinus-release na de gate (tijden in seconden)."""
    n = int((gate + r) * SR)
    t = secs(n)
    a = max(a, 1e-4)
    e = np.where(t < a, 0.5 - 0.5 * np.cos(np.pi * t / a),
                 s + (1 - s) * np.exp(-(t - a) / max(d, 1e-4)))
    g = int(gate * SR)
    if g < n:
        level = e[g - 1] if g > 0 else 0.0
        k = np.arange(n - g)
        e[g:] = level * (0.5 + 0.5 * np.cos(np.pi * k / (n - g)))
    return e


def _freqs(n):
    return np.fft.rfftfreq(n, 1.0 / SR)


def lowpass(x, fc, order=2):
    """Circulair Butterworth-achtig laagdoorlaatfilter (magnitude) via FFT."""
    f = _freqs(len(x))
    h = 1.0 / np.sqrt(1.0 + (f / fc) ** (2 * order))
    return np.fft.irfft(np.fft.rfft(x) * h, n=len(x))


def highpass(x, fc, order=2):
    f = _freqs(len(x))
    with np.errstate(divide="ignore"):
        h = np.where(f > 0, 1.0 / np.sqrt(1.0 + (fc / np.maximum(f, 1e-9)) ** (2 * order)), 0.0)
    return np.fft.irfft(np.fft.rfft(x) * h, n=len(x))


def bandnoise(rng, n, lo, hi, tilt=0.0):
    """Circulaire ruis tussen lo en hi Hz; tilt<0 maakt hem donkerder (1/f^..)."""
    spec = np.fft.rfft(rng.standard_normal(n))
    f = _freqs(n)
    h = np.ones_like(f)
    with np.errstate(divide="ignore"):
        if lo:
            h *= np.where(f > 0, 1.0 / np.sqrt(1.0 + (lo / np.maximum(f, 1e-9)) ** 4), 0.0)
        if hi:
            h *= 1.0 / np.sqrt(1.0 + (f / hi) ** 4)
        if tilt:
            h *= np.where(f > 0, (np.maximum(f, 1.0) / 1000.0) ** tilt, 0.0)
    y = np.fft.irfft(spec * h, n=n)
    return y / (np.sqrt(np.mean(y ** 2)) + 1e-12)


def reverb(x, rng, rt60=1.6, wet=0.25, predelay=0.015, damp=3500.0):
    """Circulaire convolutiegalm met een synthetische, gedempte ruis-IR."""
    n = len(x)
    ln = int(min(rt60 * 1.1, 0.9 * n / SR) * SR)
    t = secs(ln)
    low = bandnoise(rng, ln, 0, damp) * 10 ** (-3 * t / rt60)
    high = bandnoise(rng, ln, damp, 0) * 10 ** (-3 * t / (0.45 * rt60)) * 0.5
    ir = low + high
    # zachte inzet na de predelay
    pd = int(predelay * SR)
    ir[:pd] = 0
    ramp = int(0.01 * SR)
    ir[pd:pd + ramp] *= np.linspace(0, 1, ramp)
    h = np.zeros(n)
    h[:ln] = ir
    y = np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(h), n=n)
    y *= np.sqrt(np.mean(x ** 2)) / (np.sqrt(np.mean(y ** 2)) + 1e-12)
    return x + wet * y


def finalize(x, peak_db=-1.0):
    """DC eraf, draai naar een opgaande nuldoorgang, normaliseer de piek (standaard -1 dBFS)."""
    x = x - np.mean(x)
    n = len(x)
    w = int(0.006 * SR)
    best, best_k = None, 0
    for k in range(-w, w):
        a, b = x[(k - 1) % n], x[k % n]
        if a <= 0.0 < b:
            score = abs(a) + abs(b) + 1e-3 * abs(k)
            if best is None or score < best:
                best, best_k = score, k
    x = np.roll(x, -best_k)
    x = x * (10 ** (peak_db / 20) / np.max(np.abs(x)))
    return np.clip(np.round(x * 32767), -32768, 32767).astype(np.int16)


def write_wav(path, data):
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(data.astype("<i2").tobytes())


# --------------------------------------------------------------------------
# Instrumenten
# --------------------------------------------------------------------------

def pad_note(f, gate, rng, a=0.9, r=1.6, maxf=5000.0):
    """Warme pad: drie licht ontstemde stemmen met afnemende harmonischen."""
    env = adsr(gate, a, 0.8, 0.8, r)
    t = secs(len(env))
    out = np.zeros(len(env))
    for det in (-0.0035, 0.0, 0.0035):
        ph0 = rng.uniform(0, TAU)
        for h in range(1, 7):
            if h * f > maxf:
                break
            out += h ** -1.7 * np.sin(TAU * f * (1 + det) * h * t + ph0 * h)
    return out * env / 3


def epiano(f, vel=1.0, dur=2.8):
    """Zachte FM-piano/belletoon (1:1 FM met afnemende index)."""
    n = int(dur * SR)
    t = secs(n)
    idx = 0.15 + 1.2 * vel * np.exp(-t / 0.22)
    y = np.sin(TAU * f * t + idx * np.sin(TAU * f * t))
    tau = 1.0 * (440.0 / f) ** 0.3
    env = (1 - np.exp(-t / 0.004)) * np.exp(-t / tau)
    return fade_tail(vel * y * env, 60)


def marimba_note(f, vel=1.0):
    """Marimba: houten staaf met partialen ~1x, ~4x, ~10x die snel uitsterven."""
    tau1 = float(np.clip(0.85 * (262.0 / f) ** 0.7, 0.22, 1.3))
    n = int(min(5 * tau1, 4.0) * SR)
    t = secs(n)
    y = np.zeros(n)
    for ratio, amp, tdiv in ((1.0, 1.0, 1.0), (3.98, 0.30 * vel, 3.5), (9.2, 0.10 * vel, 9.0)):
        if ratio * f < 9500:
            y += amp * np.sin(TAU * ratio * f * t) * np.exp(-t / (tau1 / tdiv))
    att = int(0.0015 * SR)
    y[:att] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(att) / att)
    return fade_tail(vel * y, 40)


def glock_note(f, vel=1.0):
    """Klokkenspel: stalen staaf met inharmonische partialen, lange uitklank."""
    tau = float(np.clip(1.6 * (1000.0 / f) ** 0.5, 0.8, 2.4))
    n = int(min(4.5 * tau, 8.0) * SR)
    t = secs(n)
    y = np.zeros(n)
    modes = ((1.0, 1.0, 1.0), (1.0009, 0.35, 1.1), (2.756, 0.28, 0.35),
             (5.404, 0.09, 0.15), (8.933, 0.035, 0.08))
    for ratio, amp, tm in modes:
        if ratio * f < 10000:
            y += amp * np.sin(TAU * ratio * f * t) * np.exp(-t / (tau * tm))
    att = int(0.0008 * SR)
    y[:att] *= 0.5 - 0.5 * np.cos(np.pi * np.arange(att) / att)
    return fade_tail(vel * y, 60)


def brass_note(f, gate, vel=1.0, maxf=7000.0, maxk=60):
    """Koper: zaagtand-achtige additieve toon waarvan de hogere harmonischen
    meegroeien met de luidheid, met een kleine aanzet-glij en vertraagde vibrato."""
    env = adsr(gate, 0.035, 0.12, 0.8, 0.09)
    n = len(env)
    t = secs(n)
    depth = 0.0045 * np.clip((t - 0.22) / 0.3, 0, 1)
    inst = f * (1 + depth * np.sin(TAU * 5.3 * t)) * (1 - 0.012 * np.exp(-t / 0.025))
    ph = TAU * np.cumsum(inst) / SR
    ev = np.clip(vel * env, 0, None)
    y = np.zeros(n)
    for k in range(1, min(maxk, int(maxf / f)) + 1):
        y += k ** -1.15 * ev ** (1 + 0.22 * (k - 1)) * np.sin(k * ph)
    return y


def timpani(f, vel=1.0, rng=None):
    n = int(2.5 * SR)
    t = secs(n)
    y = np.zeros(n)
    for ratio, amp, tau in ((1.0, 1.0, 0.9), (1.5, 0.55, 0.6), (1.98, 0.35, 0.45), (2.44, 0.2, 0.3)):
        y += amp * np.sin(TAU * f * ratio * t) * np.exp(-t / tau)
    if rng is not None:
        thud = rng.standard_normal(n) * np.exp(-t / 0.012)
        y += 0.25 * lowpass(thud, 600)
    att = int(0.003 * SR)
    y[:att] *= np.linspace(0, 1, att)
    return fade_tail(vel * y, 100)


def sweep(f0, f1, dur, harm=0.1, shape=1.5, vib=0.0, vib_rate=0.0):
    """Toon met exponentiele frequentiezwaai (vogelgeluid-bouwsteen)."""
    n = max(int(dur * SR), 8)
    u = np.arange(n) / n
    f = f0 * (f1 / f0) ** u
    if vib:
        f = f * (1 + vib * np.sin(TAU * vib_rate * secs(n)))
    ph = TAU * np.cumsum(f) / SR
    env = np.sin(np.pi * u) ** shape
    return (np.sin(ph) + harm * np.sin(2 * ph)) * env


# --------------------------------------------------------------------------
# De 8 geluiden
# --------------------------------------------------------------------------

def gen_ochtendgloren():
    """Zachte, opbouwende akkoorden: warme pads + opstijgende arpeggio's."""
    rng = np.random.default_rng(1001)
    beat = 60.0 / 75
    n = int(round(16 * beat * SR))
    pads = np.zeros(n)
    arp = np.zeros(n)
    chords = [
        ([50, 57, 61, 64, 66], None),                    # Dmaj9
        ([47, 54, 57, 62, 64], None),                    # Bm7(add11)
        ([43, 50, 54, 57, 59], None),                    # Gmaj9
        ([45, 52, 57, 62, 64], [45, 52, 57, 61, 64]),    # Asus4 -> A
    ]
    for ci, (notes, resolve) in enumerate(chords):
        start = ci * 4 * beat
        for m in notes:
            if resolve is not None and m not in resolve:
                place(pads, start * SR, pad_note(mtof(m), 2 * beat, rng, r=1.0))
            else:
                place(pads, start * SR, pad_note(mtof(m), 4 * beat + 0.1, rng))
        if resolve is not None:
            for m in resolve:
                if m not in notes:
                    place(pads, (start + 2 * beat) * SR, pad_note(mtof(m), 2 * beat + 0.1, rng, a=0.6))
        # opstijgende arpeggio over de bovenste akkoordtonen
        for half in range(2):
            src = notes if (resolve is None or half == 0) else resolve
            pcs = sorted(set(src[1:]))
            ladder = sorted({p + o for p in pcs for o in (12, 24)})
            ladder = [p for p in ladder if p >= 62][:8]
            for j in range(4):
                k = half * 4 + j
                vel = 0.45 + 0.07 * k
                place(arp, (start + k * 0.5 * beat) * SR, epiano(mtof(ladder[k % len(ladder)]), vel))
    mix = 0.55 * pads / np.max(np.abs(pads)) + 0.4 * arp / np.max(np.abs(arp))
    mix = reverb(mix, rng, rt60=2.6, wet=0.4, damp=3000)
    return lowpass(highpass(mix, 50), 5000)


def gen_vogelzang():
    """Getjilp van synthetische vogels met lichte bries en bosgalm."""
    rng = np.random.default_rng(2002)
    dur = 12.0
    n = int(dur * SR)
    birds = np.zeros(n)

    def tjilp(g):
        fa = rng.uniform(3000, 4200)
        out = []
        for _ in range(rng.integers(2, 6)):
            d = rng.uniform(0.045, 0.07)
            out.append(sweep(fa * 1.3, fa * 0.8, d, shape=1.2))
            out.append(np.zeros(int(rng.uniform(0.04, 0.07) * SR)))
        return g * np.concatenate(out)

    def triller(g):
        fb = rng.uniform(3300, 4300)
        count = int(rng.integers(8, 16))
        rate = rng.uniform(14, 18)
        out = []
        for i in range(count):
            d = 0.65 / rate
            hump = np.sin(np.pi * (i + 0.5) / count) ** 0.7
            out.append(hump * sweep(fb * 0.88, fb * 1.12, d, shape=1.0))
            out.append(np.zeros(int((1 / rate - d) * SR)))
        return g * np.concatenate(out)

    def fluit(g):
        fc = rng.uniform(2000, 2600)
        a = sweep(fc, fc * 0.95, rng.uniform(0.18, 0.26), shape=0.8, vib=0.01, vib_rate=6)
        gap = np.zeros(int(0.08 * SR))
        b = sweep(fc * 0.9, fc * rng.uniform(1.3, 1.5), rng.uniform(0.28, 0.38), shape=0.8)
        return g * np.concatenate([a, gap, b])

    def kwetter(g):
        fd = rng.uniform(2800, 3600)
        d = rng.uniform(0.5, 0.85)
        m = int(d * SR)
        t = secs(m)
        f = fd * (1 + 0.08 * np.sin(TAU * 0.9 * t)) + 520 * np.sin(TAU * rng.uniform(10, 13) * t)
        ph = TAU * np.cumsum(f) / SR
        env = np.sin(np.pi * t / d) ** 0.8 * (0.6 + 0.4 * np.sin(TAU * 7 * t) ** 2)
        return g * (np.sin(ph) + 0.08 * np.sin(2 * ph)) * env

    def duif(g):
        out = []
        for f, d in ((560, 0.42), (600, 0.3), (520, 0.5)):
            m = int(d * SR)
            u = np.arange(m) / m
            ph = TAU * np.cumsum(f * (1 + 0.04 * np.sin(np.pi * u))) / SR
            out.append((np.sin(ph) + 0.15 * np.sin(2 * ph)) * np.sin(np.pi * u) ** 2)
            out.append(np.zeros(int(0.12 * SR)))
        return g * np.concatenate(out)

    def stream(kinds, weights, t0, gmin, gmax, pmin, pmax):
        t = t0
        while t < dur:
            kind = kinds[rng.choice(len(kinds), p=weights)]
            sig = fade_tail(kind(rng.uniform(gmin, gmax)), 5)
            place(birds, t * SR, sig)
            t += len(sig) / SR + rng.uniform(pmin, pmax)

    stream([tjilp, triller], [0.6, 0.4], 0.1, 0.5, 1.0, 0.35, 1.2)
    stream([fluit, kwetter], [0.55, 0.45], 0.8, 0.45, 0.9, 0.6, 1.6)
    place(birds, 3.0 * SR, duif(0.35))
    place(birds, 9.2 * SR, duif(0.3))
    birds = reverb(birds, rng, rt60=1.5, wet=0.35, damp=4000)
    t = secs(n)
    wind = bandnoise(rng, n, 150, 900, tilt=-0.5) * (0.6 + 0.4 * np.sin(TAU * t / 6.0))
    mix = birds / np.max(np.abs(birds)) + 0.035 * wind
    return lowpass(highpass(mix, 120), 8000)


def gen_marimba():
    """Vrolijke marimbamelodie in C groot met baslijn (140 bpm, 8 maten)."""
    rng = np.random.default_rng(3003)
    beat = 60.0 / 140
    n = int(round(32 * beat * SR))
    out = np.zeros(n)
    R = None
    bars = [
        [72, 76, 79, 76, 84, R, 79, 76],
        [69, 72, 76, 72, 81, R, 76, 72],
        [65, 69, 72, 77, 81, 79, 77, 72],
        [74, R, 71, R, 67, 71, 74, 79],
        [76, 79, 84, R, 83, 84, 79, 76],
        [81, R, 76, 81, 79, 76, 72, 76],
        [77, 76, 74, 72, 69, 72, 77, 81],
        [79, R, 74, 71, 67, R, 74, R],
    ]
    bass = [(48, 55), (45, 52), (41, 48), (43, 50), (48, 55), (45, 52), (41, 48), (43, 47)]
    for b, notes in enumerate(bars):
        for s, m in enumerate(notes):
            if m is None:
                continue
            vel = 0.95 if s % 4 == 0 else (0.8 if s % 2 == 0 else 0.65)
            vel *= rng.uniform(0.94, 1.0)
            t0 = (b * 4 + s * 0.5) * beat
            place(out, t0 * SR, 0.6 * marimba_note(mtof(m), vel))
        for k, m in enumerate(bass[b]):
            place(out, (b * 4 + k * 2) * beat * SR, 0.55 * marimba_note(mtof(m), 0.85))
        # zachte tegenstem op tel 2 en 4
        for k in (1, 3):
            m = bass[b][0] + (16 if k == 1 else 19)
            place(out, (b * 4 + k) * beat * SR, 0.22 * marimba_note(mtof(m), 0.6))
    out = reverb(out, rng, rt60=1.2, wet=0.2, damp=4000)
    return lowpass(highpass(out, 60), 7000)


def gen_klokkenspel():
    """Heldere belletjes: speeldoos-wals in G groot (100 bpm, 3/4, 8 maten)."""
    rng = np.random.default_rng(4004)
    beat = 60.0 / 100
    n = int(round(24 * beat * SR))
    out = np.zeros(n)
    R = None
    melody = [
        [83, R, 86, R, 91, R],
        [90, R, 88, 86, 81, R],
        [83, R, 88, R, 91, 90],
        [88, R, R, R, 84, R],
        [86, R, 91, R, 95, R],
        [93, R, 91, 88, 84, R],
        [86, R, 90, R, 93, 91],
        [90, R, R, R, 81, R],
    ]
    roots = [67, 62, 64, 60, 67, 69, 62, 62]
    dyads = [[71, 74], [66, 69], [67, 71], [64, 67], [71, 74], [72, 76], [66, 69], [66, 72]]
    for b in range(8):
        for s, m in enumerate(melody[b]):
            if m is not None:
                vel = (1.0 if s == 0 else 0.85) * rng.uniform(0.92, 1.0)
                place(out, (b * 3 + s * 0.5) * beat * SR, 0.55 * glock_note(mtof(m), vel))
        place(out, b * 3 * beat * SR, 0.32 * glock_note(mtof(roots[b]), 0.9))
        for k in (1, 2):
            for m in dyads[b]:
                place(out, (b * 3 + k) * beat * SR, 0.16 * glock_note(mtof(m), 0.7))
    out = reverb(out, rng, rt60=1.8, wet=0.28, damp=4500)
    return lowpass(highpass(out, 150), 7500)


def gen_retro():
    """Klassieke digitale wekker: piep-piep-piep-pauze (bandbegrensde blokgolf)."""
    dur = 8.0
    n = int(dur * SR)
    out = np.zeros(n)
    f = 988.0
    on, off = 0.12, 0.08
    m = int(on * SR)
    t = secs(m)
    tone = np.zeros(m)
    for k in range(1, 40, 2):
        if k * f > 9000:
            break
        tone += np.sin(TAU * k * f * t) / k * np.exp(-k / 8.0)
    edge = int(0.004 * SR)
    win = np.ones(m)
    win[:edge] = 0.5 - 0.5 * np.cos(np.pi * np.arange(edge) / edge)
    win[-edge:] = win[:edge][::-1]
    beep = tone * win
    cycle = 1.0
    for c in range(int(dur / cycle)):
        for i in range(3):
            place(out, (0.01 + c * cycle + i * (on + off)) * SR, beep)
    return lowpass(out, 6500, order=2)


def gen_golven():
    """Rustgevende zee (golven van gefilterde ruis) met een zachte ocarina-melodie."""
    rng = np.random.default_rng(6006)
    beat = 1.0  # 60 bpm
    dur = 16.0
    n = int(dur * SR)

    def swell(t0, rise, decay, amp, sharp=1.0):
        m = int((rise + 4.5 * decay) * SR)
        t = secs(m)
        r = np.clip(t / rise, 0, 1)
        up = (0.5 - 0.5 * np.cos(np.pi * r)) ** sharp
        down = np.where(t > rise, np.exp(-(t - rise) / decay), 1.0)
        e = np.zeros(n)
        place(e, t0 * SR, amp * up * down)
        return e

    body_env = 0.22 + swell(0.4, 2.3, 2.6, 1.0) + swell(8.2, 2.7, 3.0, 0.85)
    foam_env = 0.03 + swell(1.9, 1.3, 1.4, 0.6, 2.0) + swell(10.0, 1.5, 1.7, 0.5, 2.0)
    body = bandnoise(rng, n, 60, 900, tilt=-0.3)
    foam = bandnoise(rng, n, 1500, 6000)
    sea = body * body_env + 0.45 * foam * foam_env

    music = np.zeros(n)
    tune = [(0, 69, 1.5), (1.5, 71, 0.5), (2, 74, 2), (4, 76, 1), (5, 74, 1), (6, 71, 2),
            (8, 69, 1.5), (9.5, 66, 0.5), (10, 64, 2), (12, 66, 1), (13, 69, 1), (14, 62, 2)]
    for start, m, d in tune:
        f = mtof(m)
        env = adsr(d * beat * 0.95, 0.12, 0.5, 0.85, 0.45)
        t = secs(len(env))
        vib = 1 + 0.003 * np.clip((t - 0.3) / 0.3, 0, 1) * np.sin(TAU * 5.0 * t)
        ph = TAU * np.cumsum(f * vib) / SR
        tone = np.sin(ph) + 0.08 * np.sin(2 * ph) + 0.03 * np.sin(3 * ph)
        place(music, start * beat * SR, tone * env)
    pads = np.zeros(n)
    for ci, notes in enumerate([[50, 57, 64, 66], [47, 54, 57, 62], [43, 50, 54, 59], [45, 52, 57, 62]]):
        for m in notes:
            place(pads, ci * 4 * beat * SR, pad_note(mtof(m), 4 * beat + 0.2, rng, a=1.2, r=1.8, maxf=2500))
    music = 0.7 * music / np.max(np.abs(music)) + 0.25 * pads / np.max(np.abs(pads))
    music = reverb(music, rng, rt60=3.0, wet=0.45, damp=2800)
    mix = 0.5 * sea / np.max(np.abs(sea)) + 0.5 * music / np.max(np.abs(music))
    return lowpass(highpass(mix, 40), 6000)


def gen_fanfare():
    """Opgewekte koperblazers in D groot: trompetten, hoorns, bas en pauken (126 bpm)."""
    rng = np.random.default_rng(7007)
    beat = 60.0 / 126
    n = int(round(32 * beat * SR))
    tr1 = np.zeros(n)
    tr2 = np.zeros(n)
    horns = np.zeros(n)
    low = np.zeros(n)
    perc = np.zeros(n)
    T = 1.0 / 3
    melody = [
        (0, T, 62), (T, T, 66), (2 * T, T, 69), (1, 1.5, 74), (2.5, 0.5, 69), (3, 0.5, 74), (3.5, 0.5, 78),
        (4, 2, 81), (6, 2 * T, 78), (6 + 2 * T, T, 76), (7, 1, 74),
        (8, 1, 79), (9, 0.5, 78), (9.5, 0.5, 76), (10, 0.5, 74), (10.5, 0.5, 76), (11, 1, 78),
        (12, 1.5, 76), (13.5, 0.5, 69), (14, T, 69), (14 + T, T, 71), (14 + 2 * T, T, 73), (15, 1, 76),
        (16, T, 74), (16 + T, T, 78), (16 + 2 * T, T, 81), (17, 1.5, 86), (18.5, 0.5, 83), (19, 1, 81),
        (20, 0.75, 79), (20.75, 0.25, 81), (21, 1, 83), (22, 1, 79), (23, 1, 76),
        (24, 0.5, 78), (24.5, 0.5, 81), (25, 1, 86), (26, 0.5, 85), (26.5, 0.5, 83), (27, 1, 85),
        (28, 2, 86), (30, 0.5, 81), (30.5, 0.5, 78), (31, 0.5, 74), (31.5, 0.5, 69),
    ]
    D, G, A, Em = [2, 6, 9], [7, 11, 2], [9, 1, 4], [4, 7, 11]
    halves = [D, D, D, D, G, G, A, A, D, D, G, Em, D, A, D, D]
    voicing = {id(D): [62, 66, 69], id(G): [62, 67, 71], id(A): [61, 64, 69], id(Em): [64, 67, 71]}
    roots = {id(D): 50, id(G): 43, id(A): 45, id(Em): 52}

    for start, d, m in melody:
        gate = d * beat * (0.9 if d < 1 else 0.95)
        vel = 0.95 if start == int(start) else 0.85
        place(tr1, start * beat * SR, brass_note(mtof(m), gate, vel))
        chord = halves[int(start // 2)]
        if d >= 0.5:
            cands = [p for p in range(m - 9, m - 2) if p % 12 in chord]
            if cands:
                place(tr2, start * beat * SR, brass_note(mtof(max(cands)), gate, vel * 0.8))
    for h, chord in enumerate(halves):
        for m in voicing[id(chord)]:
            place(horns, h * 2 * beat * SR, brass_note(mtof(m) * rng.uniform(0.999, 1.001), 1.85 * beat, 0.5, maxf=3500))
        r = roots[id(chord)]
        place(low, h * 2 * beat * SR, brass_note(mtof(r), 0.85 * beat, 0.7, maxf=3000))
        place(low, (h * 2 + 1) * beat * SR, brass_note(mtof(r + (7 if r < 48 else -5)), 0.4 * beat, 0.55, maxf=3000))
    for pos, m, v in ((0, 38, 1.0), (12, 45, 0.8), (13, 45, 0.7), (16, 38, 1.0), (28, 38, 0.9),
                      (30, 45, 0.6), (30.5, 45, 0.65), (31, 45, 0.7), (31.5, 45, 0.8)):
        place(perc, pos * beat * SR, timpani(mtof(m + 12), v, rng))

    def norm(x):
        return x / np.max(np.abs(x))
    mix = 0.5 * norm(tr1) + 0.3 * norm(tr2) + 0.28 * norm(horns) + 0.32 * norm(low) + 0.35 * norm(perc)
    mix = reverb(mix, rng, rt60=1.8, wet=0.22, damp=3500)
    return lowpass(highpass(mix, 50), 5500)


def gen_tringtring():
    """Ouderwetse telefoonbel: hamer slaat ~20x/s afwisselend op twee bellen,
    twee stoten van 0,4 s en dan stilte (cadans 2,6 s, 5x)."""
    rng = np.random.default_rng(8008)
    cadence = 2.6
    dur = 5 * cadence
    n = int(round(dur * SR))
    ex1 = np.zeros(n)
    ex2 = np.zeros(n)
    clicks = np.zeros(n)
    click = rng.standard_normal(int(0.002 * SR)) * np.exp(-np.arange(int(0.002 * SR)) / 10.0)
    for c in range(5):
        for burst in (0.0, 0.6):
            t0 = c * cadence + burst + 0.003
            i = 0
            while i * 0.025 < 0.4:
                pos = int((t0 + i * 0.025) * SR) + int(rng.integers(-12, 13))
                amp = rng.uniform(0.85, 1.0) * (0.75 if i == 0 else 1.0)
                (ex1 if i % 2 == 0 else ex2)[pos % n] += amp
                place(clicks, pos, 0.04 * amp * click)
                i += 1
    t = secs(n)

    def bell(modes):
        h = np.zeros(n)
        for f, a, tau in modes:
            h += a * np.exp(-t / tau) * np.sin(TAU * f * t)
        return np.fft.rfft(h)

    b1 = bell([(1047, 1.0, 0.45), (1052, 0.5, 0.5), (2504, 0.45, 0.22), (4210, 0.25, 0.12), (6430, 0.1, 0.06)])
    b2 = bell([(1318, 0.9, 0.4), (1324, 0.45, 0.45), (3050, 0.4, 0.2), (5170, 0.22, 0.1), (7900, 0.08, 0.05)])
    ex1 = lowpass(ex1, 6000)
    ex2 = lowpass(ex2, 6000)
    ring = np.fft.irfft(np.fft.rfft(ex1) * b1 + np.fft.rfft(ex2) * b2, n=n)
    ring = ring / np.max(np.abs(ring)) + lowpass(clicks, 5000)
    ring = reverb(ring, rng, rt60=0.6, wet=0.12, damp=4000)
    return lowpass(highpass(ring, 200), 8000)


# Piekniveau per geluid (dBFS). Allemaal -1 dBFS, behalve de blokgolf van
# "retro": die heeft een veel lagere crestfactor en zou op -1 dBFS ~8 LU harder
# klinken dan de rest; zo blijven alle geluiden rond -13..-15 LUFS.
PEAK_DB = {"retro": -7.0}

SOUNDS = {
    "ochtendgloren": gen_ochtendgloren,
    "vogelzang": gen_vogelzang,
    "marimba": gen_marimba,
    "klokkenspel": gen_klokkenspel,
    "retro": gen_retro,
    "golven": gen_golven,
    "fanfare": gen_fanfare,
    "tringtring": gen_tringtring,
}


# --------------------------------------------------------------------------
# Verificatie
# --------------------------------------------------------------------------

def verify(path):
    with wave.open(path, "rb") as w:
        assert w.getnchannels() == 1 and w.getsampwidth() == 2 and w.getframerate() == SR
        x = np.frombuffer(w.readframes(w.getnframes()), dtype="<i2").astype(np.float64) / 32768
    dur = len(x) / SR
    peak_db = 20 * np.log10(np.max(np.abs(x)))
    d1 = np.abs(np.diff(x))
    d2 = np.abs(np.diff(x, 2))
    jump = abs(x[0] - x[-1])
    curv = abs(x[1] - 2 * x[0] + x[-1])
    # "klik"-test: sprong en kromming over de loopgrens vergeleken met de rest
    ok = jump <= np.percentile(d1, 99.5) and curv <= np.percentile(d2, 99.5) and dur >= 6 and dur <= 16
    return {
        "dur": dur, "peak_db": peak_db, "first": x[0], "last": x[-1], "jump": jump,
        "p99_5_d1": np.percentile(d1, 99.5), "curv": curv, "p99_5_d2": np.percentile(d2, 99.5),
        "size": os.path.getsize(path), "ok": ok,
    }


def main(argv):
    check_only = "--check" in argv
    wanted = [a for a in argv if not a.startswith("-")] or list(SOUNDS)
    os.makedirs(OUT_DIR, exist_ok=True)
    total = 0
    all_ok = True
    for sid in wanted:
        path = os.path.join(OUT_DIR, "snd_%s.wav" % sid)
        if not check_only:
            write_wav(path, finalize(SOUNDS[sid](), PEAK_DB.get(sid, -1.0)))
        r = verify(path)
        total += r["size"]
        all_ok &= r["ok"]
        print("%-14s %5.2f s  %7.1f kB  peak %5.2f dBFS  grens %+.4f -> %+.4f  "
              "sprong %.4f (p99.5 %.4f)  kromming %.4f (p99.5 %.4f)  %s"
              % (sid, r["dur"], r["size"] / 1024, r["peak_db"], r["last"], r["first"], r["jump"],
                 r["p99_5_d1"], r["curv"], r["p99_5_d2"], "OK" if r["ok"] else "FOUT"))
    print("totaal %.2f MB" % (total / 1024 / 1024))
    return 0 if all_ok else 1


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
