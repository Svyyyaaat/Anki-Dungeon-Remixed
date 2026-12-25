# the pictures of the hero's page and for slow phones: everything put together like the game does it, at rest. plain.jpg, tall_plain.jpg
import os
import struct
import cv2
import numpy as np
from PIL import Image
from fire import NOISE
from flames import STREAMS
from light import PART
from paths import OUT


def picture(path, kind="RGB"):
    return np.array(Image.open(path).convert(kind)).astype(np.float32)


class Reader:
    def __init__(self, path):
        self.data, self.at = open(path, "rb").read(), 0

    def __call__(self, what):
        out = struct.unpack_from(">" + what, self.data, self.at)
        self.at += struct.calcsize(">" + what)
        return out


def parts(x, read, sheet, column, count):  # each is a quad of the sheet
    H, W = x.shape[:2]
    for _ in range(count):
        l, t, r, b, square, soft, _, more, _ = read("5h3bh")
        l, t, r, b = l - more / 100, t - more / 100, r + more / 100, b + more / 100
        corners = [read("ffhhh") for _ in range(4)]
        xs, ys = [column(c[0]) for c in corners], [c[1] * H for c in corners]
        x0, x1 = max(0, int(min(xs))), min(W, int(np.ceil(max(xs))))
        y0, y1 = max(0, int(min(ys))), min(H, int(np.ceil(max(ys))))
        if x0 >= x1 or y0 >= y1:
            continue
        v = t + (np.arange(y0, y1) + 0.5 - ys[0]) / (ys[3] - ys[0]) * (b - t)
        w = ((v - t) / (b - t))[:, None]
        left, right = xs[0] * (1 - w) + xs[3] * w, xs[1] * (1 - w) + xs[2] * w
        u = l + (np.arange(x0, x1)[None] + 0.5 - left) / (right - left) * (r - l)
        # crisp squares with a small soft edge, like the shader
        k = 1 / max(soft / 100, 1 / max(1.0, square / 2e5 * H))
        crisp = lambda q: (np.floor(q - 0.5) + np.clip((q - 1 - np.floor(q - 0.5)) * k + 0.5, 0, 1)).astype(np.float32)
        q = cv2.remap(sheet, crisp(u), np.repeat(crisp(v)[:, None], x1 - x0, 1), cv2.INTER_LINEAR)
        a = q[..., 3:] / 255 * ((u >= l) & (u < r) & ((v >= t) & (v < b))[:, None])[..., None]
        x[y0:y1, x0:x1] = x[y0:y1, x0:x1] * (1 - a) + q[..., :3] * a


def fire(x, read, column):
    H, noise = x.shape[0], NOISE / 255
    count = read("h")[0]
    read("512s")

    def at(u, v):
        a, b = int(np.floor(u)), int(np.floor(v))
        f, g = u - a, v - b
        f, g = f * f * (3 - 2 * f), g * g * (3 - 2 * g)
        n = lambda a, b: noise[a & 63, b & 7]
        return (n(a, b) * (1 - f) + n(a + 1, b) * f) * (1 - g) + (n(a, b + 1) * (1 - f) + n(a + 1, b + 1) * f) * g

    streams, before = [], x.copy()
    for _ in range(read("b")[0]):
        long, wide, tail, heat = read("hbhh")
        p = np.array(read("%dh" % (3 * (long + 1) * (wide + 1)))).reshape(wide + 1, long + 1, 3)
        streams.append((long, wide, tail / 1000, heat / 1000, p))
    for _ in range(count):
        s, i, j = read("bhb")
        long, wide, tail, heat, p = streams[s]
        u, side = (i + 0.5) / long, abs((j + 0.5) / wide * 2 - 1)
        h = 1.02 * min(1, u / 0.12) ** 0.7 * min(1, (1 - u) / tail) ** 0.8 - 0.8 * side
        q = at(i / 12 + s * 7.3, j / 2.4 + s) + 0.5 * at(i / 6 + s * 3.1, j / 1.2 + s + 3)
        q = (q + 0.25 * at(i / 3 + s * 5.7, j / 0.8 + s + 5)) / 1.75
        h += (q - 0.5) * 1.55 - 0.18
        if h > 0:
            c = STREAMS[min(7, int(h / 0.95 * heat * 0.86 * 8.8))] * 255
            v = [
                (column(p[b, a, 0] / 8192), p[b, a, 1] / 8192 * H)
                for b, a in ((j, i), (j, i + 1), (j + 1, i + 1), (j + 1, i))
            ]
            cv2.fillConvexPoly(
                x, np.round(np.array(v) * 16).astype(np.int32), [float(round(k)) for k in c], cv2.LINE_AA, 4
            )
    for _ in range(read("h")[0]):  # what is in front of it
        l, r, t, b = np.array(read("4h")) / 8192
        at_ = slice(round(t * H), round(b * H)), slice(max(0, round(column(l))), round(column(r)))
        x[at_] = before[at_]


