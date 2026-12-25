# pixel art textures, 16 pixels = 1 unit = her width. small palettes, no smoothing anywhere
import numpy as np
from PIL import Image
from paths import TEX

hx = lambda s: np.array([int(s[i : i + 2], 16) for i in (1, 3, 5)], np.float32)


def tn(rng, w, h, cx, cy, o=3):  # noise that repeats at the edges, 0..1
    r = np.zeros((h, w), np.float32)
    t = 0
    for k in range(o):
        nx, ny = min(w, cx * 2**k), min(h, cy * 2**k)
        g = rng.random((ny, nx)).astype(np.float32)
        x = np.arange(w) * nx / w
        y = np.arange(h) * ny / h
        x0 = x.astype(int)
        y0 = y.astype(int)
        fx = x - x0
        fy = y - y0
        fx = fx * fx * (3 - 2 * fx)
        fy = (fy * fy * (3 - 2 * fy))[:, None]
        a = 0.55**k
        q = lambda j, i: g[np.ix_(j % ny, i % nx)]
        r += a * (
            (q(y0, x0) * (1 - fx) + q(y0, x0 + 1) * fx) * (1 - fy)
            + (q(y0 + 1, x0) * (1 - fx) + q(y0 + 1, x0 + 1) * fx) * fy
        )
        t += a
    r /= t
    return (r - r.min()) / (r.max() - r.min() + 1e-9)


def pal(v, cols):  # 0..1 -> one of a few colours
    P = np.stack([hx(c) for c in cols])
    return P[np.clip((v * len(cols)).astype(int), 0, len(cols) - 1)]


def save(n, a, al=None):
    a = np.clip(a, 0, 255).astype(np.uint8)
    if al is not None:
        a = np.dstack([a, (np.clip(al, 0, 1) * 255).astype(np.uint8)])
    Image.fromarray(a).save(TEX + n + ".png")
    return a


