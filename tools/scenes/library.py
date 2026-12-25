# the Mage's library, made of pixels halfway between the size of the place's own pixels and of the hero's
import os
import kit, job, places as Z, math, numpy as np
from PIL import Image
from places import *
from paths import TEX
from tex_plants import tn

PITCH, CAMERA = math.radians(7.71), (-10.15, 3.30)
SQUARE = 2 * math.tan(math.radians(49.04) / 2) / 93.46  # one pixel of the hero, per unit of distance
sq = lambda y, z=0.0: ((y - CAMERA[0]) * math.cos(PITCH) - (z - CAMERA[1]) * math.sin(PITCH)) * SQUARE
LARGEST = 0.5 / 16 + 0.5 * sq(-1.5, 0.4)  # as big as around the hero, so that things further away still look smaller


def px(y, z=1.5):  # size of a pixel at this place; everything built after this uses it
    p = min(max(1 / 16.0, 0.5 / 16 + 0.5 * sq(y, z)), LARGEST)
    kit.TPU = Z.TPU = 1 / p
    return p


def flame():  # flames of candles are always two squares, one above the other
    kit.TPU = Z.TPU = 10.0


hc = lambda c: np.array([int(c[i : i + 2], 16) for i in (1, 3, 5)], np.float32)


def pic(n, a):
    f = TEX + "%s_%d.png" % (n, os.getpid())
    Image.fromarray(np.clip(a + 0.5, 0, 255).astype(np.uint8)).save(f)
    os.replace(f, TEX + n + ".png")  # two renders at once never see half a file


def flat3(name, x0, x1, y0, y1, z, m, cx, cy):  # flat thing on the floor, one cell cx wide and cy deep
    t = [n for n in MAT[m].node_tree.nodes if n.type == "TEX_IMAGE"][0].image.size
    mb = MB(name)
    u = lambda x, y: ((x - x0) / cx / t[0], (y - y0) / cy / t[1])
    mb.face([(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)], [u(x0, y0), u(x1, y0), u(x1, y1), u(x0, y1)], m)
    return mb.build()


def art():
    r = np.random.default_rng(3)
    W, H = 47, int(round(4 / 0.112))
    CX, CY = 3.5 / W, 4.0 / H
    a = np.zeros((H, W, 3), np.float32)
    a[:] = hc("#7a1f22")
    a *= (0.80 + 0.40 * tn(r, W, H, 10, 8, 2))[..., None]
    X, Y = np.meshgrid(np.arange(W), np.arange(H))
    e = np.minimum(np.minimum(X, W - 1 - X), np.minimum(Y, H - 1 - Y))
    G = hc("#d49a3a")
    a[(X * 3 + Y * 5) % 17 == 0] = hc("#9a4232")
    a[e == 0] = hc("#5e1619")
    a[(e == 1) | (e == 5)] = G
    a[(e > 1) & (e < 5)] = hc("#3a2350")
    a[(e == 3) & (np.where((Y < 5) | (Y > H - 6), X, Y) % 4 < 2)] = G
    q = np.abs(X - (W - 1) / 2) * CX * 16 + np.abs(Y - (H - 1) / 2) * CY * 16 * 0.85
    a[(np.abs(q - 15.2) < 1.15) | (np.abs(q - 9) < 1.0)] = G
    a[q < 3.6] = hc("#e8b85a")
    a[e == 0] = hc("#5e1619")
    pic("m_rug", a)
    W, H = 18, 46
    r = np.random.default_rng(8)
    y = np.arange(H)[:, None] / H
    v = np.clip(y * 0.9 + 0.12 * (tn(r, W, H, 5, 8, 3) - 0.5) * 2, 0, 0.999)
    B = [hc(c) for c in ("#101a44", "#18285e", "#223a7c", "#31549c", "#4a78bc")]
    a = np.array(B)[(np.broadcast_to(v, (H, W)) * 5).astype(int)]
    a = a.astype(np.float32)
    X, Y = np.meshgrid(np.arange(W), np.arange(H))
    for x, y_ in (
        (2, 4),
        (6, 9),
        (15, 3),
        (4, 15),
        (8, 18),
        (13, 19),
        (3, 24),
        (10, 25),
        (15, 27),
        (6, 29),
        (12, 33),
        (1, 12),
    ):
        a[y_, x] = hc("#dcecff")
    d = np.hypot(X - 11, Y - 10)
    a[d < 4.6] = hc("#5b86c8")
    a[d < 3.7] = hc("#f2f6ff")
    a[(d < 3.7) & (np.hypot(X - 12.4, Y - 9) < 3.2)] = hc("#c4d8f6")
    pic("m_night", a)


