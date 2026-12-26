# the place without a hero: the way down into the dungeon, at night. Moonlight falls through a gate behind us, in the shape
# of a card, on the stones where the hero will stand. The game draws somebody's shadow on it, but nobody is there.
# Everything here is made of boxes that stand straight: no arches, nothing round and nothing that leans
import kit
import places as Z
import voxels
from places import *
from voxels import Vox

GROUND = 0.05
CUBE = 0.5  # all stones are this high, so the 5 squares of a letter fit on one of them
DOOR, WIDE, HIGH = 5.0, 1.75, 3.5  # how far away the door is, half its width, its height
DEEP, LOW = 1.0, 0.25  # a step on the way down: how deep, how much lower than the one before
# the light on the ground: left, right, nearest, furthest, how far it leans to the side per step away, how long shadows are
# It starts where the feet of a shadow are and the shadow lies at an angle, or it looks like somebody who floats. All of its
# sides are between two stones
CARD = dict(x0=-1.125, x1=1.875, y0=-1.5, y1=3.75, lean=0.26, long=3.0)
TORCHES = [(x, DOOR - 0.50, 2.20) for x in (2.06, -2.06)]  # the bottom of their flames. Also in flames.py
MOON = []  # the third light, only the card

mat("smooth", "e_smooth", rough=0.85, spec=0.1)
mat("joint", "e_smooth", rough=1.0, spec=0.0, tint=(0.14, 0.14, 0.16))
mat("star", tint=(0.62, 0.74, 1.0), emit=1.0)
stone = lambda q, much=0.45: ("block", "block2")[int(q.random() < much)]


# ---- what others scratched into the walls, each word on a smooth stone of its own. Only for those who look closely
LETTERS = dict(
    A="###|#.#|###|#.#|#.#", B="##.|#.#|##.|#.#|##.", C="###|#..|#..|#..|###", D="##.|#.#|#.#|#.#|##.", E="###|#..|##.|#..|###", F="###|#..|##.|#..|#..",
    G="###|#..|#.#|#.#|###", H="#.#|#.#|###|#.#|#.#", I="#|#|#|#|#", L="#..|#..|#..|#..|###", M="#####|#.#.#|#.#.#|#...#|#...#",
    N="#..#|##.#|#.##|#..#|#..#", O="###|#.#|#.#|#.#|###", R="###|#.#|##.|#.#|#.#", S="###|#..|###|..#|###",
    T="###|.#.|.#.|.#.|.#.", V="#.#|#.#|#.#|#.#|.#.", W="#...#|#...#|#.#.#|#.#.#|#####", Y="#.#|#.#|###|.#.|.#.",
)  # fmt: skip
for n, k in (("scratch0", 0.52), ("scratch1", 0.60), ("scratch2", 0.71)):  # deep, worn, nearly gone
    mat(n, "e_smooth", rough=0.95, spec=0.0, tint=(k, k, k))
WALL = (  # word, left end of its stone, which row, how deep
    ("DIVINITY", -1.75, 9, 1),
    ("HORROR", 0.50, 10, 1),
    ("ABYSS", -1.25, 11, 2),
    ("FORGET", -5.75, 5, 1),
    ("MERCY", 4.50, 7, 2),
    ("AGAIN", 5.25, 4, 1),
    ("AGAIN", 6.00, 3, 2),
    ("DOOM", -8.75, 7, 1),
    ("GOD", 8.50, 6, 1),
    ("HOLLOW", -7.75, 3, 2),
)
PILLARS = {-1: (("SIN", 5, 1),), 1: (("GOD", 6, 0),)}
LINTEL = (("AGAIN", -1.60, 2), ("DOOM", 0.62, 1))  # on the big stone over the door
wide = lambda word: sum(len(LETTERS[c].split("|")[0]) + 1 for c in word) - 1


