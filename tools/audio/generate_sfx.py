#!/usr/bin/env python3
"""Render the game's original, royalty-free sound effects (Python stdlib only).

The checked-in mono PCM WAVs are loaded directly by SoundPool; this script is
only a build-time authoring tool. Run it from any directory to update them.
"""
import math
import random
import struct
import wave
from pathlib import Path

RATE = 44100
OUT = Path(__file__).resolve().parents[2] / 'app/src/main/res/raw'
TAU = 2 * math.pi


def decay(t, seconds):
    return math.exp(-t / seconds)


def attack(t, seconds):
    return min(1.0, t / seconds)


def tone(phase):
    return math.sin(phase)


def render(name, duration, peak, sample):
    rng = random.Random(4107)
    state = {'phase': 0.0, 'noise': 0.0, 'prev': 0.0}
    count = round(duration * RATE)
    values = []
    for i in range(count):
        t = i / RATE
        v = sample(t, rng, state)
        # A short fade prevents start/end discontinuities, including when the
        # SoundPool resamples the asset for a pitched hit.
        fade = min(1.0, i / (RATE * .003), (count - 1 - i) / (RATE * .018))
        values.append(v * fade)
    scale = peak / max(abs(v) for v in values)
    return [round(v * scale * 32767) for v in values]


def hit(t, r, s):
    # Dense short contact with a falling, low body underneath.
    s['phase'] += TAU * (115 + 125 * decay(t, .025)) / RATE
    s['noise'] += .26 * (r.uniform(-1, 1) - s['noise'])
    return (1.0 * s['noise'] * decay(t, .035)
            + .58 * tone(s['phase']) * decay(t, .075)
            + .12 * tone(TAU * 680 * t) * decay(t, .025))


def ko(t, r, s):
    # A deeper impact and short, filtered rumble, separate from ordinary hits.
    s['phase'] += TAU * (55 + 90 * decay(t, .07)) / RATE
    s['noise'] += .075 * (r.uniform(-1, 1) - s['noise'])
    return (tone(s['phase']) * decay(t, .18)
            + .65 * s['noise'] * decay(t, .16)
            + .35 * r.uniform(-1, 1) * decay(t, .018))


def jump(t, r, s):
    s['phase'] += TAU * (260 + 440 * min(1.0, t / .14)) / RATE
    return attack(t, .012) * decay(t, .085) * (tone(s['phase'])
            + .18 * tone(2 * s['phase']))


def throw(t, r, s):
    # Band-limited airy noise, swelling then receding, instead of a static hiss.
    noise = r.uniform(-1, 1)
    s['noise'] += .23 * (noise - s['noise'])
    s['prev'] += .035 * (s['noise'] - s['prev'])
    env = attack(t, .055) * decay(max(0, t - .055), .05)
    return (s['noise'] - s['prev']) * env


def pickup(t, r, s):
    # Two overlapping bell notes, without a phase jump between notes.
    def bell(local, freq):
        if local < 0:
            return 0.0
        return attack(local, .005) * decay(local, .13) * (
            tone(TAU * freq * local) + .25 * tone(TAU * freq * 2.01 * local))
    return bell(t, 740) + .8 * bell(t - .085, 1110)


def click(t, r, s):
    return (tone(TAU * 900 * t) * decay(t, .012)
            + .12 * r.uniform(-1, 1) * decay(t, .004))


def shield(t, r, s):
    # Bright inharmonic metal partials distinguish a block from a flesh hit.
    return (tone(TAU * 620 * t) * decay(t, .10)
            + .55 * tone(TAU * 1010 * t) * decay(t, .065)
            + .28 * tone(TAU * 1670 * t) * decay(t, .04)
            + .26 * r.uniform(-1, 1) * decay(t, .012))


# Target peaks leave headroom; short interface sounds are intentionally quieter
# than combat feedback. Individual effects can still be pitched by the game.
SOUNDS = {
    'hit': (.22, .78, hit),
    'ko': (.55, .82, ko),
    'jump': (.19, .35, jump),
    'throw': (.21, .40, throw),
    'pickup': (.32, .38, pickup),
    'click': (.065, .22, click),
    'shield': (.28, .56, shield),
}


def samples(name):
    return render(name, *SOUNDS[name])


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    for name in SOUNDS:
        data = samples(name)
        path = OUT / ('sfx_' + name + '.wav')
        with wave.open(str(path), 'wb') as wav:
            wav.setnchannels(1)
            wav.setsampwidth(2)
            wav.setframerate(RATE)
            wav.writeframes(struct.pack('<%dh' % len(data), *data))
        print(path)


if __name__ == '__main__':
    main()
