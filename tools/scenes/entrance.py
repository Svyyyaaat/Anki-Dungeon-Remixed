# the place without a hero: the way down into the dungeon, at night. Moonlight falls through a gate behind us, in the shape
# of a card, on the stones where the hero will stand. The game draws somebody's shadow on it, but nobody is there
import kit
import places as Z
import voxels
from places import *
from voxels import Vox

GROUND = 0.05
DOOR, WIDE, HIGH = 5.0, 1.62, 1.75  # how far away the door is, half its width, where its arch starts
# the light on the ground: left, right, nearest, furthest, how far it leans to the side per step away, how long shadows are
CARD = dict(x0=-1.22, x1=1.22, y0=-2.75, y1=3.05, lean=0.10, long=2.7)
MOON = []  # the third light, only the card


def blocks(mb, x0, x1, z1, y, seed, half=lambda z: 0, deep=0.7, top=None, words=()):
    """a wall that looks at us. half(z): half the width of the door at that height. words: left and right end and row of smooth stones"""
    q = RN(seed)
    for row in range(int(z1 / COURSE)):
        z = row * COURSE
        d = half(z + 0.7 * COURSE)
        flat = sorted((l, r) for l, r, k in words if k == row)
        free = []  # from where to where there are normal stones
        for a, b in ((x0, -d), (d, x1)) if d else ((x0, x1),):
            for l, r in flat:
                if a < r and l < b:
                    free.append((a, l))
                    a = r
            free.append((a, b))
        for a, b in free:
            x = a
            while x < b - 0.05:
                w = min(b - x, q.uniform(0.7, 1.2) * (0.6 if x == a and row % 2 else 1))
                w = b - x if b - x - w < 0.3 else w
                if top is None or z + COURSE < top(x + w / 2) + q.uniform(-0.15, 0.15):
                    mb.box(
                        (x + w / 2, y + deep / 2 - q.uniform(0, 0.07), z + COURSE / 2),
                        (w - 0.035, deep, COURSE - 0.035),
                        ("block", "block2")[int(q.random() < 0.45)],
                    )
                x += w
        for l, r in flat:
            mb.box(((l + r) / 2, y + deep / 2, z + COURSE / 2), (r - l - 0.035, deep, COURSE - 0.035), "smooth", whole=False)


def stones():  # the yard: big flat stones, those in the light lie flat
    q, mb, y = RN(31), MB("floor"), -8.0
    while y < DOOR + 0.4:
        l = q.uniform(0.75, 1.05)
        x = -13.5 - q.uniform(0, 0.8)
        while x < 13.5:
            w = q.uniform(0.75, 1.35)
            m = x + w / 2, y + l / 2
            calm = abs(m[0]) < 1.9 and -3.4 < m[1] < 3.8
            if calm or q.random() > 0.07:
                up = 0 if calm else q.uniform(-0.05, 0.05)
                turn = (0, 0, 0) if calm else (q.uniform(-0.02, 0.02), q.uniform(-0.02, 0.02), 0)
                mb.box((*m, GROUND - 0.15 + up), (w - 0.035, l - 0.035, 0.3), "dstone" if calm or q.random() > 0.05 else "block2", turn)
            x += w
        y += l
    mb.build()
    slab("earth", -14, 14, -9, DOOR + 0.5, GROUND - 0.09, "dstone")


def stairs():  # wide and shallow, or nobody could see that they go down
    mb, q = MB("stairs"), RN(32)
    deep, low = 0.95, 0.20
    for i in range(14):
        y, z, x = DOOR + 0.35 + i * deep, GROUND - (i + 1) * low, -WIDE - 0.1
        while x < WIDE + 0.1:
            w = min(q.uniform(0.8, 1.4), WIDE + 0.15 - x)
            mb.box((x + w / 2, y + deep / 2, z - 0.2), (w - 0.03, deep - 0.02, 0.4), ("dstone", "block2")[int(q.random() < 0.3)])
            x += w + 0.001
    for sg in (-1, 1):  # the walls and the ceiling go down with them
        for i in range(12):
            y, z = DOOR + 0.6 + i * 1.1, GROUND - i * 0.232
            for k in range(6):
                mb.box((sg * (WIDE + 0.28), y + 0.55, z - 0.3 + k * 0.48), (0.5 + q.uniform(-0.03, 0.05), 1.06, 0.445), ("block", "block2")[int(q.random() < 0.45)])
    for i in range(14):  # a ledge on both sides, that goes down step by step
        for sg in (-1, 1):
            y, z = DOOR + 0.55 + i * 0.62, GROUND + 0.62 - i * 0.131
            mb.box((sg * (WIDE - 0.16), y + 0.31, z - 0.6), (0.34, 0.60, 1.2), "dstone")
    for i in range(12):
        y, z = DOOR + 0.6 + i * 1.1, GROUND - i * 0.232
        for k in range(9):
            a = math.pi * (k + 0.5) / 9
            mb.box(
                (math.cos(a) * (WIDE + 0.25), y + 0.55, z + HIGH + math.sin(a) * (WIDE + 0.25)),
                (math.pi * WIDE / 9 * 1.12, 1.06, 0.5),
                ("block", "block2")[int(q.random() < 0.5)],
                (0, -(a - math.pi / 2), 0),
            )
    mb.build()
    mb = MB("end")
    mb.box((0, DOOR + 14.5, -2.0), (12, 0.3, 12), "jet")
    mb.build()