def scratch(word, x, y, z, deep, seed):  # x, z: its lower left corner
    q, mb, i0, e = RN(seed), MB("word_%s%d" % (word.lower(), seed)), 0, 1 / kit.TPU
    for c in word:
        rows, low = LETTERS[c].split("|"), int(q.random() < 0.2)
        for j, r in enumerate(rows):
            for i, k in enumerate(r):
                if k == "#":
                    a, b = x + (i0 + i) * e, z + (4 - j - low) * e
                    t = ((i0 + i) * 5 % 64 + 0.5) / 64, (j * 7 % 64 + 0.5) / 64
                    p = [(a, y, b), (a + e, y, b), (a + e, y, b + e), (a, y, b + e)]
                    mb.face(p, [t] * 4, "scratch%d" % deep, [(0.5, 0.5)] * 4)
        i0 += len(rows[0]) + 1
    mb.build().visible_shadow = False


def writings():
    e = 1 / kit.TPU
    for n, (word, x, row, deep) in enumerate(WALL):
        scratch(word, x + 2.5 * e, DOOR + 0.1 - 0.004, row * CUBE + 1.7 * e, deep, 50 + n)
    for sg, words in PILLARS.items():
        for word, row, deep in words:
            scratch(word, sg * 2.75 - wide(word) * e / 2, DOOR - 0.35 - 0.004, row * CUBE + 1.7 * e, deep, 70 + row + sg)
    for word, x, deep in LINTEL:
        scratch(word, x, DOOR - 0.25 - 0.004, HIGH + 0.18, deep, 80 + deep)


# ---- the stones
def blocks(mb, x0, x1, z1, y, seed, hole=(0, 0), deep=0.7, top=None, words=()):
    """a wall that looks at us. hole: half the width and the height of the door. words: left and right end and row of smooth stones"""
    q = RN(seed)
    for row in range(int(z1 / CUBE)):
        z = row * CUBE
        flat = sorted((l, r) for l, r, k in words if k == row)
        busy = sorted([*flat, *([(-hole[0], hole[0])] if z < hole[1] else [])])
        free, a = [], x0  # from where to where there are normal stones
        for l, r in [*busy, (x1, x1)]:
            free.append((a, l))
            a = r
        for a, b in free:
            x = a
            while x < b - 0.05:
                w = min(b - x, float(q.choice([0.5, 0.5, 1.0])))
                w = b - x if b - x - w < 0.2 else w
                if top is None or z + CUBE < top(x + w / 2):
                    out = float(q.choice([0, 0, 0, 0.0625, 0.0625, 0.1875]))  # some stick out
                    mb.box((x + w / 2, y + deep / 2 - out, z + CUBE / 2), (w - 0.035, deep, CUBE - 0.035), stone(q))
                x += w
        for l, r in flat:
            mb.box(((l + r) / 2, y + deep / 2, z + CUBE / 2), (r - l - 0.035, deep, CUBE - 0.035), "smooth", whole=False)


def yard():  # square stones. Those in the light are all at the same height
    q, mb, s = RN(31), MB("floor"), 0.75
    for j in range(18):
        for i in range(-19, 19):
            x, y = i * s, -8.25 + (j + 0.5) * s
            calm = -1.6 < x < 2.3 and -3.4 < y < 5.0
            up = 0 if calm else float(q.choice([0, 0, 0, 0.0625, -0.0625]))
            mb.box((x, y, GROUND - 0.375 + up), (s - 0.035, s - 0.035, s), "dstone")
    mb.build()
    slab("earth", -15, 15, -9, DOOR + 0.5, GROUND - 0.12, "dstone")
    slab("calm", -1.45, 2.2, -3.35, 5.0, GROUND - 0.035, "joint")  # shallow and dark, so the edges don't shine in the light


