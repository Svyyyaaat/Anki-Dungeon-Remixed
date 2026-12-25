# the thing that lies or stands next to each hero, built of pixel sized blocks
from voxels import *
import voxels
import places as Z
from places import snowcap, PTS, EA, EB, LB

rn = np.random.default_rng
U = 0.0844  # U: one of the hero's pixels in the game, at the place where the hero stands


def scaled(f):  # everything in the hero's pixels
    def g(HX, HY, HZ):
        voxels.SC = U * kit.TPU
        f(HX, HY, HZ)

    return g


def clear(names, x0, x1, y0, y1):  # plants that would stand in front of the thing
    n = 0
    for o in list(COL.objects):
        if o.type == "MESH" and any(k in o.name for k in names) and len(o.data.vertices):
            v = np.empty(3 * len(o.data.vertices), np.float32)
            o.data.vertices.foreach_get("co", v)
            v = v.reshape(-1, 3)
            c = (v.min(0) + v.max(0)) / 2
            if x0 < c[0] < x1 and y0 < c[1] < y1:
                kit.REC[:] = [r for r in kit.REC if r[1] != o]
                bpy.data.objects.remove(o, do_unlink=True)
                n += 1
    print("cleared", n)


def light(c, k):
    return "%02x%02x%02x" % tuple(max(0, min(255, int(int(c[i : i + 2], 16) * k))) for i in (0, 2, 4))


def speck(t, k=0.07, seed=1):  # no two blocks quite the same colour
    r = rn(seed)
    t.b = {q: light(c, 1 + k * int(r.integers(-1, 2))) for q, c in sorted(t.b.items())}


@scaled
def oni(HX, HY, HZ):
    t = Vox("ball", rough=0.7, spec=0.2, emit=0.12)
    C = 3
    for x in range(-3, 4):
        for y in range(-3, 4):
            for z in range(-3, 4):
                if x * x + y * y + z * z <= 11.5:
                    k = z * 0.8 - x * 0.6 - y * 0.25
                    t.b[x, y, z + C] = (
                        "e24450" if k > 3.0 else "c92c3b" if k > -0.9 else "a81e30" if k > -2.6 else "8c1729"
                    )
    speck(t, 0.04)
    for q, c in {
        (-1, 2): "s",
        (-2, 1): "s",
        (-1, 1): "s",
        (0, 1): "s",
        (-1, 0): "s",
        (-2, 2): "h",
        (-3, 1): "h",
        (-2, 0): "h",
    }.items():  # the small star of the item, up on the left
        y_ = min(y for x, y, z in t.b if (x, z) == (q[0], q[1] + C))
        t.b[q[0], y_, q[1] + C] = "fff0d8" if c == "s" else "e85458"
    bpy.context.view_layer.update()
    dg = bpy.context.evaluated_depsgraph_get()

    def top(x, y):
        h = bpy.context.scene.ray_cast(dg, (x, y, HZ + 1.0), (0, 0, -1))
        return h[1].z - HZ if h[0] else -9

    X_, Y_ = HX + 1.05, HY - 0.72
    q = sorted(top(X_ + i * 0.1, Y_ + j * 0.1) for i in (-1, 0, 1) for j in (-2, -1, 0, 1))
    t.place((X_, Y_, HZ + q[-2] - 0.10), 4)


@scaled
def warrior(HX, HY, HZ):
    x, y = HX + 1.12, HY - 0.06
    a = (x, y, HZ - 0.02)
    s = Vox("sword", rough=0.4, spec=0.5, metal=0.1, emit=0.10)
    s.box(-1, 1, 0, 0, -1, 7, lambda x, y, z: ("f6faff", "c3cfdf", "8b9ab4")[x + 1])
    speck(s, 0.04)
    s.place(a, -20)
    g = Vox("hilt", rough=0.5, spec=0.4, metal=0.1)
    g.box(
        -3,
        3,
        -1,
        1,
        8,
        8,
        lambda x, y, z: None if abs(y) == 1 and abs(x) == 3 else "f0cf70" if x < 0 else "d8a83c" if x < 3 else "a87a26",
    )
    g.box(0, 0, 0, 0, 9, 11, lambda x, y, z: "9a663c" if z % 2 else "6b4326")
    g.box(-1, 1, 0, 0, 12, 12, lambda x, y, z: "f0cf70" if x < 1 else "c0912f")
    g.box(0, 0, -1, 1, 12, 12, "d8a83c")
    g.box(0, 0, 0, 0, 13, 13, "f0cf70")
    g.place(a, -20, (s,))
    snowcap("sm0", x - 0.40, x + 0.36, y - 0.28, y + 0.28, HZ - 0.02, 0.09, 71, 0.1)
    snowcap("sm1", x - 0.24, x + 0.22, y - 0.20, y + 0.12, HZ + 0.04, 0.07, 72, 0.1)