def cards():  # somebody lost them on the way down. Their backs, and one with a word on it
    voxels.SC = 1.0
    back = lambda x, y, z: "c8cdd8" if x in (0, 6) or y in (0, 9) else "4c5a82" if (x + y) % 2 else "667399"
    word = lambda x, y, z: "3c4152" if y in (3, 6) and 1 <= x <= (5 if y == 6 else 3) else "d4d8e0"
    for n, (x, y, z, turn, c) in enumerate(
        (
            (1.72, 1.15, GROUND + 0.02, 28, back),
            (0.62, DOOR + 0.80, GROUND - 0.20, -20, word),
            (-0.95, DOOR + 1.75, GROUND - 0.40, 52, back),
            (-2.05, 3.3, GROUND + 0.02, -38, word),
        )
    ):
        t = Vox("card%d" % n, rough=0.9, spec=0.05)
        t.box(0, 6, 0, 9, 0, 0, c)
        t.place((x, y, z), turn)


# ---- what others scratched into the walls. Only for those who look closely
LETTERS = dict(
    A=".#.|#.#|###|#.#|#.#", B="##.|#.#|##.|#.#|##.", C=".##|#..|#..|#..|.##", D="##.|#.#|#.#|#.#|##.", E="###|#..|##.|#..|###",
    F="###|#..|##.|#..|#..", G=".##|#..|#.#|#.#|.##", H="#.#|#.#|###|#.#|#.#", I="#|#|#|#|#", M="#...#|##.##|#.#.#|#...#|#...#",
    N="#..#|##.#|#.##|#..#|#..#", O=".#.|#.#|#.#|#.#|.#.", R="##.|#.#|##.|#.#|#.#", S=".##|#..|.#.|..#|##.", T="###|.#.|.#.|.#.|.#.",
    V="#.#|#.#|#.#|#.#|.#.", Y="#.#|#.#|.#.|.#.|.#.",
)
mat("star", tint=(0.62, 0.74, 1.0), emit=1.0)
EA["star"] = 0.5
mat("smooth", "e_smooth", rough=0.85, spec=0.1)
for n, k in (("scratch0", 0.40), ("scratch1", 0.52), ("scratch2", 0.66)):  # deep, worn, nearly gone
    mat(n, "e_smooth", rough=0.95, spec=0.0, tint=(k, k, k))
COURSE = 0.5  # all stones are this high, so 5 squares of a letter fit on one of them
# the wall: word, left end of its stone, which row, how deep
WALL = (
    ("DIVINITY", -1.70, 9, 1),
    ("HORROR", 0.62, 10, 1),
    ("DOOM", 0.78, 8, 1),
    ("AGAIN", -1.95, 8, 2),
    ("ABYSS", -1.15, 11, 2),
    ("FORGET", -5.7, 5, 1),
    ("MERCY", 4.4, 7, 2),
    ("AGAIN", 5.2, 4, 1),
    ("AGAIN", 5.9, 3, 2),
    ("DOOM", -8.6, 7, 1),
    ("GOD", 8.4, 6, 1),
    ("HOLLOW", -7.6, 4, 2),
)
PILLARS = {-1: (("SIN", 6, 1),), 1: (("GOD", 7, 0),)}
wide = lambda word: sum(len(LETTERS[c].split("|")[0]) + 1 for c in word) - 1