DECK = [0, 1, 2, 4, 6, 7, 9, 3, 1, 2, 8, 4, 9, 5, 0, 7]


def shelfm(mb, o, ax, L, z0, rows, q, h=1.02, dep=0.42, gap=0.05):
    ax = Vector(ax).normalized()
    nn = Vector((ax.y, -ax.x, 0))
    M = Matrix((ax, -nn, Vector((0, 0, 1)))).transposed()
    at = lambda u, v, z: Vector(o) + ax * u + nn * v + Vector((0, 0, z))
    P = lambda u: px((Vector(o) + ax * u).y, 3.0)
    P(L / 2)
    mb.box(at(L / 2, -dep, z0 + rows * h / 2), (L, 0.06, rows * h), "jet", M, 0)
    n = max(1, int(round(L / 1.0)))
    for i in range(n):
        p = P(L * (i + 0.5) / n)
        for k in range(rows + 1):
            mb.box(at(L * (i + 0.5) / n, -dep / 2 + 0.03, z0 + k * h), (L / n + 0.02, dep + 0.10, p), "hfloor", M, 0)
    for u in np.arange(0, L + 0.1, L / max(1, round(L / 1.9))):
        p = P(u)
        mb.box(at(u, -dep / 2 + 0.06, z0 + rows * h / 2), (max(p, 0.14), dep + 0.16, rows * h + 0.1), "hfloor", M, 2)
    for k in range(rows):
        u = 0.12
        last = -1
        while u < L - 0.2:
            p = P(u)
            b0 = z0 + k * h + p / 2
            if q.random() < gap:
                u += q.uniform(0.2, 0.4)
                continue
            if q.random() < 0.10 and u < L - 0.75:  # a few lying on their side
                zz = b0
                for _ in range(int(q.integers(1, 4))):
                    c = int(q.integers(len(BK)))
                    mb.box(at(u + 0.32, -0.2, zz + p / 2), (5 * p, 0.34, p), "bk%d" % c, M)
                    zz += p * 1.02
                u += 5 * p + 0.06
                continue
            c = DECK[0]
            DECK.append(DECK.pop(0)) if q.random() < 0.75 else q.shuffle(DECK)
            c = DECK[1] if c == last else c
            last = c
            n = (1, 2, 2, 2, 3)[int(q.integers(5))]
            hb = int(round(q.uniform(0.56, 0.88) / p)) * p
            for _ in range(2 if q.random() < 0.35 else 1):
                w = n * p
                if u + w > L - 0.08:
                    break
                o_ = q.uniform(-0.05, 0.03)
                R_ = M @ Euler((0, q.uniform(0.10, 0.2), 0)).to_matrix() if q.random() < 0.06 else M
                mb.box(
                    at(u + w / 2, -0.17 + o_, b0 + hb / 2),
                    (w, 0.32, hb),
                    ("bk%d" if q.random() < 0.65 else "bkd%d") % c,
                    R_,
                    2,
                )
                if q.random() < (0.62 if n > 1 else 0.3):
                    mb.box(at(u + w / 2, -0.155 + o_, b0 + hb - 1.5 * p), (w, 0.32, p), "bgold", R_, 0)
                    n > 1 and hb > 5.5 * p and q.random() < 0.35 and mb.box(
                        at(u + w / 2, -0.155 + o_, b0 + 1.5 * p), (w, 0.32, p), "bgold", R_, 0
                    )
                u += w * 1.02


def pilem(mb, x, y, z, n, q, s=1.0):
    p = px(y, z + 0.5)
    n = max(1, int(round(n * 0.72)))
    last = -1
    for k in range(n):
        t = (2, 2, 3)[int(q.integers(3))] * p
        c = int(q.integers(len(BK)))
        c = (c + 1) % len(BK) if c == last else c
        last = c
        r = (0, 0, q.uniform(-0.45, 0.45))
        w, d = q.uniform(0.48, 0.66) * s, q.uniform(0.36, 0.44) * s
        a = (x + q.uniform(-0.05, 0.05), y + q.uniform(-0.04, 0.04))
        mb.box((*a, z + t / 2), (w, d, t), "bk%d" % c, r)
        mb.box((a[0], a[1] - 0.014, z + t / 2), (w * 0.90, d, p), "bpage", r)
        z += t
    return z


