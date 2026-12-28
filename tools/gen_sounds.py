#!/usr/bin/env python3
"""
Computes the mod's own sounds and writes them to src/main/resources/assets/blockflight/sounds:

  siren.ogg                 the Drone Alarm: one wail that the game plays in a loop. It's the siren that warned towns of air raids: a motor turns two rotors with
                            openings past a housing with as many, and each chops the air into a tone. With 10 and 12 openings the two are a minor third apart. The
                            wail comes from switching the motor on and off: the rotors speed up, and run down again.
  interceptor_launch.ogg    a Drone Interceptor's shot, heard at its tubes: a crack, then the roar of a rocket that gets duller and quieter as it goes.
  interceptor_incoming.ogg  the last second of a shot, heard at the drone: a whoosh that swells until the drone blows up. If it doesn't, the rest is how it goes by.
  finder.ogg                the Direction Finder: a second of soft beeps in a loop. The louder the radio it hears, the faster and higher the game plays them.
  motor_<frame>_low_<place>.ogg   a drone's four motors with their props, a loop at low revs and one at high ones. Minecraft plays a sound at most twice as fast or
  motor_<frame>_high_<place>.ogg  half as fast, and real motors change more than that between idling and full throttle: client/sound/MotorSound fades from one to
                                  the other. The place is "outside", or "onboard" for the drone's own microphone (what its pilot hears in the goggles).

Run from the repo root: python3 tools/gen_sounds.py [--copies FOLDER] [sound...]. Takes about a minute and needs nothing but Python to compute them. Packing them
takes oggenc and oggdec (vorbis-tools); without them it runs those in a container with Docker. --copies also writes them as WAV files.
"""
import array
import cmath
import functools
import math
import os
import random
import shutil
import struct
import subprocess
import sys
from multiprocessing import Pool

OUT = os.path.join("src", "main", "resources", "assets", "blockflight", "sounds")
RATE = 44100

# ---------------------------------------------------------------- the siren: what it sounds like
OPENINGS = (10, 12)       # of the two rotors
TOP = 48.3                # turns per second at full speed: tones of 483 and 580 Hz
MOTOR_ON, WAIL = 2.4, 5.0 # seconds: how long the motor is on, and one whole wail
PULL = 0.56               # how hard the motor pulls: more = it climbs faster
DRAG = 0.45               # how hard the air brakes the rotors: more = it falls faster and lower
RASP = 0.10               # how uneven the openings are: makes it rough
BITE = 1.6                # how hard the horn is driven: makes it harsh
AIR = 0.05                # the rush of air
ECHO = 0.30               # the echo from the houses around

HARMONICS = 27            # the highest one is just under what a sound file can hold


def rotor():
    """The speed of the rotors (1 = full) for every sample of one wail, from the moment the motor goes on. It ends as it begins."""
    n, dt = round(WAIL * RATE), 1 / RATE
    u, speed = 0.5, []
    for _ in range(4):    # until one wail is like the last
        speed = []
        for i in range(n):
            speed.append(u)
            pull = min(PULL, (1 - u) / 0.3 + DRAG) if i < MOTOR_ON * RATE else 0.0  # an electric motor doesn't get past its top speed
            u += (pull - DRAG * u * u) * dt
    return speed


def wave():
    """One opening going by: the air pressure, bright and a little hollow, as the odd harmonics are the stronger ones."""
    size = 4096
    out = [0.0] * (size + 1)
    for h in range(1, HARMONICS + 1):
        a = (1.0 if h % 2 else 0.7) / h ** 0.95
        for i in range(size + 1): out[i] += a * math.sin(2 * math.pi * h * i / size + 0.7 * h)
    top = max(map(abs, out))
    return [x / top for x in out]


def band(kind, hz, q=0.707, gain=0.0):
    """The numbers of a filter: "low" or "high" pass, or a "peak" of `gain` dB."""
    w = 2 * math.pi * hz / RATE
    c, a = math.cos(w), math.sin(w) / (2 * q)
    if kind == "peak":
        g = 10 ** (gain / 40)
        b0, b1, b2, a0, a1, a2 = 1 + a * g, -2 * c, 1 - a * g, 1 + a / g, -2 * c, 1 - a / g
    else:
        s = 1 if kind == "high" else -1
        b0, b1, b2, a0, a1, a2 = (1 + s * c) / 2, -s * (1 + s * c), (1 + s * c) / 2, 1 + a, -2 * c, 1 - a
    return b0 / a0, b1 / a0, b2 / a0, a1 / a0, a2 / a0