def way_down():  # the walls and the ceiling go down with every step
    mb, q = MB("down"), RN(32)
    for i in range(14):
        y, z = DOOR + 0.45 + i * DEEP, GROUND - i * LOW
        for x in np.arange(-WIDE, WIDE, 0.5):
            mb.box((x + 0.25, y + DEEP / 2, z - LOW - 0.25), (0.465, DEEP - 0.02, 0.5), "dstone")
            mb.box((x + 0.25, y + DEEP / 2, z + HIGH + 0.25 - LOW), (0.465, DEEP - 0.02, 0.5), stone(q))
        for sg in (-1, 1):
            for k in range(9):
                for d in (0.25, 0.75):
                    out = float(q.choice([0, 0, 0.0625]))
                    mb.box((sg * (WIDE + 0.25 - out), y + d, z - 0.5 + k * CUBE), (0.5, 0.465, 0.465), stone(q))
            mb.box((sg * (WIDE - 0.22), y + DEEP / 2, z - 0.2), (0.44, DEEP - 0.03, 1.0), "dstone")  # a ledge like a big stair
    mb.box((0, DOOR + 14.8, -2.0), (12, 0.3, 12), "jet")
    mb.build()


def cards():  # somebody lost them on the way down. Two backs, and two with a word on them
    voxels.SC = 1.0
    back = lambda x, y, z: "7f879a" if x in (0, 6) or y in (0, 9) else "3a4668" if (x + y) % 2 else "4c587c"
    word = lambda x, y, z: "3c4152" if y in (3, 6) and 1 <= x <= (5 if y == 6 else 3) else "8d93a3"
    for n, (x, y, c) in enumerate(((-1.80, 0.55, back), (2.12, 3.10, word), (-2.30, 2.75, word))):
        t = Vox("card%d" % n, rough=0.9, spec=0.05)
        t.box(0, 6, 0, 9, 0, 0, c)
        t.place((x, y, GROUND + 0.004), 0)


def torch(n, x, y, z):  # its flame and its light
    ribbon("flame%d" % n, lambda t: np.array([x - 0.06 * math.sin(t * 4), y, z + 0.62 * t]), 0.36, 0.66, 7, 0.9, 1.25)
    PTS["torch%d" % n] = (x, y, z + 0.25)
    LB.append(lambda: point((x, y - 0.45, z + 0.25), 110.0, (1.0, 0.48, 0.15), 0.10))