def sprm(png, x, y, z, **k):
    px(y, z)
    return spr(png, x, y, z, **k)


STREAMS = []
_ribbon = Z.ribbon


def ribbon(name, C, w, L, seed, tail=0.35, heat=1.0):  # the same fire, and its squares written down for the game
    o = _ribbon(name, C, w, L, seed, tail, heat)
    T_ = Z.TPU
    nl = int(L * T_)
    nw = int(w * T_)
    ts = np.linspace(0, 1, nl + 1)
    P = np.array([C(t) for t in ts])
    T = np.gradient(P, axis=0)
    T /= np.linalg.norm(T, axis=1, keepdims=True) + 1e-9
    B = np.cross(T, np.array([0, -1, 0.25]))
    B /= np.linalg.norm(B, axis=1, keepdims=True) + 1e-9
    off = (np.arange(nw + 1) - nw / 2) / T_
    STREAMS.append(
        dict(name=name, nl=nl, nw=nw, L=L, tail=tail, heat=heat, p=(P[None] + B[None] * off[:, None, None]).tolist())
    )
    return o


class Near(MB):  # boxes that ask for the pixel size where they stand
    def box(s, c, size, m, rot=(0, 0, 0), grain=None, skip=()):
        px(c[1], c[2])
        return MB.box(s, c, size, m, rot, grain, skip)


# how far the random numbers were at these points when the library was first built, so that everything stays where it is
STATE = {
    "desk": {
        "bit_generator": "PCG64",
        "state": {"state": 10735141520600524888638181865342501446, "inc": 222003063171874261427395693950637096479},
        "has_uint32": 0,
        "uinteger": 3264418653,
    },
    "air": {
        "bit_generator": "PCG64",
        "state": {"state": 80114589558735874082464757531437683824, "inc": 222003063171874261427395693950637096479},
        "has_uint32": 0,
        "uinteger": 2122705980,
    },
    "pages": {
        "bit_generator": "PCG64",
        "state": {"state": 311471723210670052616698370229261934736, "inc": 222003063171874261427395693950637096479},
        "has_uint32": 1,
        "uinteger": 2338280717,
    },
}


