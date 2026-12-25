# plants as pixel pictures, plus her sprite cut out of the game's own sheets
import numpy as np, math
from PIL import Image
from paths import GAME, TEX

hx = lambda s: tuple(int(s[i : i + 2], 16) for i in (1, 3, 5)) + (255,)


def grass(n, w, h, seed, k, cols, snow=True):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    for b in range(k):
        x = w / 2 + r.normal(0, w * 0.16)
        l = h * r.uniform(0.45, 0.98)
        bend = r.normal(0, 0.5) + (x - w / 2) / w * 1.6
        c = hx(cols[int(r.integers(len(cols)))])
        for j in range(int(l)):
            t = j / l
            X = int(round(x + bend * w * 0.42 * t**2.1))
            Y = h - 1 - j
            if t > 0.86:
                Y += int((t - 0.86) * l * 1.0)
            if 0 <= X < w and 0 <= Y < h:
                a[Y, X] = c
                if j < l * 0.22 and X + 1 < w:
                    a[Y, X + 1] = hx(cols[0])
        if r.random() < 0.4 and 0 <= X < w - 1 and 1 <= Y < h:
            a[Y, X + 1] = c
            a[Y - 1, X] = hx(cols[-1])
    if snow:
        for i in range(w):
            q = int(2.6 * math.exp(-(((i - w / 2) / (w * 0.22)) ** 2)) + r.random() * 1.2 - 0.2)
            a[h - q : h, i] = hx("#dfe8f6") if q > 0 else a[h - q : h, i]
    Image.fromarray(a).save(TEX + n + ".png")


def tree(n, w, h, seed, thick, cols=("#17151a", "#231f26", "#322c34"), lean=0.0, depth=6, snow="#c9d6ea", spread=1.0):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    top = np.zeros((h, w), bool)

    def line(x, y, an, l, t, d):
        n_ = int(l)
        for k in range(n_):
            an += r.normal(0, 0.055)
            x += math.cos(an)
            y -= math.sin(an)
            tt = max(1, t * (1 - 0.35 * k / n_))
            hz = abs(math.cos(an)) > 0.5
            for q in range(int(round(tt))):
                X = int(round(x + (0 if hz else q - tt / 2)))
                Y = int(round(y + (q - tt / 2 if hz else 0)))
                if 0 <= X < w and 0 <= Y < h:
                    a[Y, X] = hx(cols[2 if q == 0 else 0 if q >= tt - 1 and tt > 2 else 1])
                    top[Y, X] |= hz and q == 0
            if d > 0 and k > n_ * 0.35 and r.random() < 0.045:
                line(
                    x,
                    y,
                    an + r.choice((-1, 1)) * r.uniform(0.5, 1.1) * spread,
                    l * r.uniform(0.3, 0.55),
                    max(1, tt * 0.5),
                    d - 1,
                )
        if d > 0:
            for s in ((-1, 1) if r.random() < 0.86 else (0,)):
                line(
                    x,
                    y,
                    an + s * r.uniform(0.25, 0.62) * spread + (math.pi / 2 - an) * 0.12,
                    l * r.uniform(0.62, 0.86),
                    max(1, t * 0.64),
                    d - 1,
                )

    line(w / 2, h, math.pi / 2 + lean, h * 0.27, thick, depth)
    if snow:
        for y, x in zip(*np.nonzero(top)):
            if y > 0 and a[y - 1, x, 3] == 0 and r.random() < 0.8:
                a[y - 1, x] = hx(snow)
    Image.fromarray(a).save(TEX + n + ".png")


def fir(n, w, h, seed, cols=("#141e26", "#1b2a33", "#243942"), snow=("#8fa6c4", "#c3d2e8")):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    y = 3
    k = 0
    a[h - 8 : h, w // 2 - 1 : w // 2 + 2] = hx("#1a1619")
    a[0:4, w // 2] = hx(cols[1])
    while y < h - 9:
        f = (y / h) ** 0.86
        hw = max(2, w * 0.48 * f)
        th = int(5 + 7 * f)
        for j in range(th):
            t = j / th
            ww = hw * (0.35 + 0.65 * t)
            for x in range(int(w / 2 - ww), int(w / 2 + ww) + 1):
                e = ww - abs(x - w / 2)
                jag = math.sin(x * 1.7 + k * 2) * 1.1 + r.normal(0, 0.5)
                Y = int(y + j + abs(x - w / 2) * 0.16)
                if 0 <= x < w and Y < h and e + jag > 0:
                    a[Y, x] = hx(cols[int(np.clip(2 - t * 2.4 + r.normal(0, 0.35) + 0.5 * (x < w / 2), 0, 2))])
                if 0 <= x < w and Y < h and e + jag > 0 and t < 0.34 and r.random() < 0.8 - 0.5 * t:
                    a[Y, x] = hx(snow[int(r.random() < 0.55)])
        y += max(3, int(th * 0.62))
        k += 1
    Image.fromarray(a).save(TEX + n + ".png")


def branch(n, w, h, seed):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)

    def go(x, y, an, l, t, d):
        for k in range(int(l)):
            an += r.normal(0, 0.05)
            x += math.cos(an)
            y += math.sin(an)
            tt = max(1, t * (1 - 0.6 * k / l))
            for q in range(-int(tt * 0.7) - 1, int(round(tt))):
                X, Y = int(round(x)), int(round(y + q - tt / 2))
                if 0 <= X < w and 0 <= Y < h:
                    a[Y, X] = hx("#dfe8f6") if q < 0 else hx("#1c181c")
            if d and r.random() < 0.11:
                go(
                    x,
                    y,
                    an + r.choice((-1, 1)) * r.uniform(0.4, 0.9),
                    l * r.uniform(0.25, 0.5),
                    max(1, tt * 0.55),
                    d - 1,
                )

    go(0, h * 0.3, 0.22, w * 0.95, 6, 3)
    Image.fromarray(a).save(TEX + n + ".png")


def small(n, rows, c):
    a = np.zeros((len(rows), len(rows[0]), 4), np.uint8)
    for y, r in enumerate(rows):
        for x, ch in enumerate(r):
            if ch in c:
                a[y, x] = hx(c[ch])
    Image.fromarray(a).save(TEX + n + ".png")


def her():
    h = Image.open(GAME + "sprites/oni_hair.png").convert("RGBA")
    s = Image.open(GAME + "sprites/oni.png").convert("RGBA")
    c = Image.new("RGBA", (40, 26))
    c.alpha_composite(h.crop((0, 0, 40, 26)))
    c.alpha_composite(s.crop((0, 90, 12, 105)), (20, 7))
    b = c.getbbox()
    c.crop(b).save(TEX + "her.png")


def make():
    straw = ["#5a4a33", "#7b6745", "#9c8459", "#bda477"]
    for i, (w, h, k) in enumerate(((22, 20, 13), (28, 26, 18), (18, 14, 9), (34, 30, 22))):
        grass("grass%d" % i, w, h, 30 + i, k, straw)
    tree("tree0", 150, 190, 3, 9)
    tree("tree1", 130, 170, 8, 7, lean=0.12)
    tree("tree2", 110, 150, 14, 6, lean=-0.1)
    fir("fir0", 72, 140, 1)
    fir("fir1", 60, 118, 2)
    fir("fir2", 84, 164, 3)
    branch("branch", 96, 56, 4)
    her()