def scratch(word, x, y, z, deep, seed):  # x, z: its lower left corner
    q, mb, i0, e = RN(seed), MB("word_%s%d" % (word.lower(), seed)), 0, 1 / kit.TPU
    for c in word:
        rows, low = LETTERS[c].split("|"), int(q.random() < 0.2)
        for j, r in enumerate(rows):
            for i, k in enumerate(r):
                if k == "#" and q.random() > 0.02:
                    a, b = x + (i0 + i) * e, z + (4 - j - low) * e
                    t = ((i0 + i) * 5 % 64 + 0.5) / 64, (j * 7 % 64 + 0.5) / 64
                    p = [(a, y, b), (a + e, y, b), (a + e, y, b + e), (a, y, b + e)]
                    mb.face(p, [t] * 4, "scratch%d" % deep, [(0.5, 0.5)] * 4)
        i0 += len(rows[0]) + 1
    mb.build().visible_shadow = False


def writings():
    e = 1 / kit.TPU
    for n, (word, x, row, deep) in enumerate(WALL):
        scratch(word, x + 2.5 * e, DOOR + 0.1 - 0.004, row * COURSE + 1.7 * e, deep, 50 + n)
    for sg, words in PILLARS.items():
        for word, row, deep in words:
            scratch(word, sg * 2.75 - wide(word) * e / 2, DOOR - 0.35 - 0.004, row * COURSE + 1.7 * e, deep, 70 + row + sg)


def entrance():
    stones()
    out = WIDE + 0.40
    door = lambda z: out if z < HIGH else math.sqrt(max(0, out**2 - (z - HIGH) ** 2))
    ruin = lambda x: 6.55 + 0.30 * math.sin(x * 0.9 + 0.7) + 0.32 * math.sin(x * 2.3) - 0.0085 * x * x
    mb = MB("front")
    signs = [(x, x + (wide(w) + 5) / kit.TPU, row) for w, x, row, _ in WALL]
    blocks(mb, -13.5, 13.5, 8, DOOR + 0.1, 33, door, top=ruin, words=signs)
    [mb.box((sg * (out + 6.0), DOOR + 0.62, 2.6), (12, 0.3, 5.2), "jet") for sg in (-1, 1)]  # nothing shines through the joints
    mb.box((0, DOOR + 0.62, HIGH + out + 0.98), (2 * out + 0.4, 0.3, 1.9), "jet")
    for sg in (-1, 1):  # two pillars
        blocks(mb, sg * 2.75 - 0.6, sg * 2.75 + 0.6, 4.5, DOOR - 0.35, 35 + sg, deep=0.6, words=[(sg * 2.75 - 0.6, sg * 2.75 + 0.6, row) for _, row, _ in PILLARS[sg]])
        mb.box((sg * 2.75, DOOR - 0.1, 4.62), (1.5, 0.9, 0.24), "block")
        mb.box((sg * 2.75, DOOR - 0.15, 0.16), (1.55, 0.95, 0.32), "block")
    arch(mb, DOOR, WIDE, HIGH, 0.95, 13, "block", 0.55, 36)
    mb.box((0, DOOR - 0.12, HIGH + WIDE + 0.32), (0.52, 1.0, 0.82), "block")  # the keystone
    q = RN(37)
    for x, y, s in ((-2.5, 2.9, 0.55), (-3.1, 2.2, 0.8), (3.2, 1.9, 0.7), (2.6, 3.7, 0.45), (3.9, 3.0, 0.9), (-4.6, 0.6, 0.6), (-7.2, 3.6, 0.9), (-7.9, 2.9, 0.6), (7.4, 3.3, 1.0), (8.6, 3.9, 0.7), (9.4, 1.2, 0.5)):
        mb.box((x, y, GROUND + s * 0.24), (s, s * 0.8, s * 0.6), ("block", "block2")[int(q.random() < 0.5)], (q.uniform(-0.2, 0.2), q.uniform(-0.2, 0.2), q.uniform(-0.6, 0.6)))
    mb.box((2.02, DOOR - 0.42, 1.72), (0.16, 0.10, 0.62), "char")  # the torch
    mb.beam((2.02, DOOR - 0.45, 1.62), (2.02, DOOR - 0.66, 1.95), 0.08, 0.08, "char")
    mb.beam((2.02, DOOR - 0.66, 1.68), (2.02, DOOR - 0.74, 2.24), 0.13, 0.13, "beam")
    mb.build()
    ribbon("flame", lambda t: np.array([TORCH[0] - 0.05 * math.sin(t * 4), TORCH[1], TORCH[2] + 0.62 * t]), 0.36, 0.66, 7, 0.9, 1.25)
    stairs()
    cards()
    writings()
    q = RN(38)
    for i in range(40):  # a few weeds along the wall
        x = q.uniform(-12, 12)
        if abs(x) > 2.0:
            spr("e_gr%d" % int(q.integers(3)), x, DOOR - q.uniform(0.5, 1.5), GROUND - 0.03, flip=q.random() < 0.5, scale=q.uniform(0.6, 0.95))
    for x, z, n in ((-2.02, 3.9, 0), (3.35, 4.6, 1), (-3.9, 4.6, 2)):
        spr("h_vine%d" % n, x, DOOR - 0.45, z - 1.6, scale=0.9)
    backdrop("e_sky", e=1.0)
    stars, q = MB("stars"), RN(39)
    for i in range(34):
        x, z, s = q.uniform(-17, 17), q.uniform(9, 19), 0.085 * q.choice([1, 1, 1.5])
        stars.face([(x, 40, z), (x + s, 40, z), (x + s, 40, z + s), (x, 40, z + s)], [(0.5, 0.5)] * 4, "star")
    stars.build()
    PTS["torch"] = (TORCH[0], TORCH[1], TORCH[2] + 0.25)
    PTS["down"] = (0, DOOR + 6.0, 0.2)
    AMB.update(col=(0.22, 0.30, 0.62), a=0.16, b=0.0)
    EA["sky2"] = 0.30
    LA.append(lambda: aim("AREA", (-6.0, -2.0, 9.5), (0.5, DOOR, 1.5), 420.0, (0.50, 0.62, 1.0), size=3.0))
    # a little of the night gets in, less the further it goes down
    LA.append(lambda: aim("AREA", (0, DOOR - 0.6, 2.9), (0, DOOR + 5, 0.4), 70.0, (0.42, 0.60, 1.0), size=1.2))
    LA.append(lambda: aim("AREA", (3.0, 12.0, 10.0), (0, DOOR, 4.6), 240.0, (0.50, 0.66, 1.0), size=1.5))
    LB.append(lambda: point((TORCH[0], TORCH[1] - 0.12, TORCH[2] + 0.2), 170.0, (1.0, 0.48, 0.15), 0.10))
    EB["fire"] = 4.0
    EA["fire"] = 0.8
    MOON.append(moon)


