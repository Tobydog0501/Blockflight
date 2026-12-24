#!/usr/bin/env python3
"""
Computes the mod's own sounds and writes them to src/main/resources/assets/blockflight/sounds:

  siren.ogg                 the Drone Alarm: one wail that the game plays in a loop. It's the siren that warned towns of air raids: a motor turns two rotors with
                            openings past a housing with as many, and each chops the air into a tone. With 10 and 12 openings the two are a minor third apart. The
                            wail comes from switching the motor on and off: the rotors speed up, and run down again.
  interceptor_launch.ogg    a Drone Interceptor's shot, heard at its tubes: a crack, then the roar of a rocket that gets duller and quieter as it goes.
  interceptor_incoming.ogg  the same shot, heard at the drone: a whoosh that swells for one second, until the drone blows up. If it doesn't, the rest is how it goes by.

Run from the repo root: python3 tools/gen_sounds.py [--copies FOLDER] [sound...]. Takes about ten seconds and needs nothing but Python to compute them. Packing them
takes oggenc and oggdec (vorbis-tools); without them it runs those in a container with Docker. --copies also writes them as WAV files.
"""
import array
import math
import os
import random
import shutil
import struct
import subprocess
import sys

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
SHOT = 1.0                # seconds from the shot until the drone blows up: InterceptorBlockEntity.SHOT_TICKS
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


SOUNDS = {"siren": (siren, check), "interceptor_launch": (launch, check_launch), "interceptor_incoming": (incoming, check_incoming)}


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
    for sound_name in args or SOUNDS: make(sound_name, folder)