def mage():
    flat3("floor", -16, 16, -9, 9, 0.0, "hfloor", 0.078, 0.092)
    q = RN(3)
    flat3("rug", -1.75, 1.75, -3.55, 0.45, 0.02, "rugm", 0.07446808510638298, 0.1111111111111111)
    mb = MB("lib")
    px(7.6)
    for sg in (-1, 1):
        if sg < 0:
            shelfm(mb, (-2.62, 1.2, 0), (0, 1, 0), 6.2, 0.15, 9, q)
        else:
            shelfm(mb, (2.62, 7.4, 0), (0, -1, 0), 6.2, 0.15, 9, q)
    shelfm(mb, (-2.75, 7.6, 0), (1, 0, 0), 1.75, 0.15, 9, q)
    shelfm(mb, (1.0, 7.6, 0), (1, 0, 0), 1.75, 0.15, 9, q)
    shelfm(mb, (-1.0, 7.6, 0), (1, 0, 0), 2.0, 6.35, 4, q)
    shelfm(mb, (-1.0, 7.6, 0), (1, 0, 0), 2.0, 0.15, 1, q)
    px(7.6, 3.0)
    for sg in (-1, 1):
        z = 1.2
        while z < 4.6:
            mb.box((sg * 0.93, 7.62, z + 0.24), (0.2, 0.4, 0.46), "dstone")
            z += 0.48
    for k in range(9):
        a = math.pi * (k + 0.5) / 9
        mb.box(
            (0.93 * math.cos(a), 7.62, 4.75 + 0.93 * math.sin(a) * 1.25),
            (0.40, 0.4, 0.24),
            "dstone",
            (0, -(a - math.pi / 2), 0),
        )
    mb.box((0, 7.62, 1.16), (2.2, 0.6, 0.16), "dstone")
    mb.box((0, 7.66, 3.4), (0.10, 0.08, 5.0), "jet")
    [mb.box((0, 7.66, zz), (1.7, 0.08, 0.10), "jet") for zz in (2.2, 3.2, 4.2, 5.1)]
    mb.build()
    mat("night", "h_night", emit=1.0, ext="EXTEND")
    mb = MB("nw")
    mb.face(
        [(-1.0, 7.72, 1.1), (1.0, 7.72, 1.1), (1.0, 7.72, 6.2), (-1.0, 7.72, 6.2)],
        [(0, 0), (1, 0), (1, 1), (0, 1)],
        "night",
    )
    mb.build()
    q.bit_generator.state = STATE["desk"]
    mb = Near("st2")  # desk below the window, ladder, piles of books
    mb.box((0.1, 6.5, 1.02), (2.0, 0.85, 0.12), "hfloor")
    [mb.box((x, y, 0.5), (0.14, 0.14, 1.0), "hfloor") for x in (-0.8, 1.0) for y in (6.2, 6.8)]
    pilem(mb, -0.55, 6.45, 1.08, 3, q, 0.8)
    pilem(mb, 0.85, 6.5, 1.08, 5, q, 0.8)
    [mb.beam((2.05, y, 0.0), (2.58, y + 0.15, 6.2), 0.09, 0.09, "beam") for y in (3.2, 3.85)]
    [
        mb.beam(
            (2.05 + 0.53 * t, 3.2 + 0.15 * t, 6.2 * t), (2.05 + 0.53 * t, 3.85 + 0.15 * t, 6.2 * t), 0.07, 0.07, "beam"
        )
        for t in np.arange(0.07, 0.98, 0.085)
    ]
    tops = [
        pilem(mb, x, y, 0, n, q, s)
        for x, y, n, s in (
            (-1.72, -0.75, 7, 1.0),
            (-2.05, 0.3, 10, 1.0),
            (-1.45, 0.75, 4, 1.0),
            (1.95, 0.35, 8, 1.0),
            (1.62, 1.35, 12, 1.0),
            (-1.25, 2.6, 9, 1.0),
            (1.05, 3.2, 5, 1.0),
            (1.72, -2.3, 3, 1.0),
            (-1.62, -3.0, 2, 1.0),
            (-0.7, 4.3, 6, 1.0),
            (2.2, -0.9, 5, 1.0),
            (-1.35, -4.15, 3, 1.0),
            (1.15, -4.3, 2, 1.0),
        )
    ]
    q.bit_generator.state = STATE["air"]
    for b in range(9):  # books in the air, carried by the swirl
        mb.build()
        mb = Near("fly%d" % b)
        a = b * 2.4 + 0.5
        r = 1.35 + 0.10 * (b % 4)
        x, y, z = r * math.sin(a), -0.2 + 0.8 * r * math.cos(a), 1.5 + 0.42 * b
        e = (q.uniform(-0.7, 0.7), q.uniform(-0.7, 0.7), q.uniform(0, 3))
        c = int(q.integers(len(BK)))
        M = Euler(e).to_matrix()
        mb.box((x, y, z), (0.46, 0.34, 0.15), "bk%d" % c, M)
        mb.box(Vector((x, y, z)) + M @ Vector((0.025, -0.02, 0)), (0.44, 0.34, 0.09), "bpage", M)
    mb.build()
    for i, (x, y, z, f) in enumerate(
        ((-1.15, 0.9, 2.55, 0), (1.35, 0.4, 2.1, 1), (0.88, 1.6, 3.52, 0), (-0.75, 1.9, 4.7, 1), (1.6, 2.2, 5.0, 0))[:4]
    ):
        sprm("h_openfly", x, y, z, flip=bool(f), scale=0.86, trans=0.4)
    q.bit_generator.state = STATE["pages"]
    for i in range(18):
        a = i * 1.7
        r = q.uniform(0.9, 2.2)
        sprm(
            ("h_page", "h_page1")[i % 2],
            r * math.sin(a),
            -0.2 + 0.8 * r * math.cos(a),
            q.uniform(0.9, 6.2),
            flip=q.random() < 0.5,
            scale=0.9,
            trans=0.5,
        )
    sprm("h_open", -1.72, -0.80, tops[0] + 0.0, trans=0.3)
    mb = Near("wx")
    [
        mb.box((x, y, z + 0.12), (0.11, 0.11, 0.24), "bpage")
        for x, y, z in ((1.95, 0.33, tops[3]), (-1.25, 2.58, tops[5]), (0.25, 6.4, 1.08), (-2.02, 0.28, tops[1]))
    ]
    mb.build()
    PTS["can"] = [
        (x, y - 0.05, z + 0.38)
        for x, y, z in ((1.95, 0.33, tops[3]), (-1.25, 2.58, tops[5]), (0.25, 6.4, 1.08), (-2.02, 0.28, tops[1]))
    ]
    for i, (x, y, z) in enumerate(PTS["can"]):
        flame()
        ribbon(
            "wf%d" % i,
            (lambda x, y, z: lambda t: np.array([x, y, z - 0.12 + 0.24 * t]))(x, y, z),
            0.15,
            0.24,
            i,
            0.95,
            0.9,
        )

    def coil(a0, turns, r0, r1, z0, z1, cy=-0.4):
        return lambda t: np.array(
            [
                math.sin(a0 + turns * 2 * math.pi * t) * (r0 + (r1 - r0) * t),
                cy + 0.75 * math.cos(a0 + turns * 2 * math.pi * t) * (r0 + (r1 - r0) * t),
                z0 + (z1 - z0) * t**1.15,
            ]
        )

    R_ = [
        (coil(2.4, 1.15, 1.35, 1.75, 0.12, 3.4), 0.42, 11.0, 0.30),
        (coil(5.2, 1.05, 1.65, 1.95, 0.10, 5.4), 0.42, 12.0, 0.35),
    ]
    for i, (C, w, L, t) in enumerate(R_):
        px(-0.6, 2.0)
        ribbon("rib%d" % i, C, w, L, 80 + i, t, 0.80)
    for f in (0.12, 0.3, 0.5, 0.7, 0.88):
        for C, *_ in R_[:2]:
            PTS.setdefault("fl", []).append(tuple(C(f)))
    AMB.update(col=(0.24, 0.20, 0.46), a=0.10, b=0.0)
    LA.append(lambda: aim("AREA", (-3, -7, 6), (0, 0, 1), 60.0, (0.42, 0.38, 0.9), size=3.0))
    LB.append(lambda: aim("AREA", (0, -0.6, 2.2), (0, 7, 4.0), 420.0, (1.0, 0.62, 0.34), size=1.5))
    LB.append(lambda: [point((sg * 1.0, 4.6, z), 64.0, (1.0, 0.62, 0.34), 0.4) for sg in (-1, 1) for z in (2.2, 6.0)])
    LB.append(lambda: [point(p, 3.5, (1.0, 0.6, 0.25), 0.05) for p in PTS["can"]])
    LA.append(lambda: aim("AREA", (0, 7.2, 4.6), (0, -1.5, 0.4), 260.0, (0.42, 0.60, 1.0), size=1.6))
    EA["night"] = 0.62
    EB["night"] = 0.0
    LB.append(lambda: [point(p, 20.0, (1.0, 0.44, 0.15), 0.15) for p in PTS["fl"]])
    LB.append(
        lambda: aim(
            "SPOT",
            (-1.7, 0.8, 2.4),
            (0, -1.6, 0.4),
            260.0,
            (1.0, 0.55, 0.2),
            spot_size=1.0,
            spot_blend=0.6,
            shadow_soft_size=0.05,
        )
    )
    EB["fire"] = 1.15
    EA["fire"] = 0.35


