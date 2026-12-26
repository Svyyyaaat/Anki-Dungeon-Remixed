# the torch and the candles: every frame is a small 3D flame that goes through the same light, blur, glow and colours as the picture
# SHAPE_flames.png: all pieces of all frames (alpha: how much the flame covers), and the soft glow around them. SHAPE_flames.bin: where they are
import json
import struct
from concurrent.futures import ThreadPoolExecutor
import cv2
import numpy as np
from PIL import Image
from light import GLOW, blur, bloom, bright, film, grey, lin, shrink, soft, srgb, tone
from parts import pack
from paths import OUT

FRAMES, SPEED = 36, 12  # pictures, pictures per second
SQUARE = 1 / 16.0
SMALL = 8  # the glow is this much smaller
rgb = lambda s: [int(s[i : i + 2], 16) for i in (1, 3, 5)]
FIRE = lin(
    np.array([rgb(c) for c in "#5a0f0a #8e1c0c #c4350f #ee6414 #ff9a26 #ffc94a #ffeb96 #fffbe0".split()]) / 255.0
)
# the Mage's candles have the colours of the streams that the game draws
STREAMS = (
    np.array([rgb(c) for c in "#962808 #d63c0c #f06e14 #f2bc1c #f0ee34 #f4f37d #f5f4e8 #fafaf8".split()], np.float32)
    / 255
)
BRIGHT = dict(rogue=5.0, cleric=7.0, entrance=5.0)  # how much brighter than the place they are


def noise(seed, long, wide):  # smooth, repeats along
    t = np.random.default_rng(seed).random((long, wide + 2))

    def f(u, v):
        u = u % long
        a, b = np.floor(u).astype(int), np.floor(v).astype(int)
        p, q = u - a, v - b
        p, q = p * p * (3 - 2 * p), q * q * (3 - 2 * q)
        at = lambda x, y: t[x % long, np.clip(y, 0, wide + 1)]
        return (at(a, b) * (1 - p) + at(a + 1, b) * p) * (1 - q) + (at(a, b + 1) * (1 - p) + at(a + 1, b + 1) * p) * q

    return f


def ribbon(curve, long, wide, on, colour):  # squares along a curve that look at the camera
    P = np.array([curve(t) for t in np.linspace(0, 1, long + 1)])
    T = np.gradient(P, axis=0)
    B = np.cross(T / np.linalg.norm(T, axis=1, keepdims=True), np.array([0, -1, 0.25]))
    B /= np.linalg.norm(B, axis=1, keepdims=True)
    at = lambda j, i: P[i] + B[i] * (j - wide / 2) * SQUARE
    corners = lambda j, i: np.array([at(j, i), at(j, i + 1), at(j + 1, i + 1), at(j + 1, i)])
    return [(corners(j, i), int(colour[j, i])) for j, i in zip(*np.nonzero(on))]


TORCHES = dict(rogue=[(1.585, 0.06, 2.26)], entrance=[(2.06, 4.50, 2.20), (-2.06, 4.50, 2.20)])  # see places.py and entrance.py


def torch(f, at):
    turn, out = 2 * np.pi * f / FRAMES, []
    long, wide, lean = 11, 5, 0.07
    for x, y, heat, seed in ((at[0] - SQUARE, at[1] + 0.06, 0.62, 31), (at[0], at[1], 0.86, 7)):
        i, j = np.arange(long)[None].repeat(wide, 0), np.arange(wide)[:, None].repeat(long, 1)
        a = i - 24 * f / FRAMES
        n = noise(seed, 6, 4)(a / 4.0, j / 1.9) + 0.5 * noise(seed + 1, 12, 6)(a / 2.0, j / 1.0 + 0.3)
        n = 0.5 + ((n + 0.25 * noise(seed + 2, 24, 8)(a * 1.0, j * 1.0)) / 1.75 - 0.5) * 1.25
        t, s = (i + 0.5) / long, np.abs((j + 0.5) / wide * 2 - 1)
        h = np.minimum(1, t / 0.12) ** 0.7 * np.minimum(1, (1 - t) / 0.9) ** 0.8 * 1.10
        h = h - s * (0.50 + 0.45 * t) + (n - 0.5) * 0.95
        _, parts = cv2.connectedComponents((h > 0.18).astype(np.uint8), connectivity=4)
        on = (h > 0.18) & np.isin(parts, [c for c in parts[:, 0] if c > 0])  # only what hangs together with the bottom
        k = np.clip(np.clip((h - 0.18) / 0.95 * heat, 0, 0.999) * 8.8, 0, 7).astype(int)
        if seed == 31:  # the one behind is only its darker outside
            on, k = on & (i < 8), np.minimum(k, 3)
        bow = (
            lambda t: x - 0.06 * np.sin(4 * t) * (1 + 0.5 * np.sin(turn)) + lean * t**1.4 * np.sin(2 * turn - 3 * t + 7)
        )
        out += ribbon(lambda t: np.array([bow(t), y, at[2] + long * SQUARE * t]), long, wide, on, k)
    return out