def beam(n, cols, seed, char=0.0):
    rng = np.random.default_rng(seed)
    W, H = 128, 64
    v = 0.62 * tn(rng, W, H, 5, 40, 2) + 0.38 * tn(rng, W, H, 9, 9, 2)
    v = (v - 0.5) * 1.25 + 0.5
    a = pal(v, cols)
    for _ in range(26):  # long cracks along the grain
        y, x, l = rng.integers(H), rng.integers(W), rng.integers(6, 30)
        a[y, (np.arange(l) + x) % W] = hx(cols[0]) * 0.75
        if rng.random() < 0.5:
            a[(y + 1) % H, (np.arange(l // 2) + x + 2) % W] = hx(cols[-1]) * 1.05
    for _ in range(5):  # knots
        y, x = rng.integers(2, H - 3), rng.integers(2, W - 4)
        a[y : y + 2, x : x + 3] = hx(cols[0]) * 0.8
        a[y - 1, x : x + 3] = hx(cols[-1])
    if char:  # charred: small square cracks
        for y in range(0, H, 4):
            o = rng.integers(0, 6)
            for x in range(W):
                if (x + o) % 6 == 0 or y % 8 == 0 and (x + o) % 3:
                    if rng.random() < char:
                        a[y : y + 4 if (x + o) % 6 == 0 else y + 1, x] = hx(cols[0]) * 0.6
    return save(n, a)


def planks(n, cols, seed, ph=8, gap=0.35):
    rng = np.random.default_rng(seed)
    W, H = 128, 64
    a = np.zeros((H, W, 3), np.float32)
    v = 0.6 * tn(rng, W, H, 6, 48, 2) + 0.4 * tn(rng, W, H, 10, 10, 2)
    for p in range(H // ph):
        y = p * ph
        off = (rng.random() - 0.5) * 0.34
        a[y : y + ph] = pal(np.clip((v[y : y + ph] - 0.5) * 0.9 + 0.5 + off, 0, 0.999), cols)
        a[y] = hx(cols[0]) * gap
        a[y + 1] = a[y + 1] * 0.6 + hx(cols[-1]) * 0.45
        for e in range(2):
            x = int(rng.integers(0, W))
            a[y + 1 : y + ph, x] = hx(cols[0]) * 0.45
            for d in (-2, 2):
                a[y + 3, (x + d) % W] = hx(cols[0]) * 0.35
                a[y + 2, (x + d) % W] = hx(cols[-1]) * 1.1
        for _ in range(3):
            x, l = int(rng.integers(W)), int(rng.integers(4, 16))
            a[y + int(rng.integers(3, ph)), (np.arange(l) + x) % W] = hx(cols[0]) * 0.7
    return save(n, a)


def speck(n, cols, seed, cx=9, w=64, h=64, cr=0, spark=None, contrast=1.2):
    rng = np.random.default_rng(seed)
    v = 0.7 * tn(rng, w, h, cx, cx, 3) + 0.3 * rng.random((h, w))
    v = (v - 0.5) * contrast + 0.5
    a = pal(v, cols)
    for _ in range(cr):
        x, y = rng.integers(w), rng.integers(h)
        dx = rng.choice((-1, 1))
        for k in range(int(rng.integers(5, 16))):
            a[y % h, x % w] = hx(cols[0]) * 0.55
            a[(y + 1) % h, x % w] = hx(cols[-1])
            if rng.random() < 0.6:
                x += dx
            else:
                y += 1
    if spark:
        for _ in range(w * h // 160):
            a[rng.integers(h), rng.integers(w)] = hx(spark)
    return save(n, a)


def snow():  # few colours, with little dents. And its edges: lit on top, icy below
    r = np.random.default_rng(8)
    v = tn(r, 128, 128, 10, 7, 2)
    a = np.zeros((128, 128, 3), np.uint8)
    a[:] = hx("#dbe8f7")
    a[v < np.quantile(v, 0.27)] = hx("#bdd0ec")
    L, D = "#f8fcff", "#a3bbe0"
    dents = (
        ((0, 0, D), (1, 0, D), (2, 0, D), (0, 1, D), (1, 1, D), (1, 2, L), (2, 2, L), (0, 2, L)),
        ((0, 0, L), (1, 0, L), (0, 1, L), (1, 1, L)),
        ((0, 0, D), (1, 0, D), (0, 1, D), (1, 1, D)),
    )
    for _ in range(34):
        x, y = r.integers(0, 128, 2)
        for dx, dy, c in dents[r.integers(0, 3)]:
            a[(y + dy) % 128, (x + dx) % 128] = hx(c)
    Image.fromarray(a).save(TEX + "snow.png")
    r = np.random.default_rng(8)
    tn(r, 128, 128, 9, 9, 3), tn(r, 128, 128, 26, 26, 1)
    [(r.integers(0, 128, 2), r.integers(0, 4)) for _ in range(150)]  # only to get the same random numbers as before
    W, H = 64, 10
    a = np.zeros((H, W, 3), np.uint8)
    l = np.maximum(1, (1 + 2.2 * r.random(W) ** 2 * 2).astype(int))
    l = np.where(r.random(W) < 0.5, np.roll(l, 1), l)
    for x in range(W):
        for y in range(H):
            if y <= l[x]:
                a[y, x] = hx("#f4f9ff" if y == 0 else "#a9c1e4" if y < l[x] else "#5f7fb6")
            else:
                a[y, x] = hx(["#3a548a", "#46639b", "#2f4676"][int(r.integers(3))])
        if r.random() < 0.2:
            a[3:7, x] = hx("#7f9ccc")
    a[-1] = hx("#1c2b52")
    Image.fromarray(a).save(TEX + "snowside.png")


def coal():
    n = np.random.default_rng(3).random((16, 16))
    n = (n + np.roll(n, 1, 0) * 0.5 + np.roll(n, 1, 1) * 0.5) / 2
    a = np.zeros((16, 16, 3), np.uint8)
    for lo, c in (
        (0, (38, 12, 8)),
        (0.42, (92, 22, 8)),
        (0.55, (196, 60, 12)),
        (0.66, (255, 132, 32)),
        (0.78, (255, 206, 96)),
    ):
        a[n >= lo] = c
    Image.fromarray(a).save(TEX + "coal.png")


def charms():  # two paper charms next to each other
    colours = {".": (250, 240, 214), "r": (200, 26, 30), "k": (52, 40, 44), "d": (206, 190, 160)}
    rows = [
        "........",
        ".rr..rr.",
        ".rr..rr.",
        "........",
        ".kk...k.",
        "..k..kk.",
        ".kk..k..",
        ".k...kk.",
        "......d.",
        "d...dd..",
    ]
    Image.fromarray(np.array([[colours[c] for c in row] for row in rows], np.uint8)).save(TEX + "ofuda.png")


def make():
    snow()
    coal()
    charms()
    beam("beam", ["#33261f", "#43322a", "#54402f", "#66503c", "#7a614a"], 1)
    beam("char", ["#16110f", "#201916", "#2b221d", "#382c25", "#4a3b30"], 2, 0.75)
    beam("beamlight", ["#4d3a2c", "#604938", "#755b45", "#8a6d53", "#a08263"], 8)
    planks("planks", ["#3b2f28", "#4c3d33", "#5e4c3f", "#705c4c", "#84705d"], 3)
    planks("floor", ["#4a3626", "#5e4631", "#74583d", "#8b6c4b", "#a3835e"], 4, 8)
    speck("tile", ["#27303f", "#313c4e", "#3d4a5f", "#4a5971", "#5b6c86"], 5, 10, cr=3)
    speck("tile2", ["#222a38", "#2b3546", "#364255", "#435067"], 15, 10, cr=2)
    speck("stone", ["#4b4f58", "#5a5f69", "#6a707b", "#7b828e", "#8f96a2"], 7, 8, cr=7)
    speck("plaster", ["#6b6459", "#7c7467", "#8c8475", "#9b9384", "#a9a192"], 9, 6, cr=8)
    speck("paper", ["#e3cfa6", "#ecdab4", "#f3e4c2", "#f9eed2"], 10, 8, 32, 32, contrast=0.9)
    speck("bark", ["#1d1a1c", "#292527", "#363032", "#453e3f"], 11, 12)
    # tatami: woven straw with a dark cloth edge every 2 units
    y, x = np.mgrid[0:32, 0:64]
    rng = np.random.default_rng(12)
    v = ((x // 2 + y) % 4) / 4 * 0.5 + 0.5 * tn(rng, 64, 32, 8, 16, 2)
    a = pal(v, ["#6f6a3c", "#857f49", "#989257", "#aaa466"])
    a[(y < 2)] = hx("#2a2f2a")
    save("tatami", a)