def wide():
    q = RN(103)
    mb = MB("lib2")
    for sg in (-1, 1):
        a = (3.08, 6.1) if sg > 0 else (-6.1, -3.08)
        b = (8.4, 14.6) if sg > 0 else (-14.6, -8.4)
        shelfm(mb, (a[0], 1.25, 0), (1, 0, 0), a[1] - a[0], 0.15, 8, q)
        shelfm(mb, (b[0], 1.25, 0), (1, 0, 0), b[1] - b[0], 0.15, 8, q)
        if sg > 0:
            shelfm(mb, (8.4, 7.4, 0), (0, -1, 0), 6.1, 0.15, 8, q)
            shelfm(mb, (6.0, 7.6, 0), (1, 0, 0), 2.6, 0.15, 8, q)
        else:
            shelfm(mb, (-8.4, 1.3, 0), (0, 1, 0), 6.1, 0.15, 8, q)
            shelfm(mb, (-8.6, 7.6, 0), (1, 0, 0), 2.6, 0.15, 8, q)
    mb.build()
    mb = Near("st3")
    W_ = []
    # reading table with books on the left, ladder and piles on the right
    mb.box((-5.6, -1.2, 1.02), (2.6, 1.2, 0.12), "hfloor")
    [mb.box((x, y, 0.5), (0.16, 0.16, 1.0), "hfloor") for x in (-6.75, -4.45) for y in (-1.65, -0.75)]
    for x, y, n in ((-6.3, -1.0, 6), (-5.0, -1.35, 3), (-4.7, -0.95, 5)):
        W_.append((x, y, pilem(mb, x, y, 1.08, n, q, 0.9)))
    spots = (
        (3.7, -0.6, 6),
        (4.5, 0.2, 11),
        (5.6, -0.4, 4),
        (-3.6, 0.35, 9),
        (6.9, -1.6, 5),
        (5.2, -2.4, 3),
        (8.6, 0.2, 12),
        (9.6, -0.5, 6),
        (-8.2, 0.1, 10),
        (-9.3, -0.6, 5),
        (-7.9, -2.4, 3),
        (-3.7, -2.6, 3),
        (3.8, -3.1, 2),
        (11.0, 0.1, 8),
        (-11.2, 0.0, 9),
        (7.2, 3.8, 8),
        (-7.1, 4.4, 7),
    )
    for x, y, n in spots:
        W_.append((x, y, pilem(mb, x, y, 0, n, q, 1.0)))
    [mb.beam((x, 0.35, 0.0), (x, 1.02, 6.4), 0.09, 0.09, "beam") for x in (4.95, 5.65)]
    [
        mb.beam((4.95, 0.35 + 0.67 * t, 6.4 * t), (5.65, 0.35 + 0.67 * t, 6.4 * t), 0.07, 0.07, "beam")
        for t in np.arange(0.07, 0.98, 0.085)
    ]
    C_ = [W_[i] for i in (0, 4, 6, 9, 11, 13, 18)]
    [mb.box((x, y, z + 0.12), (0.11, 0.11, 0.24), "bpage") for x, y, z in C_]
    mb.build()
    P = [(x, y - 0.05, z + 0.38) for x, y, z in C_]
    for i, (x, y, z) in enumerate(P):
        flame()
        ribbon(
            "wg%d" % i,
            (lambda x, y, z: lambda t: np.array([x, y, z - 0.12 + 0.24 * t]))(x, y, z),
            0.15,
            0.24,
            40 + i,
            0.95,
            0.9,
        )
    sprm("h_open", -5.45, -1.5, 1.10, trans=0.3)
    slab("rug2", -7.6, -3.6, -3.2, 0.4, 0.02, "rug", 1.2)
    slab("rug3", 4.2, 8.2, -2.8, 0.6, 0.02, "rug", 1.2)
    for i, (x, y, z, f) in enumerate(
        ((-4.4, 0.1, 3.2, 0), (4.2, -0.3, 3.6, 1), (-6.6, 0.4, 4.6, 1), (6.6, 0.3, 4.9, 0))
    ):
        sprm("h_openfly", x, y, z, flip=bool(f), trans=0.4)
    for i in range(22):
        x = q.uniform(3.2, 9) * (1 if i % 2 else -1)
        sprm(
            ("h_page", "h_page1")[i % 2],
            x,
            q.uniform(-1.5, 0.8),
            q.uniform(0.9, 6),
            flip=q.random() < 0.5,
            scale=0.9,
            trans=0.5,
        )
    Z.LB.append(lambda: [point(p, 9.0, (1.0, 0.6, 0.25), 0.05) for p in P])
    Z.LB.append(
        lambda: [
            aim("AREA", (sg * 3.4, -4.2, 3.0), (sg * 7.2, 1.2, 3.2), 300.0, (1.0, 0.56, 0.27), size=2.2)
            for sg in (-1, 1)
        ]
    )
    Z.LB.append(lambda: [point((sg * 7.2, 4.6, z), 70.0, (1.0, 0.62, 0.34), 0.4) for sg in (-1, 1) for z in (2.2, 5.4)])
    Z.LA.append(
        lambda: [aim("AREA", (sg * 9, -7, 7), (sg * 8, 1, 2), 130.0, (0.42, 0.38, 0.9), size=4.0) for sg in (-1, 1)]
    )


def build():
    art()
    mat("wax", tint=(0.52, 0.42, 0.28), trans=0.0)
    mat("rugm", "m_rug", rough=0.95, spec=0.0)
    mage()
    if job.WIDE:
        wide()
    else:
        q = RN(103)
        mb = MB("lib2")
        shelfm(mb, (3.08, 1.25, 0), (1, 0, 0), 3.0, 0.15, 8, q)
        shelfm(mb, (-6.1, 1.25, 0), (1, 0, 0), 3.0, 0.15, 8, q)
        mb.build()
    if not job.FIRE:  # still lights the room, but isn't in the picture
        for o in COL.objects:
            if o.name.startswith(("rib", "wf")):
                o.visible_camera = False
    kit.TPU = Z.TPU = 1 / sq(-1.5, 0.4)