def candle(c, x, y, z, f):  # two squares wide, and a tip that leans to one side
    turn = 2 * np.pi * f / FRAMES
    n = float(noise(100 + c, 9, 2)(np.array(9 * f / FRAMES), np.array(0.5)))
    a = int(float(noise(200 + c, 4, 2)(np.array(4 * f / FRAMES), np.array(0.5))) > 0.5)
    k, on = np.zeros((2, 4), int), np.zeros((2, 4), bool)
    on[:, 0], k[:, 0], k[a, 0] = 1, 5, 6
    on[a, 1], k[a, 1], on[1 - a, 1], k[1 - a, 1] = 1, 5 if n > 0.5 else 4, n > 0.30, 3
    on[a, 2], k[a, 2], on[a, 3], k[a, 3] = n > 0.38, 3, n > 0.74, 2
    bow = lambda t: x + 0.045 * t * t * np.sin(turn + c) + 0.025 * t * t * np.sin(3 * turn + 2.0 * c)
    return ribbon(lambda t: np.array([bow(t), y - 0.04, z - 0.01 + 4 * SQUARE * t]), 4, 2, on, k)


def candles():  # where they are in the church, see places.py and sides.py
    c = [(-1.75, 2.35, 0.42), (-1.95, 2.5, 0.6), (-1.55, 2.55, 0.3), (1.75, 2.4, 0.55), (1.95, 2.5, 0.36)]
    c += [(1.58, 2.6, 0.7), (-1.85, 3.15, 0.5), (1.9, 3.2, 0.44)]
    c, r = [(x, y, (0.0 if y < 2.6 else 0.28) + z) for x, y, z in c], np.random.default_rng(111)
    for x in (4.6, 8.0, -4.6, -8.0):
        for k in range(3):
            c.append((x + (k - 1) * 0.24, 2.35 + 0.14 * (k % 2), r.uniform(0.3, 0.7)))
            r.integers(99)
    return [p for p in c if abs(p[0]) < 7]