@scaled
def mage(HX, HY, HZ):
    import library

    T0 = (kit.TPU, Z.TPU)
    mb = library.Near("ipile")
    q = rn(12)
    x, y = HX + 1.36, HY + 0.42
    library.pilem(mb, x, y, HZ, 6, q, 1.0)
    mb.build()
    kit.TPU, Z.TPU = T0
    a = (HX + 1.06, HY - 0.14, HZ)
    w = Vox("wood", rough=0.8, spec=0.2, emit=0.1)
    w.box(0, 1, 0, 1, 0, 13, lambda x, y, z: "d39c62" if z in (4, 9) else ("a5703f", "7a4c2a")[x])
    speck(w, 0.05)
    EA["i3_wood"] = 0.12
    EB["i3_wood"] = 0.05
    g = Vox("claw", rough=0.5, spec=0.3, emit=0.1)
    EA["i3_claw"] = 0.08
    EB["i3_claw"] = 0.0
    g.box(-1, 2, -1, 2, 14, 14, "c0912f")
    for x_ in (-2, 3):
        for y_ in (-2, 3):
            g.box(x_, x_, y_, y_, 15, 16, lambda x, y, z: "f0cf70" if z == 16 else "a87a26")
    o = Vox("orb", emit=1.0)
    for x_ in range(-2, 4):
        for y_ in range(-2, 4):
            for z_ in range(15, 21):
                d = (x_ - 0.5) ** 2 + (y_ - 0.5) ** 2 + (z_ - 17.5) ** 2
                f = (x_ - 0.2) ** 2 + (z_ - 17.8) ** 2
                if d <= 8.8:
                    o.b[x_, y_, z_] = (
                        "fff6cc" if f < 1.6 else "ffc23c" if f < 3.6 else "f2701c" if f < 6.5 else "c93a12"
                    )
    g.b = {q: c for q, c in g.b.items() if q not in o.b}
    w.place(a, -14)
    g.place(a, -14, (w, o))
    o.place(a, -14)
    EA["i3_orb"] = 0.26
    EB["i3_orb"] = 0.10
    PTS["orb"] = o.where((0.5, 0, 18))
    f = o.where((-0.5, -6.0, 15.0))
    LB.append(lambda: Z.point(f, 4.0, (1.0, 0.50, 0.16), 0.05))


@scaled
def duelist(HX, HY, HZ):
    clear(("h_och", "h_gr", "h_hx"), 0.72, 2.1, -2.5, -0.2)
    x, y = HX + 1.46, HY + 0.40
    Z.boulder("irock", x + 0.06, y + 0.08, 0.46, 0.36, 0.40, 63, "moss", HZ - 0.06)
    Z.boulder("irock2", x - 0.66, y - 0.44, 0.18, 0.14, 0.12, 65, "rock", HZ - 0.05)
    a = (HX + 1.08, HY - 0.14, HZ - 0.02)
    b = Vox("rblade", rough=0.4, spec=0.5, metal=0.1, emit=0.03)
    b.box(0, 0, 0, 0, -1, 8, lambda x, y, z: "f6faff" if z % 4 else "c9d5e8")
    b.place(a, -24)
    g = Vox("rhilt", rough=0.5, spec=0.4, metal=0.1)
    g.box(0, 0, -1, 1, 9, 9, "d8a83c")
    g.box(-2, 2, 0, 0, 9, 9, lambda x, y, z: "f0cf70" if x < 1 else "d8a83c")
    g.box(-3, -3, 0, 0, 8, 8, "f0cf70")
    g.box(3, 3, 0, 0, 8, 8, "c0912f")
    g.box(0, 0, 0, 0, 13, 13, "f0cf70")
    h = Vox("rgrip", rough=0.8, spec=0.2, emit=0.04)
    h.box(0, 0, 0, 0, 10, 12, lambda x, y, z: "9a68b8" if z % 2 else "6a4680")
    g.place(a, -24, (h, b))
    h.place(a, -24)


