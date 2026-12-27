"""
The drones, one per frame size, after the reference builds in the README. In centimetres from the quad's centre: x to the right, y up, the nose to -z.

They fill the hitboxes in entity/DroneHitboxes.java (the unit test ModelFilesTest checks that), and their legs reach the ground they rest on.
"""
import math

from . import mats as M, parts as P
from .shapes import Shape, aim, bar, box, cube, cut, drum, plate

# Half the height of the box a parked drone rests on (Presets.java: hitboxSize * 0.4 / 2; DroneHitboxes.java has it as legs).
REST = {"3in": 3.2, "5in": 5.0, "7in": 6.6, "10in": 9.0}
SIGNS = ((-1, -1), (1, -1), (-1, 1), (1, 1))     # front left, front right, rear left, rear right
DENSITY = {"3in": 6.0, "5in": 5.0, "7in": 4.4, "10in": 4.0}
LIPOS = {"3in": (4, 650), "5in": (6, 1300), "7in": (6, 3000), "10in": (6, 6000)}


def mirrored(points):
    """An outline from its right half, front to back."""
    return [(-x, z) for x, z in points] + [(x, z) for x, z in reversed(points)]


class Drone:
    """The parts of one drone, each drawn on its own: `groups` by name. fine: close up; else for far away."""

    def __init__(self, m, frame, fine=True):
        self.m, self.frame, self.fine = m, frame, fine
        self.color = M.FRAME[frame]
        self.groups, self.pivots = {}, {}
        getattr(self, "build_" + frame)()

    def put(self, name, *shapes):
        self.groups.setdefault(name, Shape()).add(*shapes)

    def motors(self, motor, reach):
        self.motor, self.reach = motor, reach
        for sx, sz in SIGNS: self.put("arms", motor.base().move(sx * reach, 0, sz * reach))
        self.put("bell", motor.bell())
        for keep in P.BROKEN: self.put("blade_%d" % round(keep * 100), motor.blade(keep))
        self.pivots["motor"] = (reach, 0, reach)

    def leg(self, *where, k):
        """A leg on an arm. Its strut and its foot are parts of their own, as the game makes the legs longer for a big warhead."""
        for name, piece in zip(("arms", "legs", "feet"), P.leg(self.m, *where, self.fine, k)):
            if piece: self.put(name, piece)

    def antennas(self, at, direction, tail, k, scale=1.0):
        """One group per video transmitter: only the fitted one's is drawn. In the place of one there can be a spool of fiber at the tail; k: how big, against a 5"."""
        self.put("vtx_fiber", P.spool(self.m, self.fine).scale(k).move(0, -0.4 * k, tail + 0.1 * k))
        for kind in ("25mw", "400mw", "1w", "1g3"): self.put("vtx_" + kind, aim(P.antenna(self.m, kind, self.fine).scale(scale), at, direction))

    # -------------------------------------------------------------- 5", 7" and 10": two plates with the arms and the electronics between them
    def stacked(self, reach, belly, plate_t, arm_t, arm_w, pad, deck, half, nose, tail, posts, motor, camera, pack, straps, wires, ties, leg_back, lower=(), upper=(), antenna=1.0,
                plug_z=None, board_z=0.0):
        """
        The usual build: a lower plate, four arms on it, posts, an upper plate with the pack strapped on top. half: half the width of the plates; nose, tail: where
        they begin and end; posts: where they stand (x, z); lower, upper: holes in the plates.
        """
        m, fine, color = self.m, self.fine, self.color
        ground = -REST[self.frame]
        k = half / 1.95                               # against the 5"
        top = deck + plate_t
        y1, y2 = belly + plate_t, belly + plate_t + arm_t           # the arms lie between these
        carbon, edge = m("carbon"), m("layers")
        self.put("frame", plate(mirrored([(1.1 * k, nose - 0.5 * k), (half, nose + 0.7 * k), (half, tail - 1.3 * k), (1.1 * k, tail)]), belly, y1, carbon, edge, lower if fine else ()))
        w = half - 0.05 * k
        shape = [(0.95 * k, nose), (w, nose + 1.2 * k)]
        if fine:                                      # notches for the straps
            for z, width in straps: shape += [(w, z - width / 2 - 0.35), (w - 0.3 * k, z - width / 2 - 0.05), (w - 0.3 * k, z + width / 2 + 0.05), (w, z + width / 2 + 0.35)]
        self.put("frame", plate(mirrored(shape + [(w, tail - 1.4 * k), (0.95 * k, tail - 0.1 * k)]), deck, top, m("carbon", seed=2), edge, upper if fine else ()))
        for i, (sx, sz) in enumerate(SIGNS):
            self.put("arms", P.arm(m, sx, sz, reach, y1, y2, arm_w * 1.5, pad, 1.2 * k, fine))
            self.leg(sx, sz, reach, y1, y2, ground, arm_w, leg_back, k=k)
            if fine: self.put("arms", P.motor_wires(m, sx, sz, 2.4 * k, reach * math.sqrt(2) - motor["r"] * 0.9, y2, wires, ties, arm_w, arm_t))
        brace = 0.14 * k
        if fine: self.put("frame", box(-half, y2, board_z - 1.75 * k, half, y2 + brace, board_z + 1.75 * k, carbon, bottom=None, left=edge, right=edge, front=edge, back=edge))
        for x, z in posts:
            for s in (-1, 1):
                self.put("frame", P.standoff(m, s * x, z, y1 if abs(z - board_z) > 1.75 * k + 0.2 else y2 + brace, deck, color, 0.23 if k == 1 else 0.28, fine))
                if fine: self.put("frame", P.bolt(m, s * x, top, z), P.bolt(m, s * x, belly, z, up=False))
        self.motors(P.Motor(m, y2, color=color, fine=fine, **motor), reach)

        # Electronics between the plates: speed controller, flight controller, and at the back the video transmitter with its cooler.
        e0 = y2 + brace + 0.16
        e1 = e0 + (0.48 if k == 1 else 0.75)
        z = board_z
        self.put("frame", P.circuit(m, -1.75, e0, z - 1.7, 1.75, z + 1.7, 1, mask=(0.09, 0.095, 0.11)), P.circuit(m, -1.75, e1, z - 1.7, 1.75, z + 1.7, 2))
        back = tail - 2.05
        vtx_y = y2 + 0.08
        if fine:
            self.put("frame", P.circuit(m, -1.25, vtx_y, back - 1.15, 1.25, back + 1.15, 3), box(-1.1, vtx_y + 0.14, back - 1.0, 1.1, vtx_y + 0.52, back + 1.0, m("fins", M.LIGHT), bottom=None))
            for x, dz, w_, d, c in ((1.45, -0.6, 0.5, 1.2, M.WHITE), (-1.45, 0.5, 0.5, 1.2, M.WHITE), (0.2, 1.35, 1.1, 0.5, M.BLACK), (-0.5, -1.35, 1.2, 0.5, M.BLACK)):
                self.put("frame", cube(w_, 0.3, d, m("plastic", c), top=None).move(x, e1 - 0.15, z + dz))
            self.put("frame", drum([(0, 0.12, 0.40, m("metal", M.LIGHT)), (0.12, 1.5, 0.43)], m("gloss", (0.16, 0.17, 0.22))).turn("z", 90).move(0.75, y2 + 0.18, z - 2.75))
        for x, y, dz, c in ((1.72, e1 + 0.18, z - 1.2, M.LED_BLUE), (-1.72, e1 + 0.18, z + 1.0, M.LED_GREEN), (-1.22, vtx_y + 0.22, back - 0.25, M.LED_RED)):
            self.put("glow", cube(0.2, 0.16, 0.3, m("glow", c, glow=True)).move(x + math.copysign(0.05, x), y, dz))
        self.put("glow", box(-0.5, (y1 + deck) / 2, tail, 0.5, (y1 + deck) / 2 + 0.2, tail + 0.06, m("glow", M.LED_RED, glow=True), front=None))

        # The camera between two plates at the front.
        size, cy, cz = camera
        self.put("camera", P.camera(m, size, fine))
        self.pivots["camera"] = (0, cy, cz)
        high = deck - y1 - 0.02
        for s in (-1, 1):
            grey = m("metal", M.GUNMETAL)
            side = plate(cut(high, 2.5 * k, 0.45 * k), -0.1, 0.1, grey) if fine else box(-high / 2, -0.1, -1.25 * k, high / 2, 0.1, 1.25 * k, grey)
            self.put("frame", side.turn("z", 90).move(s * (size / 2 + 0.155), (y1 + deck) / 2, cz + 0.5 * k))
            if fine: self.put("frame", cube(0.08, 0.4, 0.4, m("bolt", M.LIGHT)).move(s * (size / 2 + 0.275), cy, cz))

        # The rear: a printed mount for the antenna, and the XT60 on its two wires.
        tpu = m("printed", M.BLACK)
        self.put("frame", box(-0.8 * k, y1, tail - 0.65, 0.8 * k, deck, tail, tpu, front=None))
        if fine: self.put("frame", aim(cube(0.75, 1.1, 0.75, tpu, bottom=None), (0, deck - 0.11, tail - 0.15), (0, 0.8, 0.6)))
        self.antennas((0, deck + 0.24, tail + 0.1), (0, 0.8, 0.6), tail, reach / 8.5, antenna)
        plug = (-1.0 * k, top + 0.40, plug_z if plug_z is not None else tail - 1.25)
        self.put("frame", P.xt(m, fine=fine).turn("y", 180).move(*plug))
        if fine:
            for dx, c in ((-0.37, M.RED), (0.37, M.BLACK)):
                x = plug[0] + dx
                self.put("frame", P.lead(m, [(x, plug[1], plug[2] - 0.65), (x, plug[1] - 0.16, plug[2] - 1.25), (x, deck - 0.36, plug[2] - 1.45), (x, e0 + 0.2, plug[2] - 2.45)], 0.28, c))

        # The pack on a foam pad, with its straps and leads.
        w, h, l, z = pack
        n, mah = LIPOS[self.frame]
        self.put("frame", box(-w * 0.38, top, z - l * 0.365, w * 0.38, top + 0.10, z + l * 0.365, m("foam", M.DARK), bottom=None))
        self.put("pack", P.lipo(m, self.frame, w, h, l, n, mah, fine).move(0, top + 0.10 + h / 2, z))
        for at, width in straps: self.put("pack", P.strap(m, w / 2 + 0.12, deck - 0.12, top + 0.10 + h + 0.10, at, width, fine=fine))
        end, high = z + l / 2, top + 0.10 + h
        for dx, c in ((-0.37, M.RED), (0.37, M.BLACK)):
            x = plug[0] + dx
            out = plug[2] + 1.9 - end
            path = [(x + 0.4, high - 0.9, end - 0.05), (x + 0.3, high - 0.85, end + 0.41 * out), (x + 0.1, (high + plug[1]) / 2 + 0.24, end + 0.86 * out), (x, plug[1] + 0.04, end + out), (x, plug[1], plug[2] + 0.9)]
            self.put("pack", P.lead(m, path if fine else path[:1] + path[2:3] + path[4:], 0.32, c))
        if fine:
            self.put("pack", P.xt(m, d=1.1).move(plug[0], plug[1], plug[2] + 0.85))
            y = top + 0.1 + h * 0.27
            self.put("pack", bar([(1.0, y, end - 0.05), (1.2, y - 0.1, end + 0.6), (1.2, top + 0.44, end + 1.1)], 0.75, 0.14, m("ribbon"), ends=False),
                     box(0.7, top + 0.20, end + 1.0, 1.7, top + 0.60, end + 1.6, m("plastic", M.WHITE), back=m("plug")))

    def build_5in(self):
        """Freestyle: 2207 motors, 6S 1300."""
        self.stacked(reach=8.5, belly=-1.5, plate_t=0.2, arm_t=0.5, arm_w=1.2, pad=1.45, deck=0.46, half=1.95, nose=-6.4, tail=6.0, posts=((1.45, -4.9), (1.6, -2.1), (1.6, 2.1), (1.45, 4.4)),
                     motor=dict(r=1.36, h=1.70, prop_radius=6.3), camera=(1.85, -0.42, -6.25), pack=(3.7, 3.14, 7.4, -0.55), straps=((-2.15, 1.4),), wires=0.75, ties=(4.4, 6.6), leg_back=2.7,
                     lower=[cut(1.0, 2.0, 0.25, 0, -4.2)], upper=[cut(1.4, 1.0, 0.25, 0, -4.7), cut(1.7, 0.9, 0.25, 0, 3.5)])

    def build_7in(self):
        """Long range: 2807 motors, 6S 3000, a GPS on a post at the back."""
        m, fine = self.m, self.fine
        self.stacked(reach=11.475, belly=-2.02, plate_t=0.25, arm_t=0.6, arm_w=1.5, pad=1.80, deck=0.80, half=2.62, nose=-8.7, tail=8.05, posts=((1.9, -7.0), (2.2, -2.9), (2.2, 2.9), (1.9, 6.1)),
                     motor=dict(r=1.70, h=2.05, prop_radius=8.505, pitch=11.5, chord=1.75, hub=0.68), camera=(1.95, -0.50, -8.85), pack=(5.0, 4.0, 10.6, -2.4), straps=((-4.55, 1.3), (-2.95, 1.3)), wires=0.85, ties=(5.6, 8.0, 10.4),
                     leg_back=3.4, lower=[cut(1.3, 2.6, 0.3, 0, -5.8), cut(1.3, 1.6, 0.3, 0, 4.4)], upper=[cut(1.6, 1.2, 0.3, 0, -7.0), cut(1.4, 1.0, 0.3, 0.9, 6.4)], antenna=1.15, plug_z=5.1)
        # The GPS: a module with its ceramic antenna up, on a printed post beside the plug.
        tpu = m("printed", M.BLACK)
        self.put("frame", box(1.0, 1.05, 5.6, 1.6, 2.6, 6.6, tpu, bottom=None), box(0.2, 2.6, 5.0, 2.4, 2.8, 7.2, tpu))
        self.put("frame", box(0.3, 2.8, 5.1, 2.3, 3.15, 7.1, m("plastic", M.DARK), bottom=None), box(0.55, 3.15, 5.35, 2.05, 3.5, 6.85, m("plastic", M.SAND), bottom=None, top=m("gps")))
        if fine:
            self.put("frame", P.lead(m, [(1.3, 2.7, 5.0), (1.3, 1.9, 4.7), (1.3, 1.1, 4.9)], 0.16, M.GREY))
            # The receiver's antenna: a T on the nose.
            self.put("frame", box(-0.3, 1.05, -8.4, 0.3, 1.45, -7.7, tpu, bottom=None), box(-2.4, 1.18, -8.12, 2.4, 1.30, -8.0, m("rubber", M.BLACK)))
            for s in (-1, 1): self.put("frame", box(s * 1.9 - 0.5, 1.12, -8.18, s * 1.9 + 0.5, 1.36, -7.94, m("plastic", M.shade(self.color, 0.8))))

    def build_10in(self):
        """Heavy lifter: 3115 motors, 6S 6000 under two straps, thick arms with braces."""
        m, fine = self.m, self.fine
        self.stacked(reach=16.15, belly=-2.85, plate_t=0.3, arm_t=0.75, arm_w=2.1, pad=2.25, deck=1.25, half=3.6, nose=-12.6, tail=11.35, posts=((2.6, -10.4), (3.1, -4.2), (3.1, 4.2), (2.6, 8.8)),
                     motor=dict(r=1.95, h=2.85, prop_radius=11.97, pitch=14.0, chord=2.35, hub=0.92), camera=(2.1, -0.75, -13.2), pack=(7.1, 5.7, 15.2, -2.6), straps=((-6.2, 1.9), (-2.6, 1.9)), wires=1.1, ties=(8.0, 11.5, 15.0),
                     leg_back=4.6, lower=[cut(1.8, 4.0, 0.4, 0, -8.6), cut(2.0, 2.6, 0.4, 0, 5.6)], upper=[cut(2.4, 1.8, 0.4, 0, -10.6), cut(2.6, 1.6, 0.4, 0.4, 8.3)], antenna=1.3, plug_z=7.4)
        if fine:
            # Braces from the arms to the body, screwed down at both ends.
            carbon, y = m("carbon", seed=1), -1.8
            for sx, sz in SIGNS:
                self.put("arms", bar([(sx * 3.2, y + 0.17, sz * 9.9), (sx * 9.3, y + 0.17, sz * 9.3)], 1.3, 0.34, carbon), P.bolt(m, sx * 8.9, y + 0.34, sz * 9.3, 0.6), P.bolt(m, sx * 4.2, y + 0.34, sz * 9.8, 0.6))

    # -------------------------------------------------------------- 3": a toothpick, 1404 motors, 4S 650
    def build_3in(self):
        """One thin carbon plate with slim arms, a printed canopy over the camera, the pack on a small deck."""
        m, fine, color = self.m, self.fine, self.color
        reach, ground = 5.525, -REST["3in"]
        y0, y1, deck, top = -0.82, -0.57, 0.28, 0.42
        carbon, edge, tpu = m("carbon"), m("layers"), m("printed", M.shade(color, 0.85))
        self.put("frame", plate(mirrored([(0.7, -4.3), (1.2, -3.6), (1.2, 2.9), (0.7, 3.7)]), y0 - 0.03, y1 + 0.03, carbon, edge, [cut(0.9, 1.2, 0.2, 0, 2.3)] if fine else ()))
        self.put("frame", box(-0.85, -0.97, -2.6, 0.85, y0 - 0.03, 2.6, m("printed", M.BLACK), top=None))
        self.put("frame", plate(cut(2.3, 5.6, 0.5, 0, 0.6), deck, top, m("carbon", seed=2), edge, [cut(1.0, 0.8, 0.2, 0, 2.7)] if fine else ()))
        for sx, sz in SIGNS:
            self.put("arms", P.arm(m, sx, sz, reach, y0, y1, 0.95, 0.92, 0.6, fine))
            self.leg(sx, sz, reach, y0, y1, ground, 0.76, 1.75, k=0.62)
            if fine: self.put("arms", P.motor_wires(m, sx, sz, 1.5, 7.0, y1, 0.42, (3.4,), 0.76, 0.25))
        for x, z in ((0.95, -1.7), (0.95, 2.9)):
            for s in (-1, 1):
                self.put("frame", P.standoff(m, s * x, z, y1 + 0.03, deck, color, 0.16, fine))
                if fine: self.put("frame", P.bolt(m, s * x, top, z, 0.3))
        self.motors(P.Motor(m, y1, 0.90, 0.95, 4.095, color, fine, pitch=7.4, chord=1.0, hub=0.40), reach)
        # One board does it all; the video transmitter behind it.
        self.put("frame", P.circuit(m, -1.05, -0.36, -1.5, 1.05, 1.3, 1))
        if fine:
            self.put("frame", P.circuit(m, -0.8, -0.36, 1.6, 0.8, 3.2, 3), cube(0.9, 0.2, 0.4, m("plastic", M.WHITE), top=None).move(0.3, -0.12, 0.9), cube(0.7, 0.24, 0.7, m("plastic", M.BLACK), bottom=None).move(-0.3, -0.1, -0.5),
                     drum([(0, 0.08, 0.27, m("metal", M.LIGHT)), (0.08, 0.9, 0.29)], m("gloss", (0.16, 0.17, 0.22))).turn("z", 90).move(0.45, 0.02, 1.45))
        for x, y, z, c in ((1.05, -0.17, -0.8, M.LED_BLUE), (-1.05, -0.17, 0.6, M.LED_GREEN), (0.8, -0.17, 2.6, M.LED_RED)):
            self.put("glow", cube(0.14, 0.12, 0.22, m("glow", c, glow=True)).move(x, y, z))
        # The canopy: two cheeks and a roof that slopes down to the lens.
        at = (0, 0.02, -3.85)
        self.put("camera", P.camera(m, 1.35, fine))
        self.pivots["camera"] = at
        for s in (-1, 1):
            # Its outline is given as (height, forward), lying down; then it's stood up on its side.
            cheek = plate([(-0.50, 2.55), (-0.50, 4.55), (0.15, 4.75), (0.95, 3.7), (0.95, 2.55)], -0.09, 0.09, tpu)
            self.put("frame", cheek.map(lambda p: (p[1] + s * 0.80, p[0], -p[2])))
        self.put("frame", box(-0.71, 0.80, -3.72, 0.71, 0.96, -2.55, tpu))
        # The rear: antenna mount and the small plug.
        self.put("frame", box(-0.5, y1, 3.35, 0.5, deck, 3.8, m("printed", M.BLACK), front=None))
        self.antennas((0, 0.35, 3.7), (0, 0.85, 0.53), 3.8, 0.65, 0.72)
        plug = (-0.62, 0.70, 3.0)
        self.put("frame", P.xt(m, 0.95, 0.5, 1.0, fine).turn("y", 180).move(*plug))
        if fine:
            for dx, c in ((-0.22, M.RED), (0.22, M.BLACK)): self.put("frame", P.lead(m, [(plug[0] + dx, 0.70, 2.6), (plug[0] + dx, 0.55, 2.35), (plug[0] + dx, 0.0, 2.25), (plug[0] + dx, -0.2, 1.4)], 0.18, c))
        w, h, l, z = 2.34, 1.98, 4.7, -0.2
        n, mah = LIPOS["3in"]
        self.put("frame", box(-0.85, top, -1.9, 0.85, top + 0.08, 1.9, m("foam", M.DARK), bottom=None))
        self.put("pack", P.lipo(m, "3in", w, h, l, n, mah, fine).move(0, top + 0.08 + h / 2, z), P.strap(m, 1.27, deck - 0.1, 2.56, -0.9, 1.0, fine=fine))
        end = z + l / 2
        for dx, c in ((-0.22, M.RED), (0.22, M.BLACK)):
            x = plug[0] + dx
            path = [(x + 0.25, 1.9, end - 0.05), (x + 0.2, 1.95, end + 0.75), (x + 0.05, 1.45, end + 1.65), (x, 0.75, end + 1.95), (x, 0.70, plug[2] + 0.6)]
            self.put("pack", P.lead(m, path if fine else path[:1] + path[2:3] + path[4:], 0.21, c))
        if fine:
            self.put("pack", P.xt(m, 0.95, 0.5, 0.8).move(plug[0], plug[1], plug[2] + 0.5), bar([(0.6, 1.1, end - 0.05), (0.75, 1.0, end + 0.45), (0.75, 0.75, end + 0.8)], 0.5, 0.1, m("ribbon"), ends=False),
                     box(0.42, 0.52, end + 0.7, 1.08, 0.80, end + 1.1, m("plastic", M.WHITE), back=m("plug")))