class Flames:
    def __init__(self, place):
        self.place, self.hero = place, place.hero
        warm = place.s["warm"]
        place.colours("place", warm)
        self.streams = json.load(open(place.file("still", "cold", ".json"))).get("fire", [])
        self.y, self.z = place.colours("still", warm)
        if self.hero == "mage":
            self.colour = STREAMS
        else:
            c = srgb(film(FIRE * (1 + BRIGHT[self.hero] * warm) * place.s["exposure"])).astype(np.float32)
            self.colour = place.few(c, None, warm, False)  # some of the few colours of the picture
        # the place without flames: its light before and after the glow
        self.x = place.light(self.y, self.z)
        self.glowing = bloom(self.x, place.s["bloom"])
        if self.hero == "mage":
            q = place.light(*place.colours("fire", warm))
            self.glowing = self.x + (bloom(q, place.s["bloom"]) - q)
        H, W = place.H, place.W
        c = np.concatenate([q[0] for f in range(FRAMES) for q in self.squares(f)])
        m = int(0.06 * H)
        c = c[(c[:, 0] > -m) & (c[:, 0] < W + m)]
        left, right = max(0, int(c[:, 0].min()) - m), min(W, int(c[:, 0].max()) + m)
        top, bottom = max(0, int(c[:, 1].min()) - m), min(H, int(c[:, 1].max()) + m)
        self.box, self.at = (left, right, top, bottom), (slice(top, bottom), slice(left, right))  # where they can be
        self.near = self.look(self.y[self.at], self.z[self.at])
        self.small = lambda a: shrink(a, W // SMALL, H // SMALL)
        self.glowing_small = self.small(self.glowing)
        self.vignette_small = self.small(np.repeat(place.vignette.astype(np.float32), 3, 2))

    def squares(self, f):  # corners in points of the picture, how far away, colour, which flame. Far ones first
        p, out = self.place, []
        if self.hero == "mage":
            for n, s in enumerate(s for s in self.streams if s["nl"] <= 3):
                q = float(noise(300 + n, 9, 2)(np.array(9 * f / FRAMES), np.array(0.5)))
                c = np.array(s["p"])
                for i, k in ((0, 6 if q > 0.55 else 5), (1, 3 if q > 0.42 else 2 if q > 0.24 else -1)):
                    if k >= 0:
                        a = np.array([c[0, i], c[0, i + 1], c[1, i + 1], c[1, i]])
                        xy = np.stack([(a[:, 0] - p.left) / p.part * p.W, (1 - a[:, 1]) * p.H + 0.002 * p.H], 1)
                        out.append((xy, a[:, 2].mean(), k, n))
        else:
            for n, q in enumerate(
                [torch((f + 9 * n) % FRAMES, at) for n, at in enumerate(TORCHES[self.hero])]  # each in its own time
                if self.hero in TORCHES
                else [candle(n, *c, f) for n, c in enumerate(candles())]
            ):
                for c, k in q:
                    u, v, d = p.project(c[:, 0], c[:, 1], c[:, 2])
                    out.append((np.stack([p.column(u), v * p.H], 1), float(d.mean()), k, n))
        return sorted(out, key=lambda q: -q[1])

    def paint(self, squares):  # them in the picture, and how much of every point they are
        y, z, S, H, W = self.y.copy(), self.z.copy(), 4, self.place.H, self.place.W
        cover = np.zeros(z.shape, np.float32)
        for c, d, k, _ in squares:
            a0, b0 = np.maximum(np.floor(c.min(0)).astype(int) - 1, 0)
            a1, b1 = np.minimum(np.ceil(c.max(0)).astype(int) + 2, (W, H))
            if a0 >= a1 or b0 >= b1:
                continue
            at, m = (slice(b0, b1), slice(a0, a1)), np.zeros(((b1 - b0) * S, (a1 - a0) * S), np.uint8)
            cv2.fillConvexPoly(m, np.round(((c - [a0, b0]) * S - 0.5) * 16).astype(np.int32), 1, cv2.LINE_8, 4)
            m = m.reshape(b1 - b0, S, a1 - a0, S).mean((1, 3)) * (z[at] > d - 0.05)
            y[at] = srgb(lin(y[at]) * (1 - m[..., None]) + lin(self.colour[k]) * m[..., None])
            z[at][m > 0.5] = d
            cover[at] = np.maximum(cover[at], np.minimum(1, cover[at] + m))
        return y.astype(np.float32), z, cover

    def look(self, y, z):  # the steps of Place.light that a flame changes
        s, zf = self.place.s, self.place.info["zf"]
        x = blur(
            self.place.shine(y).astype(np.float32), np.minimum(z, s["furthest"]), zf * 1.02, s["blur"], self.place.H
        )
        return self.place.haze(x, z, s)

    def frame(self, f):  # what its flames add: everything around them, and only their glow (small) in the whole picture
        s, H, W = self.place.s, self.place.H, self.place.W
        a, b, t, e = self.box
        squares = self.squares(f)
        y, z, cover = self.paint(squares)
        d = self.look(y[self.at], z[self.at]) - self.near
        n, w = int(0.012 * H), np.zeros(d.shape[:2], np.float32)
        w[
            0 if t == 0 else n : d.shape[0] - (0 if e == H else n),
            0 if a == 0 else n : d.shape[1] - (0 if b == W else n),
        ] = 1
        d *= w[..., None]
        x = self.x[self.at]
        h, whole = bright(x + d) - bright(x), np.zeros((H, W, 3), np.float32)
        whole[self.at] = h
        sizes = GLOW[:2] if self.hero == "mage" else GLOW  # the Mage's room is bright enough
        much = s["bloom"] * 10 * (0.5 if self.hero == "mage" else 1.0)
        glows = [k * soft(self.small(whole), max(0.8 / SMALL, size * H / SMALL)) for size, k in sizes]
        wide = cv2.resize(sum(glows[1:]), (W, H), interpolation=cv2.INTER_LINEAR)[self.at]
        near = 0.42 * soft(h, max(0.8, 0.004 * H)) + wide
        p, v = self.glowing[self.at], self.place.vignette[self.at]
        full = tone(p + d + near * much, s)
        more = np.maximum((full - tone(p, s)) * v, 0)
        more = np.maximum(more, 0.7 * soft(more, 0.0014 * H))
        halo = tone(self.glowing_small + sum(glows) * much, s) - tone(self.glowing_small, s)
        # only as much light as is added, but in the fire's own colour, so that nothing of what is behind it is in it
        own = lambda light, q: np.clip(grey(np.maximum(light, 0))[..., None] * hue(q), 0, 1).astype(np.float32)
        full = np.clip(full * v, 0, 1).astype(np.float32)
        return (
            own(more, near),
            own(halo * self.vignette_small, sum(glows)),
            [(q[0], q[3]) for q in squares],
            full,
            cover[self.at],
        )


def hue(q):
    c = srgb(np.clip(q / (q.max(2, keepdims=True) + 1e-6), 0, 1))
    return c / (grey(c)[..., None] + 1e-3)


def make(place, threads=2):
    H, W, out = place.H, place.W, OUT + place.hero + "/" + place.shape + "_flames"
    flames = Flames(place)
    left, _, top, _ = flames.box
    with ThreadPoolExecutor(threads) as pool:
        frames = list(pool.map(flames.frame, range(FRAMES)))
    # the glow: one picture, and how strong it is in each frame
    halo = np.array([f[1] for f in frames])
    mean = np.maximum(halo.mean(0), 0)
    k = np.clip((mean.max(2, keepdims=True) - 0.006) / 0.03, 0, 1)
    mean = mean * k * k * (3 - 2 * k)
    strong = np.array([float((h * mean).sum() / max((mean * mean).sum(), 1e-9)) for h in halo])
    strong = np.convolve(np.r_[strong[-1:], strong, strong[:1]], [0.25, 0.5, 0.25], "valid")
    mean *= strong.max()  # the game can't make it brighter, only darker
    strong /= strong.max()
    whole = cv2.resize(mean, (W, H), interpolation=cv2.INTER_LINEAR)[flames.at]
    v, u = np.nonzero(mean.max(2) > 1.5 / 255)
    x0, y0 = max(0, u.min() - 1), max(0, v.min() - 1)
    glow = (np.clip(mean[y0 : v.max() + 2, x0 : u.max() + 2], 0, 1) * 255 + 0.5).astype(np.uint8)
    glow = np.concatenate([glow, glow[..., :1] * 0], 2)
    # every flame of every frame: its colour and how much it covers, around it only light
    pieces, foot, edge = [], {}, int(0.009 * H)
    kinds = sorted({n for f in frames for _, n in f[2]})
    for f, (more, _, squares, full, cover) in enumerate(frames):
        light, near = np.clip(more - whole * strong[f], 0, 1), {}
        for n in kinds:
            m = np.zeros(light.shape[:2], np.uint8)
            for c, k in squares:
                if k == n:
                    cv2.fillConvexPoly(m, np.round(c - [left, top]).astype(np.int32), 1)
            if m.any():
                m = cv2.dilate(m, cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (2 * edge + 1,) * 2))
            near[n] = soft(m.astype(np.float32), edge / 3.5)
        total = np.maximum(sum(near.values()), 1.0)[..., None]
        for n, m in near.items():
            mine = (cover * (m / total[..., 0] > 0.5))[..., None]
            q = mine * full + (1 - cover[..., None]) * light * m[..., None] / total
            q = (np.concatenate([q, mine], 2) * 255 + 0.5).astype(np.uint8)
            q[q.max(2) < 3] = 0
            v, u = np.nonzero(q.max(2))
            if len(v) >= 12:
                q = q[v.min() : v.max() + 1, u.min() : u.max() + 1]
                pieces.append((f, n, left + u.min(), top + v.min(), q))
        for c, n in squares:
            foot.setdefault(n, []).append((c[:, 0].mean(), c[:, 1].max() + 0.002 * H))
    sheet, at = pack([glow] + [q[4] for q in pieces], 9e5, 2)
    x, y = at[0]
    h, w = glow.shape[:2]
    border = slice(y - 2, y + h + 2), slice(x - 2, x + w + 2)
    sheet[border] = np.pad(glow, ((2, 2), (2, 2), (0, 0)), "edge")
    few = sheet.copy()  # without the last bits of each colour it is much smaller
    few[..., :3] = np.minimum((sheet[..., :3].astype(int) + 2) // 4 * 4, 255)
    few[border] = sheet[border]
    Image.fromarray(few).save(out + ".png", optimize=True)
    # the glow: where it is in the picture and in this one, how strong in each frame. The flames: where they stand. Then all pieces
    kinds = sorted({q[1] for q in pieces})
    o = struct.pack(">bbb", SPEED, FRAMES, len(kinds)) + struct.pack(">6h", x0, y0, w, h, x, y)
    o += bytes(int(np.clip(round(v * 100), 0, 255)) for v in strong)
    for n in kinds:
        c = np.array(foot[n])
        c = c[c[:, 1] >= c[:, 1].max() - 0.004 * H].mean(0)
        o += struct.pack(">hh", *(int(np.clip(round(v), 0, m)) for v, m in zip(c, (W, H))))
    o += struct.pack(">h", len(pieces))
    for i, (f, n, x, y, q) in enumerate(pieces):
        o += struct.pack(">bb6h", f, kinds.index(n), x, y, q.shape[1], q.shape[0], *at[i + 1])
    open(out + ".bin", "wb").write(o)
    print("    %d flames, %d pieces" % (len(kinds), len(pieces)))