def entrance():
    yard()
    ruin = lambda x: 6.6 + 0.5 * math.sin(x * 0.9 + 0.7) + 0.4 * math.sin(x * 2.3) - 0.0085 * x * x
    signs = [(x, x + math.ceil((wide(w) + 5) / kit.TPU * 4) / 4, row) for w, x, row, _ in WALL]
    mb = MB("front")
    blocks(mb, -13.5, 13.5, 8, DOOR + 0.1, 33, (WIDE, HIGH), top=ruin, words=signs)
    [mb.box((sg * (WIDE + 6.2), DOOR + 0.62, 2.5), (12, 0.3, 5.0), "jet") for sg in (-1, 1)]  # nothing shines through the joints
    mb.box((0, DOOR + 0.62, HIGH + 1.0), (2 * WIDE + 0.6, 0.3, 1.9), "jet")
    for sg in (-1, 1):  # two square pillars with the big stone between them
        words = [(sg * 2.75 - 0.5, sg * 2.75 + 0.5, row) for _, row, _ in PILLARS[sg]]
        blocks(mb, sg * 2.75 - 0.5, sg * 2.75 + 0.5, 4.5, DOOR - 0.35, 35 + sg, deep=0.6, words=words)
        mb.box((sg * 2.75, DOOR - 0.1, 4.75), (1.25, 0.9, 0.5), "block")
        mb.box((sg * 2.75, DOOR - 0.2, 0.25), (1.25, 1.0, 0.5), "block")
        for k in range(7):  # the sides of the door
            mb.box((sg * (WIDE + 0.25), DOOR + 0.1, (k + 0.5) * CUBE), (0.5, 0.6, 0.465), ("block", "block2")[k % 2])
    mb.box((0, DOOR + 0.1, HIGH + 0.25), (2 * WIDE + 1.0 - 0.035, 0.7, 0.5 - 0.035), "smooth", whole=False)
    q = RN(37)
    for x, y, s in ((-2.75, 2.25, 0.5), (-3.5, 2.75, 1.0), (3.5, 2.5, 0.75), (2.75, 3.75, 0.5), (4.5, 3.25, 1.0), (-5.0, 0.75, 0.5),
                    (-7.25, 3.5, 1.0), (-8.25, 3.0, 0.5), (7.5, 3.25, 1.0), (8.5, 3.75, 0.75), (9.5, 1.25, 0.5)):  # fmt: skip
        mb.box((x, y, GROUND + s / 2), (s, s, s), stone(q))
    for x, y, s in ((-3.75, 2.75, 0.5), (4.25, 3.25, 0.5), (-7.0, 3.5, 0.5)):  # one on top of another
        mb.box((x, y, GROUND + 1.0 + s / 2), (s, s, s), stone(q))
    for x, y, z in TORCHES:
        mb.box((x, y + 0.13, z - 0.42), (0.19, 0.25, 0.19), "char")
        mb.box((x, y, z - 0.28), (0.13, 0.13, 0.56), "beam")
        mb.box((x, y, z - 0.03), (0.25, 0.25, 0.13), "char")
    mb.build()
    for n, at in enumerate(TORCHES):
        torch(n, *at)
    way_down()
    cards()
    writings()
    backdrop("e_sky", e=1.0)
    stars, q = MB("stars"), RN(39)
    for i in range(34):
        a, b, s = q.uniform(-17, 17), q.uniform(9, 19), 0.085 * q.choice([1, 1, 1.5])
        stars.face([(a, 40, b), (a + s, 40, b), (a + s, 40, b + s), (a, 40, b + s)], [(0.5, 0.5)] * 4, "star")
    stars.build()
    AMB.update(col=(0.22, 0.30, 0.62), a=0.16, b=0.0)
    EA.update(sky2=0.30, star=0.5, fire=0.8)
    EB["fire"] = 4.0
    LA.append(lambda: aim("AREA", (-6.0, -2.0, 9.5), (0.5, DOOR, 1.5), 420.0, (0.50, 0.62, 1.0), size=3.0))
    LA.append(lambda: aim("AREA", (3.0, 12.0, 10.0), (0, DOOR, 4.6), 240.0, (0.50, 0.66, 1.0), size=1.5))
    # a little of the night gets in, less the further it goes down
    LA.append(lambda: aim("AREA", (0, DOOR - 2.2, 2.0), (0, DOOR + 6, 1.2), 60.0, (0.42, 0.60, 1.0), size=1.6))
    MOON.append(moon)


def moon():
    """Straight light, as low as shadows are long, that only reaches the card. The gate is behind the camera, so nobody can see it"""
    c, y, far = CARD, -10.6, 400.0  # so wide that no light gets around it, not even to the sky
    rise = 1 / c["long"]
    l = bpy.data.lights.new("moon", "SUN")
    l.energy, l.color, l.angle = 4.4, (0.62, 0.79, 1.0), math.radians(0.35)
    o = bpy.data.objects.new("moon", l)
    o.rotation_euler = Vector((c["lean"], 1, -rise)).to_track_quat("-Z", "Y").to_euler()
    COL.objects.link(o)
    # the wall with the hole: where the light to each corner of the card goes through it
    at = lambda x, y_: (x - c["lean"] * (y_ - y), y, GROUND + rise * (y_ - y))
    hole = [at(c["x0"], c["y0"]), at(c["x1"], c["y0"]), at(c["x1"], c["y1"]), at(c["x0"], c["y1"])]
    rim = [(-far, y, -far), (far, y, -far), (far, y, far), (-far, y, far)]
    me = bpy.data.meshes.new("gate")
    me.from_pydata(hole + rim, [], [(i, (i + 1) % 4, 4 + (i + 1) % 4, 4 + i) for i in range(4)])
    o = bpy.data.objects.new("gate", me)
    COL.objects.link(o)
    o.visible_camera = False