def flames(x, path):
    read, sheet = Reader(path + ".bin"), picture(path + ".png", "RGBA")
    cover, sheet = sheet[..., 3:] / 255, sheet[..., :3]
    _, frames, count = read("3b")
    a, b, w, h, u, v = read("6h")
    strong = read("%dB" % frames)
    read("%dh" % (2 * count))
    q = cv2.resize(sheet[v : v + h, u : u + w], (w * 8, h * 8), interpolation=cv2.INTER_LINEAR)
    to = x[b * 8 : (b + h) * 8, a * 8 : (a + w) * 8]
    to += q[: to.shape[0], : to.shape[1]] * strong[0] / 100
    for _ in range(read("h")[0]):
        f, _, a, b, w, h, u, v = read("bb6h")
        if f == 0:
            at = slice(b, b + h), slice(a, a + w)
            x[at] = np.minimum(x[at], 255) * (1 - cover[v : v + h, u : u + w]) + sheet[v : v + h, u : u + w]


# where a shadow can fall in the entrance: left, right, top, bottom in heights of the picture. The same as in HeroScene.java
SHADOWS = 0.5 * 16 / 9 - 0.20, 0.5 * 16 / 9 + 0.20, 0.58, 0.84


def unlit(place):
    """The ground without the moonlight, SHAPE_dark.jpg. The game shows it in the shape of a hero, and that is their shadow"""
    l, r, t, b = SHADOWS
    x, _ = place.finished("still", moon=False)
    at = slice(round(t * place.H), round(b * place.H)), slice(round(place.column(l)), round(place.column(r)))
    im = Image.fromarray((x[at] * 255 + 0.5).astype(np.uint8))
    im.save(OUT + place.hero + "/" + place.shape + "_dark.jpg", quality=92, subsampling=0, optimize=True)


def make(hero, shape):
    path = OUT + hero + "/" + shape
    x = picture(path + ".jpg")
    H, W = x.shape[:2]
    column = lambda a: ((a * 9 / 16 - 0.5) / (PART if shape == "tall" else 1.0) + 0.5) * W
    light = lambda name: cv2.resize(picture(path + name), (W, H)) if os.path.exists(path + name) else 0
    read, sheet = Reader(path + "_parts.bin"), picture(path + "_parts.png", "RGBA")
    count, behind = read("hh")
    parts(x, read, sheet, column, behind)
    x += light("_glow.png") * 0.26
    if hero == "mage":
        fire(x, Reader(OUT + "mage/fire.bin"), column)
    if os.path.exists(path + "_flames.bin"):
        flames(x, path + "_flames")
    parts(x, read, sheet, column, count - behind)
    x = np.clip(x + light("_beam.png") * (0.87 if hero == "rogue" else 1.0), 0, 255)
    size, name = ((513, 800), "/tall_plain.jpg") if shape == "tall" else ((800, 450), "/plain.jpg")
    im = Image.fromarray(cv2.resize(x, size, interpolation=cv2.INTER_AREA).round().astype(np.uint8))
    im.save(OUT + hero + name, quality=88, subsampling=0, optimize=True)