@scaled
def huntress(HX, HY, HZ):
    clear(("h_sh", "h_frn", "h_fern", "h_bush"), 0.7, 2.4, -3.8, -0.3)
    x, y = HX + 1.44, HY + 0.26
    Z.boulder("irock", x, y, 0.50, 0.38, 0.88, 17, "moss", HZ - 0.08)
    Z.boulder("irock3", x - 0.50, y + 0.24, 0.24, 0.18, 0.34, 18, "moss", HZ - 0.06)
    a = (HX + 1.13, HY - 0.21, HZ + 0.02)  # one tip on the ground, the other against the rock
    P = [
        "..........ii",
        "..........ii",
        ".........s.w",
        "........s..w",
        ".......s..Ww",
        "......s...Ww",
        ".....s...Ww.",
        "....s...gGw.",
        "...s...gGG..",
        "..s..WWgG...",
        "iiwWWww.....",
        "iiwwww......",
    ]
    turn = -34
    b = Vox("bow", rough=0.7, spec=0.2, emit=0.03)
    b.rows(P, -6, 11, 0, 1, {"w": "f0cf9c", "W": "dfb47c"})
    speck(b, 0.04)
    b.rows(P, -6, 11, -1, 1, {"g": "b9824e", "G": "9a673c"})
    c = Vox("ice", rough=0.5, emit=0.12)
    c.rows(P, -6, 11, 0, 1, {"i": "5fd0e8"})
    c.rows(P, -6, 11, 0, 0, {"s": "e6f4f6"})
    EA["i3_ice"] = 0.06
    EB["i3_ice"] = 0.0
    b.step(lambda z: (0, z // 3))
    c.step(lambda z: (0, z // 3))
    b.place(a, turn, (c,))
    c.place(a, turn, (b,))


def cleric(HX, HY, HZ):  # his tome, open, over the altar: brown cover, gold corners, a sun on the left page
    voxels.SC = 1.0
    turn, back, fold = -20, 36, 4
    for r in [r for r in kit.REC if r[0]["name"] == "h_open"]:
        kit.REC.remove(r)
        bpy.data.objects.remove(r[1], do_unlink=True)
    t = Vox("book", rough=0.75, spec=0.2, emit=1.0)
    W, H = 8, 12
    T = (2, 3, 3, 3, 2, 2, 3)
    SUN = ["g.g.g", ".ggg.", "ggggg", ".ggg.", "g.g.g"]
    for sg in (-1, 1):
        for k in range(W):
            x = sg * (k + 1)
            y0 = -(k // fold)
            for z in range(H + 1):
                co = k >= W - 2 and z in (0, 1, H - 1, H) and (k - (W - 2)) + (1 if z in (0, H) else 0) >= 1
                t.b[x, y0, z] = "f0b428" if co else "7a5224" if z % 5 else "6a461e"
                t.b[x, y0 + 1, z] = "f0b428" if co else "5c3c18"
                if k < W - 1 and 1 <= z <= H - 1:
                    for d in range(1, T[k] + 1):
                        t.b[x, y0 - d, z] = "e9dab2" if d % 2 else "cdb984"
                    top = (x, y0 - T[k], z)
                    t.b[top] = "f2e6c4" if k < 5 else "e6d6aa"
                    if sg < 0 and 4 <= z <= 8 and 1 <= k <= 5 and SUN[8 - z][k - 1] == "g":
                        t.b[top] = "e39a1e"
                    if sg > 0 and z in (3, 5, 7, 9) and 1 <= k <= (5 if z != 3 else 3):
                        t.b[top] = "a88a5c"
    for z in range(H + 1):
        t.b[0, 1, z] = "5c3c18"
        t.b[0, 0, z] = "6a461e"
    for z in range(-2, H):
        t.b[0, -1, z] = "a83a34" if z > -2 else "8a2c2a"
    t.place((0, 5.62, 1.98), turn, (), back)
    EA["i3_book"] = 0.05
    EB["i3_book"] = 0.02
    PTS["book"] = (0, 5.6, 2.25)
    LB.append(lambda: Z.point((-0.75, 4.75, 3.25), 3.0, (1.0, 0.82, 0.52), 0.10))


BUILD = dict(cleric=cleric, oni=oni, warrior=warrior, mage=mage, duelist=duelist, huntress=huntress)