def filtered(x, *bands):
    """Runs filters over a loop. They start with its end, so that it's still a loop afterwards."""
    for b0, b1, b2, a1, a2 in bands:
        x1 = x2 = y1 = y2 = 0.0
        out = []
        for part in (x[-RATE // 4:], x):
            out = []
            for v in part:
                y = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                x2, x1, y2, y1 = x1, v, y1, y
                out.append(y)
        x = out
    return x


def tones(speed):
    """Both rotors. In one wail they make a whole number of turns, so its end runs on into its beginning."""
    n = len(speed)
    turns = round(sum(speed) * TOP / RATE)
    step = turns / sum(speed)
    table = wave()
    size = len(table) - 1
    out, turn = [], 0.0
    for u in speed:
        v = 0.0
        for k, openings in enumerate(OPENINGS):
            p = turn * openings % 1.0 * size
            i = int(p)
            rough = 1 + RASP * (math.sin(2 * math.pi * turn + 2 * k) + 0.6 * math.sin(4 * math.pi * turn + 1 + k))
            v += (table[i] + (table[i + 1] - table[i]) * (p - i)) * rough
        out.append(v * 0.5 * u ** 1.1)  # louder the faster it turns
        turn += u * step
    assert abs(turn - turns) < 1e-6 * n
    return out


def echo(x, rng):
    """What comes back from around: a few walls, and a tail of many small ones. Around the loop, so that the end is heard in the beginning."""
    n = len(x)
    far = filtered(x, band("low", 2200), band("high", 250))
    taps = [(0.11, 0.50), (0.19, -0.42), (0.31, 0.36), (0.47, -0.28), (0.68, 0.20)]
    t = 0.08
    while t < 1.9:
        taps.append((t, rng.choice((-1, 1)) * 0.17 * math.exp(-t / 0.6)))
        t += rng.uniform(0.015, 0.045)
    out = [0.0] * n
    for delay, gain in taps:
        d = round(delay * RATE)
        out = [a + gain * b for a, b in zip(out, far[-d:] + far[:-d])]
    return out


def siren():
    rng = random.Random(1940)
    speed = rotor()
    dry = tones(speed)
    # The rush of air, stronger the faster they turn.
    air = filtered([rng.gauss(0, 1) for _ in speed], band("high", 700), band("low", 5000))
    dry = [a + AIR * b * u * u for a, b, u in zip(dry, air, speed)]
    # The horn: nothing low gets out of it, and it's loudest where ears are sharp.
    dry = filtered(dry, band("high", 260), band("peak", 1300, 0.9, 6), band("peak", 2900, 1.0, 7), band("low", 6500))
    drive = BITE / rms(dry) * 0.35
    dry = [math.tanh(drive * v + 0.15) for v in dry]
    dry = filtered(dry, band("high", 180), band("low", 9000))
    wet = echo(dry, rng)
    k = ECHO * rms(dry) / rms(wet)
    x = [a + k * b for a, b in zip(dry, wet)]
    print("rotors: %.0f to %.0f and %.0f to %.0f Hz" % tuple(TOP * o * s for o in OPENINGS for s in (min(speed), max(speed))))
    return loudest(x)


# ---------------------------------------------------------------- the interceptor
SHOT = 1.0                # seconds until the drone blows up: InterceptorBlockEntity.WHOOSH_TICKS
GOING = 0.9               # how fast the launch gets duller and quieter, in seconds: more = it stays longer
CRACKLE = 0.9             # how much a rocket's roar tears: 0 = an even rush
SWELL = 2.9               # how much louder the whoosh gets within its second: more = it starts quieter
WHOOSH = (420, 2700)      # its pitch when it starts and when it's there (Hz)
HEADROOM = 0.70           # their highest peak: packing makes the peaks of a noise higher


def loudest(x, peak=0.89):
    """As loud as it can be without clipping."""
    top = max(map(abs, x))
    return [v * peak / top for v in x]


def noise(seconds, seed):
    rng = random.Random(seed)
    return [rng.gauss(0, 1) for _ in range(round(seconds * RATE))]


def moving(x, hz, q=0.7, kind="low"):
    """A "low" pass or a "band" pass whose frequency moves: hz gives it for a time in seconds."""
    low = mid = f = 0.0
    out = []
    for i, v in enumerate(x):
        if i % 32 == 0: f = 2 * math.sin(math.pi * min(hz(i / RATE), RATE / 7) / RATE)
        low += f * mid
        mid += f * (v - low - mid / q)
        out.append(low if kind == "low" else mid / q)
    return out


def at_rms(x, level):
    k = level / rms(x)
    return [k * v for v in x]


def tearing(seconds, seed):
    """How a rocket's roar goes up and down: its jet tears the air, in steep bursts."""
    slow = at_rms(moving(moving(noise(seconds, seed), lambda t: 55), lambda t: 55), 1.0)
    return [1 + CRACKLE * max(0.0, v) ** 1.5 for v in slow]


def launch():
    long = 3.2
    roar = at_rms(moving(noise(long, 7), lambda t: 550 + 5600 * math.exp(-t / GOING), 0.6), 0.30)
    rumble = at_rms(moving(moving(noise(long, 8), lambda t: 110), lambda t: 110), 0.26)
    hiss = at_rms(moving(noise(long, 9), lambda t: 3800, 0.9, "band"), 0.16)
    tear = tearing(long, 10)
    crack = moving(noise(0.25, 12), lambda t: 2200, 0.8, "band")
    out = []
    for i in range(len(roar)):
        t = i / RATE
        jet = math.tanh(1.5 * ((roar[i] + hiss[i] * math.exp(-t / 0.35)) * tear[i] + rumble[i]))
        loud = min(1, t / 0.03) * (1 if t < 0.3 else math.exp((0.3 - t) / GOING)) * min(1, (long - t) / 0.5)
        out.append(jet * loud + (0.9 * crack[i] * math.exp(-t / 0.02) if i < len(crack) else 0))
    return loudest(filtered_once(out, band("high", 35)), HEADROOM)


def incoming():
    long = SHOT + 0.5
    def near(t): return min(1, t / SHOT)
    def pitch(t):
        a, b = WHOOSH
        return a * (b / a) ** near(t) ** 1.5 if t < SHOT else 620 + (b - 620) * math.exp((SHOT - t) / 0.07)
    whoosh = at_rms(moving(noise(long, 21), pitch, 1.5, "band"), 0.34)
    roar = at_rms(moving(noise(long, 22), lambda t: 220 + 1100 * near(t) ** 2, 0.7), 0.30)
    tear = tearing(long, 23)
    out = []
    for i in range(len(whoosh)):
        t = i / RATE
        loud = math.exp(SWELL * (t / SHOT - 1)) if t < SHOT else math.exp((SHOT - t) / 0.09)
        out.append(math.tanh(1.6 * (whoosh[i] + roar[i] * tear[i])) * loud * min(1, t / 0.02) * min(1, (long - t) / 0.1))
    return loudest(filtered_once(out, band("high", 60)), HEADROOM)


def filtered_once(x, b):
    """One filter over a sound that isn't a loop."""
    b0, b1, b2, a1, a2 = b
    x1 = x2 = y1 = y2 = 0.0
    out = []
    for v in x:
        y = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, v, y1, y
        out.append(y)
    return out


# ---------------------------------------------------------------- the direction finder
BEEP = 520                # Hz, half as many to twice as many in the game (client/sound/FinderSound)
BEEPS, SOUNDING = 6, 0.55 # beeps a second, and how much of the time there's one
REED = {1: 0, 2: -15, 3: -13, 4: -27, 5: -24, 7: -34}      # its tones, dB: the more of the odd ones the more it's like a reed
HISS = -31                # the receiver's noise under it, dB


def finder():
    """A whole number of beeps of a whole number of waves, so that the end runs on into the beginning."""
    air = filtered(noise(1.0, 33), band("high", 900), band("low", 4200))
    out = []
    for i in range(RATE):
        t = i / RATE
        since = t * BEEPS % 1.0 / BEEPS
        left = SOUNDING / BEEPS - since
        gate = 0.0 if left <= 0 else math.sin(min(1, since / 0.010) * math.pi / 2) ** 2 * math.sin(min(1, left / 0.028) * math.pi / 2) ** 2
        out.append(gate * sum(10 ** (level / 20) * math.sin(2 * math.pi * BEEP * h * t) for h, level in REED.items()))
    k = 0.42 / max(map(abs, out))
    return [k * v + h for v, h in zip(out, at_rms(air, 10 ** (HISS / 20) * 0.42))]


def check_finder(x, name):
    steps, seam = [abs(b - a) for a, b in zip(x, x[1:])], abs(x[0] - x[-1])
    print("%s: %.2f s, peak %.2f, %.1f dB on average; seam %.3f (steps up to %.3f)" % (name, len(x) / RATE, max(map(abs, x)), db(rms(x)), seam, max(steps)))
    assert len(x) == RATE and max(map(abs, x)) < 0.6, "it's soft"
    assert seam <= sorted(steps)[int(0.9 * len(steps))], "a click where the loop begins again"
    assert -17 < db(rms(x)) < -12


# ---------------------------------------------------------------- the motors
# How fast they turn at full throttle (turns per second), after the reference builds in the README: the motor's KV times what the pack gives under load.
FULL = {"3in": 675, "5in": 475, "7in": 343, "10in": 223}
LOW, HIGH = 0.29, 0.62    # the revs the two loops are made at, as a part of the full ones: client/sound/MotorSound has the same numbers
LOOP = 1 << 18            # samples: 5.9 seconds. (A power of two, for the Fourier transform.)
STEP = 64                 # samples between two values of what changes slowly
BLADES = 3                # of a prop

# The numbers below are measured in recordings of real FPV drones: "The Sound of Drone Racing" by DV8 Racing (Wikimedia Commons, CC BY 3.0), filmed on board;
# "Drones and UAVs" by qubodup and "Tiny Hawk 2 short flight" by Sadiquecat (Freesound, CC0), heard from outside. Nothing of them is in the mod.
#
# How strong each tone is, in dB against the blades going by (3 times a turn), by how many times a turn it comes. On board the frame hums with every turn, and the
# higher tones hardly get to the microphone. 42 is the electric whine: a motor has 7 pairs of magnets, and each goes through 6 steps.
TONES = {
    ("outside", "low"): {1: -18, 2: -23, 3: 0, 4: -24, 5: -21, 6: -5.5, 7: -27, 8: -17, 9: -7, 12: -10, 15: -10.5, 18: -10, 21: -14, 24: -18, 27: -21, 30: -23, 33: -25, 36: -27, 42: -17},
    ("outside", "high"): {1: -18, 2: -24, 3: 0, 4: -22, 5: -25, 6: -7, 7: -27, 8: -19, 9: -12, 12: -17, 15: -20, 18: -23, 21: -26, 24: -29, 27: -32, 30: -35, 42: -27},
    ("onboard", "low"): {1: 5, 2: -7, 3: 0, 4: -16, 5: -17, 6: -10, 7: -23, 8: -21, 9: -14, 12: -20, 15: -21, 18: -24, 21: -28, 24: -31, 27: -34, 42: -27},
    ("onboard", "high"): {1: 4, 2: -5, 3: 0, 4: -16, 5: -17, 6: -11, 7: -22, 8: -21, 9: -17, 12: -23, 15: -26, 18: -30, 21: -34, 24: -38},
}
# The rush of the air: (Hz, dB of the whole sound in the octave around it).
RUSH = {
    ("outside", "low"): [(75, -50), (150, -38), (425, -23), (850, -21), (1700, -15.5), (3400, -8), (6800, -14), (12000, -24)],
    ("outside", "high"): [(75, -50), (150, -36), (425, -20), (850, -13), (1700, -10), (3400, -11), (6800, -21), (12000, -36)],
    ("onboard", "low"): [(75, -26), (150, -17), (425, -14), (850, -15.5), (1700, -20), (3400, -22), (6800, -31), (12000, -44)],
    ("onboard", "high"): [(75, -26), (150, -18), (425, -15), (850, -16), (1700, -20), (3400, -24), (6800, -33), (12000, -48)],
}
# The 3" is so high that its high loop has to be softer to be no harsher than the real one.
TONES["3in"] = {1: -16, 2: -22, 3: 0, 4: -23, 5: -26, 6: -10, 7: -29, 8: -22, 9: -16, 12: -22, 15: -26, 18: -30, 21: -34, 24: -38}
RUSH["3in"] = [(75, -50), (150, -34), (425, -18), (850, -13), (1700, -12.5), (3400, -16), (6800, -28), (12000, -46)]

# No two motors turn equally fast: the flight controller changes each one's revs all the time. They beat against each other many times a second, which is the growl
# of a drone. (Nearly equal ones beat slowly, like an organ.) As parts of the revs: how far they are apart, how much each wanders by itself, all of them together,
# and the shiver on top. At high revs less so: at full power they all are at their limit.
APART, ALONE, TOGETHER, SHIVER = (-0.031, -0.008, 0.011, 0.029), 0.012, 0.009, 0.0012
CLOSER = {("outside", "low"): 1.0, ("outside", "high"): 0.55, ("onboard", "low"): 1.0, ("onboard", "high"): 0.9}
# Which tones flutter together, how many times a second, and how much: that's the turbulence a prop turns in.
FLUTTER = (((1, 2, 4, 5, 7, 8), 1.5, 0.25), ((3,), 2, 0.30), ((6,), 3, 0.38), ((9, 12), 5, 0.42), ((15, 18, 21), 7, 0.45), ((24, 27, 30, 33, 36), 9, 0.50), ((42,), 3, 0.35))


def fourier(a):
    """From tones to samples (or back, but for the direction). In place; as many as a power of two."""
    n, j = len(a), 0
    for i in range(1, n):
        bit = n >> 1
        while j & bit:
            j ^= bit
            bit >>= 1
        j |= bit
        if i < j: a[i], a[j] = a[j], a[i]
    size = 2
    while size <= n:
        half = size >> 1
        w = [cmath.exp(2j * math.pi * k / size) for k in range(half)]
        for start in range(0, n, size):
            for k in range(half):
                u, v = a[start + k], a[start + k + half] * w[k]
                a[start + k], a[start + k + half] = u + v, u - v
        size <<= 1
    return a


def wander(rng, corner, most):
    """Something that goes up and down at random around 0, by 1 on average, up to about `corner` times a second. Every STEP samples; fits into the loop."""
    n, seconds = LOOP // STEP, LOOP / RATE
    a = [0j] * n
    for j in range(1, min(n // 2, int(most * seconds))): a[j] = rng.gauss(0, 1) / (1 + (j / seconds / corner) ** 2) * cmath.exp(2j * math.pi * rng.random())
    x = [v.real for v in fourier(a)]
    k = rms(x)
    return [v / k for v in x]


def between(points, hz):
    """The level at a frequency, on straight lines between the points (on a scale of octaves)."""
    if hz <= points[0][0]: return points[0][1] - 12 * math.log2(points[0][0] / hz)
    for (f0, a), (f1, b) in zip(points, points[1:]):
        if hz <= f1: return a + (b - a) * math.log(hz / f0) / math.log(f1 / f0)
    return points[-1][1] - 18 * math.log2(hz / points[-1][0])


def rush(rng, points, higher):
    """Noise that's as loud in each octave as the points say. higher: all of it, by this factor."""
    a, d = [0j] * LOOP, RATE / LOOP
    for j in range(8, int(16000 / d)):
        hz = j * d
        power = 10 ** (between(points, hz / higher) / 10) * d / (hz * math.log(2))     # an octave is hz * ln 2 wide
        a[j] = math.sqrt(power) * complex(rng.gauss(0, 1), rng.gauss(0, 1))
    return [v.real for v in fourier(a)]


def motors(frame, loop, place):
    """All four, each for a whole number of turns, so that the end runs on into the beginning."""
    rng = random.Random("%s %s %s" % (frame, loop, place))
    kind = frame if (frame, loop, place) == ("3in", "high", "outside") else (place, loop)
    levels, closer = TONES[kind], 0.45 if kind == frame else CLOSER[kind]
    revs = FULL[frame] * (LOW if loop == "low" else HIGH)
    together = wander(rng, 0.9, 25)
    out, passing, size = [0.0] * LOOP, [0.0] * LOOP, 4096
    for m in range(4):
        alone, shiver = wander(rng, 0.9, 25), wander(rng, 14, 60)
        speed = [1 + APART[m] * closer + TOGETHER * closer * a + ALONE * closer * b + SHIVER * c for a, b, c in zip(together, alone, shiver)]
        turns = round(sum(speed) / len(speed) * revs * LOOP / RATE)
        k = turns / (sum(speed) * STEP)
        parts = []    # one turn of each group of tones, and how loud it is over time
        for orders, times, much in FLUTTER:
            table = [0.0] * (size + 1)
            heard = [o for o in orders if o in levels and o * revs <= (11000 if loop == "low" else 12500)]     # (played faster, more wouldn't fit into a sound file)
            for o in heard:
                level, phase = 10 ** ((levels[o] + rng.uniform(-2, 2)) / 20), rng.uniform(0, 2 * math.pi)
                for i in range(size + 1): table[i] += level * math.sin(2 * math.pi * o * i / size + phase)
            if heard: parts.append((table, [math.exp(much * v) for v in wander(rng, times, 60)]))
        turn, pace = 0.0, 2 * math.pi * BLADES
        for c in range(LOOP // STEP):
            d, then, at = speed[c] * k, (c + 1) % (LOOP // STEP), c * STEP
            now = [(table, gain[c], (gain[then] - gain[c]) / STEP) for table, gain in parts]
            for i in range(STEP):
                q = turn % 1.0 * size
                j = int(q)
                q -= j
                v = 0.0
                for table, gain, slope in now:
                    a = table[j]
                    v += (a + (table[j + 1] - a) * q) * (gain + slope * i)
                out[at + i] += v
                passing[at + i] += math.sin(pace * turn)
                turn += d
        assert abs(turn - turns) < 1e-3, "not a whole number of turns"
    # The rush gets higher with the blades, but not as fast: and it comes in puffs, as they go by.
    blades = revs * BLADES / 550
    higher = blades ** 0.35 if place == "onboard" else blades ** 0.6 if loop == "low" else (FULL[frame] / FULL["5in"]) ** 0.5
    air, slow = rush(rng, RUSH[kind], higher), wander(rng, 2.5, 30)
    air = [v * (1 + 0.22 * b) * math.exp(0.16 * slow[i // STEP]) for i, (v, b) in enumerate(zip(air, passing))]
    share = min(0.75, rms(air) ** 2)     # of the whole sound's power
    x = [a + b for a, b in zip(at_rms(out, math.sqrt(1 - share)), at_rms(air, math.sqrt(share)))]
    x = at_rms([math.tanh(0.338 * v) for v in x], 0.24)     # only the highest peaks get rounder
    return x if max(map(abs, x)) < 0.93 else loudest(x, 0.93)


def check_motor(x, name):
    """That it's a loop without a click, as loud as the others, hardly gets louder and quieter, and isn't harsh at full throttle."""
    steps = sorted(abs(b - a) for a, b in zip(x, x[1:]))
    seam = abs(x[0] - x[-1])
    parts = tenths(x)
    high = "high" in name
    fastest = 1 / HIGH if high else 0.45 / LOW     # how much faster it's played: at full throttle, or halfway from one loop to the other (client/sound/MotorSound)
    power = [abs(v) ** 2 for v in fourier([complex(v) for v in x])[:LOOP // 2]]
    sharp = 10 * math.log10(sum(power[int(4000 / fastest * LOOP / RATE):]) / sum(power))
    print("%s: %.2f s, peak %.2f, %.1f dB on average, %.1f to %.1f dB; seam %.3f (steps up to %.3f); above 4 kHz at its fastest: %.0f dB of it"
          % (name, len(x) / RATE, max(map(abs, x)), db(rms(x)), min(parts), max(parts), seam, steps[-1], sharp))
    assert max(map(abs, x)) < 0.99, "it clips"
    assert seam <= steps[int(0.998 * len(steps))], "a click where the loop begins again"
    assert -13.5 < db(rms(x)) < -11.5, "not as loud as the others"
    assert max(parts) - min(parts) < 9, "it pumps"
    assert sharp < -5, "harsh"     # (real ones: -6 and less)


# ---------------------------------------------------------------- checks
def rms(x): return math.sqrt(sum(v * v for v in x) / len(x))


def db(v): return 20 * math.log10(max(v, 1e-9))


def tenths(x, size=RATE // 10): return [db(rms(x[i:i + size])) for i in range(0, len(x) - size // 2, size)]


def check_once(x, name):
    """That a sound that's played once is loud, and silent at its end."""
    parts = tenths(x)
    print("%s: %.2f s, peak %.2f; every tenth of a second: %s dB" % (name, len(x) / RATE, max(map(abs, x)), " ".join("%.0f" % p for p in parts)))
    assert max(map(abs, x)) < 0.999, "it clips"
    assert max(parts) > -15, "too quiet"
    assert db(rms(x[-RATE // 100:])) < -40, "it's cut off"
    return parts


def check_launch(x, name):
    parts = check_once(x, name)
    assert max(parts[:4]) == max(parts), "it's loudest when it starts"
    assert all(b < a + 3 for a, b in zip(parts[3:], parts[4:])), "it goes away evenly"


def check_incoming(x, name):
    parts = check_once(x, name)
    there = round(SHOT * 10)
    assert max(parts) == parts[there - 1], "it's loudest right before the blast"
    assert all(b > a - 1.5 for a, b in zip(parts[:there - 1], parts[1:there])), "it only gets louder until then"
    assert parts[there - 1] - parts[0] > 14, "it doesn't come closer"


def check(x, name):
    """That it's a loop without a click, loud, and doesn't fade away on the way down."""
    steps = [abs(b - a) for a, b in zip(x, x[1:])]
    seam = abs(x[0] - x[-1])
    pieces = [rms(x[i:i + RATE // 10]) for i in range(0, len(x), RATE // 10)]
    print("%s: %.2f s, peak %.2f, %.1f dB on average, %.1f to %.1f dB; seam %.3f (steps up to %.3f)"
          % (name, len(x) / RATE, max(map(abs, x)), db(rms(x)), db(min(pieces)), db(max(pieces)), seam, max(steps)))
    assert max(map(abs, x)) < 0.99, "it clips"
    assert seam <= sorted(steps)[int(0.995 * len(steps))], "a click where the loop begins again"
    assert db(rms(x)) > -16, "too quiet"
    assert db(min(pieces)) > -24, "it fades away on the way down"


# ---------------------------------------------------------------- files
def wav(x):
    data = array.array("h", (round(max(-1, min(1, v)) * 32767) for v in x)).tobytes()
    return b"RIFF" + struct.pack("<I4s4sIHHIIHH4sI", 36 + len(data), b"WAVE", b"fmt ", 16, 1, 1, RATE, 2 * RATE, 2, 16, b"data", len(data)) + data


def samples(data):
    """The samples of a WAV file with one channel."""
    at = data.index(b"data") + 8
    a = array.array("h")
    a.frombytes(data[at:at + (len(data) - at) // 2 * 2])
    return [v / 32767 for v in a]


def vorbis(tool, *options, data):
    """Runs oggenc or oggdec, here or in a container."""
    command = [tool, *options]
    if not shutil.which(tool):
        command = ["docker", "run", "--rm", "-i", "alpine:3.24.3", "sh", "-c", "apk add --no-cache vorbis-tools >/dev/null 2>&1 && exec " + " ".join(command)]
    return subprocess.run(command, input=data, stdout=subprocess.PIPE, check=True).stdout


SOUNDS = {"siren": (siren, check), "interceptor_launch": (launch, check_launch), "interceptor_incoming": (incoming, check_incoming), "finder": (finder, check_finder)}
for f in FULL:
    for l in ("low", "high"):
        for p in ("outside", "onboard"): SOUNDS["motor_%s_%s_%s" % (f, l, p)] = (functools.partial(motors, f, l, p), check_motor)


def make(name, copies=None):
    compute, test = SOUNDS[name]
    sound = compute()
    test(sound, name + " computed")
    # A fixed serial number, so that the same sound makes the same file.
    packed = vorbis("oggenc", "-Q", "-q", "5", "--serial", "1", "-o", "-", "-", data=wav(sound))
    # What the game gets.
    unpacked = samples(vorbis("oggdec", "-Q", "-o", "-", "-", data=packed))
    assert len(unpacked) == len(sound), "packing changed its length: %d, %d" % (len(unpacked), len(sound))
    test(unpacked, name + " packed")
    path = os.path.join(OUT, name + ".ogg")
    os.makedirs(OUT, exist_ok=True)
    with open(path, "wb") as f: f.write(packed)
    print("%s: %d KB" % (path, len(packed) // 1024))
    if copies:
        with open(os.path.join(copies, name + ".wav"), "wb") as f: f.write(wav(unpacked))


if __name__ == "__main__":
    args = sys.argv[1:]
    folder = None
    if "--copies" in args:
        at = args.index("--copies")
        folder = args[at + 1]
        del args[at:at + 2]
    with Pool(6) as pool: pool.map(functools.partial(make, copies=folder), args or list(SOUNDS), chunksize=1)