TORCH = 2.02, DOOR - 0.74, 2.22


def moon():
    """Straight light, as long as a shadow is, that only reaches the card. The gate is behind the camera, so nobody can see it"""
    c = CARD
    rise, back = 1 / c["long"], 14.0
    d = Vector((c["lean"], 1, -rise))
    l = bpy.data.lights.new("moon", "SUN")
    l.energy, l.color, l.angle = 4.0, (0.62, 0.79, 1.0), math.radians(0.35)
    o = bpy.data.objects.new("moon", l)
    o.rotation_euler = d.to_track_quat("-Z", "Y").to_euler()
    COL.objects.link(o)
    # the wall with the hole, just behind the camera: where the light to each corner of the card goes through it
    y = -10.6
    at = lambda x, y_: (x - c["lean"] * (y_ - y), GROUND + rise * (y_ - y))
    (l0, z0), (r0, _) = at(c["x0"], c["y0"]), at(c["x1"], c["y0"])
    (l1, z1), (r1, _) = at(c["x0"], c["y1"]), at(c["x1"], c["y1"])
    n, far = 0.28, 60.0  # its corners are round, like a card's
    t = lambda k, a, b: a + (b - a) * k
    s = n / (c["y1"] - c["y0"]) * 2.0
    hole = [
        (t(s, l0, l1), t(s, z0, z1)), (l0 + n, z0), (r0 - n, z0), (t(s, r0, r1), t(s, z0, z1)),
        (t(1 - s, r0, r1), t(1 - s, z0, z1)), (r1 - n, z1), (l1 + n, z1), (t(1 - s, l0, l1), t(1 - s, z0, z1)),
    ]
    rim = [(-far, z0 - far), (l0, -far), (r0, -far), (far, z0 - far), (far, z1 + far), (r1, far), (l1, far), (-far, z1 + far)]
    me = bpy.data.meshes.new("gate")
    v = [(x, y, z) for x, z in hole + rim]
    me.from_pydata(v, [], [(i, (i + 1) % 8, 8 + (i + 1) % 8, 8 + i) for i in range(8)])
    o = bpy.data.objects.new("gate", me)
    COL.objects.link(o)
    o.visible_camera = False
