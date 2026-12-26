# from the renders to pictures: every pixel square gets one colour, the whole picture a few; then blur by distance, haze and glow
import json
import math
import os
import cv2
import numpy as np
from PIL import Image
from paths import RENDER, TEX
from settings import FOG, settings

PART = 1312 / 3640  # the upright picture is this part of the wide one
FOCUS, VIEW = 8.961, 0.9123  # how far away the heroes are, height of the view per distance
SIN, COS = 0.1342, 0.9910  # the camera looks down a bit
DARKEST = 0.74  # of the light that flickers in the game
GREY = np.array([0.299, 0.587, 0.114], np.float32)
A = np.array

cv2.setNumThreads(2)
srgb = lambda x: np.where(x <= 0.0031308, 12.92 * x, 1.055 * np.power(np.maximum(x, 1e-8), 1 / 2.4) - 0.055)
lin = lambda y: np.where(y <= 0.04045, y / 12.92, ((np.maximum(y, 0) + 0.055) / 1.055) ** 2.4)
film = lambda x: np.clip((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0, 1)
grey = lambda a: a @ GREY
soft = lambda a, s: cv2.GaussianBlur(a, (0, 0), s)
shrink = lambda a, w, h: cv2.resize(a.astype(np.float32), (w, h), interpolation=cv2.INTER_AREA)
ease = lambda k: k * k * (3 - 2 * k)


def picture(path):
    return np.asarray(Image.open(path).convert("RGBA")).astype(np.float32) / 255


def texture(name):
    return picture(name if os.path.exists(name) else TEX + name + ".png")


def tone(x, s):  # light to colours
    o = srgb(np.clip(x / (1 + x * 0.18) * s["gain"], 0, 1))
    g = (o @ A([0.299, 0.587, 0.114]))[..., None]
    return np.clip(g + (o - g) * s["saturation"], 0, 1).astype(np.float32)


GLOW = ((0.004, 0.42), (0.014, 0.28), (0.04, 0.19), (0.10, 0.11))
bright = lambda x: np.minimum(np.maximum(x - 0.55, 0), 12.0)


def bloom(x, amount):  # bright things glow
    h, out = bright(x), np.zeros_like(x)
    for size, k in GLOW:
        out += k * soft(h, max(0.8, size * x.shape[0]))
    return x + out * amount * 10


# ---- blur
def disc(r):
    k = int(np.ceil(r))
    y, x = np.mgrid[-k : k + 1, -k : k + 1]
    w = np.clip(r + 0.5 - np.hypot(x, y), 0, 1).astype(np.float32)
    return w / w.sum()


def blur(x, z, focus, K, H):  # by distance. Nothing nearer bleeds into what is behind it
    c = 1 / np.clip(z, 1.5, 70) - 1 / focus
    r = K * np.abs(c) * H * (1 + 2.2 * ease(np.clip((z - 19) / 7, 0, 1)))
    r = np.minimum(np.where(np.abs(c) < 0.010, 0, r), 0.02 * H)
    out = x.copy()
    steps = [0.45, 0.9, 1.5, 2.2, 3.1, 4.2, 5.6, 7.4, 9.6, 12.5, 16, 22, 30]
    for a, b in zip(steps, steps[1:]):
        m = (r >= a) & (r < b)
        if not m.any():
            continue
        w = (c <= c[m].max() + 0.004).astype(np.float32)
        k = disc((a + b) / 2)
        n = cv2.filter2D(x * w[..., None], -1, k, borderType=cv2.BORDER_REPLICATE)
        d = cv2.filter2D(w, -1, k, borderType=cv2.BORDER_REPLICATE)
        out[m] = (n / np.maximum(d, 1e-4)[..., None])[m]
    g = np.clip((soft(r.astype(np.float32), 1.5) - 1.2) / 2, 0, 1)[..., None]
    return out * (1 - g) + soft(out, 1.1) * g


# ---- which pixel square a point belongs to
def key(d):
    thing = np.round(d["fid"]).astype(np.int64)
    at = np.floor(np.clip(d["loc"], 0, 8191)).astype(np.int64)
    return (thing << 26) | (at[..., 0] << 13) | at[..., 1]


def edges(d, first):  # +1 light line, -1 dark line, 0 none, for every square
    at = np.floor(d["loc"].reshape(-1, 3)[first])
    size = d["dim"].reshape(-1, 3)[first]
    w, h, c = np.round(size[:, 0]), np.round(size[:, 1]), np.round(size[:, 2]).astype(int)
    u, v = at[:, 0], at[:, 1]
    e = np.zeros(len(first))
    sides = ((u < 1) & (w >= 4), (u >= w - 1) & (w >= 4), (v < 1) & (h >= 3), (v >= h - 1) & (h >= 3))
    for on, q in zip(sides, (c % 3, c // 3 % 3, c // 9 % 3, c // 27 % 3)):
        on = on & (c > 0)
        e = np.where(on & (q == 1) & (e <= 0), -1, e)
        e = np.where(on & (q == 2), 1, e)
    return e


class Place:
    """The place of one hero, tall or wide. w, h: size of the picture; from, part: what it shows of the wide one"""

    def __init__(self, hero, shape):
        self.hero, self.shape, self.tall = hero, shape, shape == "tall"
        self.s = settings(hero)
        self.W, self.H = (1312, 2048) if self.tall else (2048, 1152)
        self.part = PART if self.tall else 1.0
        self.left = 0.5 - self.part / 2
        self.info = json.load(open(self.file("place", "cold", ".json")))
        self.camera = 3.28 + dict(
            warrior=0.18, mage=0.02, rogue=0.05, huntress=0.12, duelist=0.12, oni=0.12, kitsune=0.05, entrance=0.05
        ).get(hero, 0.0)
        v, u = np.mgrid[0 : self.H, 0 : self.W].astype(np.float32)
        u, v = (u + 0.5) / self.W - 0.5, (v + 0.5) / self.H
        seen = 1080 / 2340 / (PART * 16 / 9) if self.tall else 1.0  # by a phone
        dark = np.minimum((u / seen * 1.515) ** 2 + ((v - 0.6) * 1.43) ** 2, 1.3)
        self.vignette = (1 - self.s["vignette"] * dark)[..., None]
        self._palette, self._squares, self._colours, self._things = {}, {}, {}, {}
        self.flicker = {}  # the light that flickers, of every finished part

    def file(self, part, kind, end=".npz"):
        return RENDER + "_".join((self.hero, self.shape, part, kind)) + end

    def fit(self, a):  # numbers of the large render, in the size of the picture
        k = a.shape[0] // self.H
        a = a[k // 2 :: k, k // 2 :: k][: self.H, : self.W] if k else a
        return a if a.shape == (self.H, self.W) else cv2.resize(a, (self.W, self.H), interpolation=cv2.INTER_NEAREST)

    # ---- where things are in the picture: x, y in heights of the wide one from its top left, and how far away
    def project(self, x, y, z):
        y, z = y + 10.15, z - self.camera
        d = y * COS - z * SIN
        return 0.5 * 16 / 9 + x / (d * VIEW), 0.5 - (y * SIN + z * COS) / (d * VIEW), d

    def column(self, x):
        return (x * 9 / 16 - self.left) / self.part * self.W

    # ---- colours
    def few(self, y, weight, warm, own):  # the same few for the place with and without what moves in the game
        lab = lambda a: cv2.cvtColor(a[None].astype(np.float32), cv2.COLOR_RGB2LAB)[0]
        scale, x, k = A([1.0, 1.5, 1.5], np.float32), lab(y), (warm, own)
        if k not in self._palette:
            some = np.random.default_rng(1).choice(len(x), min(60000, len(x)), p=weight / weight.sum())
            stop = (3, 25, 0.3)
            n = 90 if own else self.s["colours"]
            self._palette[k] = cv2.kmeans(x[some] * scale, n, None, stop, 2, cv2.KMEANS_PP_CENTERS)[2]
        c, o = self._palette[k], np.empty(len(x), int)
        for i in range(0, len(x), 50000):
            o[i : i + 50000] = ((x[i : i + 50000, None] * scale - c[None]) ** 2).sum(-1).argmin(1)
        return np.clip(cv2.cvtColor((c / scale)[None], cv2.COLOR_LAB2RGB)[0][o], 0, 1)

    def squares(self, part):  # light of every square: from the sky and from the fires
        if part not in self._squares:
            small, large = np.load(self.file(part, "small")), np.load(self.file(part, "large"))
            large = {k: large[k] for k in ("fid", "loc", "dim", "z")}
            known, at = np.unique(key(small).ravel(), return_inverse=True)
            n = np.bincount(at)
            z = large["z"]
            ids, first, where = np.unique(key(large).ravel(), return_index=True, return_inverse=True)
            count = np.bincount(where)
            p = np.clip(np.searchsorted(known, ids), 0, len(known) - 1)
            ok = known[p] == ids
            light = []
            for kind in ("cold", "warm") + (("moon",) if self.hero == "entrance" else ()):
                x = np.minimum(np.nan_to_num(np.load(self.file(part, kind))["rgb"]), 60)
                c = np.stack([np.bincount(at, x[..., i].ravel()) / n for i in range(3)], 1)
                # squares too thin for the small render: from their place in the picture
                near = cv2.blur(x, (3, 3)) if self.hero != "kitsune" or part != "moving" else no_sky(x, small["z"])
                near = cv2.resize(near, z.shape[::-1], interpolation=cv2.INTER_LINEAR).reshape(-1, 3)
                m = np.stack([np.bincount(where, near[:, i]) / count for i in range(3)], 1)
                light.append(np.where(ok[:, None], c[p], m))
            e = edges(large, first)
            line = np.where(e > 0, 1.5, np.where(e < 0, 0.42, 1.0))[:, None]
            if (
                self.hero == "kitsune" and part == "moving"
            ):  # a bush square that is seen in the whole place looks like there
                u, all_light, all_line, _, seen, _ = self.squares("place")
                p = np.clip(np.searchsorted(u, ids), 0, len(u) - 1)
                ok = ((u[p] == ids) & (seen[p] >= np.minimum(4, count)))[:, None]
                light = [np.where(ok, a[p], b) for a, b in zip(all_light, light)]
                line = np.where(ok, all_line[p], line)
            self._squares[part] = ids, light, line, where.astype(np.int32), count, z
        return self._squares[part]

    def colours(self, part, warm, own=False, moon=True):  # the picture before any blur or glow, and how far away everything is
        # his tome's gold and brown would be lost in the colours of the church
        own = own or (self.hero, part) == ("cleric", "moving")
        if part != "place" and not own:
            self.colours("place", warm)  # it chooses the colours
        if (part, warm, own, moon) not in self._colours:
            _, light, line, where, count, z = self.squares(part)
            sky = light[0] + (light[2] * self.s["moon"] if moon and len(light) > 2 else 0)
            y = srgb(film((sky + light[1] * warm) * line * self.s["exposure"]))
            y = self.few(y, count.astype(float) ** 0.6, warm, own)[where].reshape(*z.shape, 3).astype(np.float32)
            if y.shape[:2] != (self.H, self.W):
                y = srgb(shrink(lin(y), self.W, self.H)).astype(np.float32)
                z = cv2.resize(z, (self.W, self.H), interpolation=cv2.INTER_NEAREST)
            self._colours[part, warm, own, moon] = y, z
        y, z = self._colours[part, warm, own, moon]
        return y.copy(), z.copy()

    # ---- light in the air
    def beams(self):  # of light, down to the hero's feet
        H, W = self.H, self.W
        y, x = np.mgrid[0:H, 0:W].astype(np.float32)
        fx, fy = (self.info["feet"][0] - self.left) / self.part * W, (1 - self.info["feet"][1]) * H
        out = np.zeros((H, W, 3), np.float32)
        for side, width, strong, slope, colour in self.s["beams"]:
            t = np.clip((fy + 0.012 * H - y) / fy, -0.02, 1.2)
            cx, w = fx + side * H - t * fy * slope, width * H * 0.5 * (1 - 0.30 * t)
            q = np.abs(x - cx) / w
            stripes = 0.80 + 0.20 * np.sin((x - cx) / w * 7 + side * 40) * np.sin((x - cx) / w * 3.1 + 1)
            foot = np.clip((fy + 0.018 * H * np.sqrt(np.clip(1 - q * q, 0, 1)) - y) / (0.05 * H), 0, 1)
            out += (strong * ease(np.clip((1 - q) / 0.38, 0, 1)) * stripes * (0.42 + 0.58 * t) * foot)[..., None] * A(
                colour
            )
        return out

    def haze(self, x, z, s):
        colour, much, start, length = s["haze"]
        far = np.clip((z - self.info["zf"] - start) / length, 0, 1)[..., None]
        return x * (1 - much * far) + A(colour) * much * far

    def shine(self, y):  # lamps and windows stay strong in the blur
        return lin(y).astype(np.float32) * (1 + np.clip(y.max(2, keepdims=True) - 0.72, 0, 1) * 2.2 * self.s["lamps"])

    def light(self, y, z, K=None, warm=1.0, beams=None, front=False, air={}):
        """The place with everything that is in the air, still as light. warm: how much of the light that flickers"""
        s, info, H, W = dict(self.s, **air), self.info, self.H, self.W
        zf = info["zf"]
        near = np.minimum(z, s["furthest"])
        x = blur(self.shine(y).astype(np.float32), near, zf * 1.02, s["blur"] if K is None else K, H)
        if self.hero == "kitsune":
            x = self.fog(x, near)
        x = self.haze(x, z, s)
        X, Y = lambda u: (u - self.left) / self.part * W, lambda v: (1 - v) * H
        yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
        for i, (at, (rx, ry), colour, behind) in enumerate(s["glow"]):
            if isinstance(at, str):
                px, py = X(info["pts"][at][0]), Y(info["pts"][at][1])
            else:
                px, py = X(info["feet"][0]) + at[0] * H, Y(info["feet"][1]) + at[1] * H
            g = np.exp(-(((xx - px) / (rx * H)) ** 2 + ((yy - py) / (ry * H)) ** 2))[..., None]
            k = warm if i in s["lit"] else 1.0
            x = x + k * A(colour) * g * np.clip((z - zf - behind + 1) / s["glow_fade"], 0, 1)[..., None]
        if beams is not None:
            x = x + beams * (1 - 0.5 * np.clip(x, 0, 1))
        for a, px, py, k, r, colour in self.front() if front else []:
            a = np.repeat(np.repeat(a, k, 0), k, 1)
            h, w = a.shape[:2]
            px, py = int(px), int(py)
            xa, ya, xb, yb = max(0, px), max(0, py), min(W, px + w), min(H, py + h)
            if xb <= xa or yb <= ya:
                continue
            q, l = a[ya - py : yb - py, xa - px : xb - px], np.zeros((H, W, 4), np.float32)
            l[ya:yb, xa:xb, :3] = lin(q[..., :3]) * A(colour) * q[..., 3:]
            l[ya:yb, xa:xb, 3] = q[..., 3]
            l = cv2.filter2D(l, -1, disc(r * H))
            x = x * (1 - l[..., 3:]) + l[..., :3]
        return np.maximum(x if beams is None else x + beams * 0.06, 0).astype(np.float32)

    def front(self):  # what is right in front of the camera: picture, left, top, size of a pixel, blur, colour
        oni = self.hero == "oni"
        unit = max(1, round(self.H * 0.0062)) if oni else self.info["texel_h"] * self.H
        for name, cx, cy, size, turned, r, colour in self.s["front"]:
            a = texture(name)
            k = max(1, round(unit * size))
            spread = 1.0 if self.tall or oni else 2.6
            x = self.W / 2 + (cx - 0.5) * spread * self.H * 1080 / 2340 - a.shape[1] * k / 2
            yield a[:, ::-1] if turned else a, x, cy * self.H - a.shape[0] * k / 2, k, r, colour

    def look(self, y, z, fire=None, **how):
        """The same as colours. fire: a picture of the same place, whose glow is used too"""
        x = self.light(y, z, **how)
        if fire:
            q = self.light(*fire, **how)
            return tone(x + (bloom(q, self.s["bloom"]) - q), self.s)
        return tone(bloom(x, self.s["bloom"]), self.s)

    def finished(self, part, K=None, fire=None, moon=True):
        """The place as the game shows it when its light is at the lowest, without what the game draws over it"""
        s, how = self.s, dict(K=K)
        if (self.hero, part) == ("cleric", "moving"):  # the tome is nearer than the air that shines
            colour, _, start, length = s["haze"]
            weak = [(at, size, tuple(0.3 * q for q in c), behind) for at, size, c, behind in s["glow"]]
            how["air"] = dict(haze=(colour, 0.06, start, length), glow=weak)
        get = lambda *a: self.colours(*a, moon=moon)
        y, z = get(part, s["warm"])
        if (self.hero, part) == (
            "kitsune",
            "moving",
        ):  # the bushes alone, but with the place behind them, or its glow would be wrong
            on = self.covered(part, self.boxes(part)) >= 0.99
            all_y, all_z = self.colours("place", s["warm"])
            y, z = np.where(on[..., None], y, all_y).astype(np.float32), np.where(on, z, all_z).astype(np.float32)
        o = self.look(y, z, get(fire, s["warm"]) if fire else None, **how)
        if s["flickers"] == "warm":
            y, _ = get(part, 0.0)
            o0 = self.look(y, z, get(fire, 0.0) if fire else None, warm=0.0, **how)
            self.flicker[part] = np.clip(o - o0, 0, 1)
            o = o0 + self.flicker[part] * DARKEST
        o = o * self.vignette
        if self.hero == "oni":  # moonbeams
            o = o + self.beams() * A([150, 196, 255]) / 255 * 0.37
        return np.clip(o, 0, 1).astype(np.float32), z

    def things(self, part):  # the number of the thing that is seen, for every point of the large render
        if part not in self._things:
            self._things[part] = np.load(self.file(part, "large"))["fid"]
        return self._things[part]

    def boxes(self, part):  # moving things built of boxes
        return json.load(open(self.file(part, "cold", ".json")))["boxes"]

    def covered(self, part, boxes):  # how much of every point is one of them
        f, m = self.things(part), False
        for d in boxes:
            m = m | (f > d["f0"] - 0.5) & (f < d["f0"] + d["n"] - 0.5)
        return shrink(m, self.W, self.H)

    # ---- the fog between the statues on the Kitsune's hill
    def fog(self, x, z):
        H, W = x.shape[:2]
        ground = np.load(RENDER + "ground.npz")["T"]
        yy, xx = np.mgrid[0:H, 0:W].astype(np.float32)
        pitch, view = math.radians(7.71), 2 * math.tan(math.radians(49.04) / 2)
        u = ((xx + 0.5) / W * self.part + self.left - 0.5) * view * 16 / 9
        v = (0.5 - (yy + 0.5) / H) * view
        dy, dz = math.cos(pitch) + v * math.sin(pitch), -math.sin(pitch) + v * math.cos(pitch)
        for k, (at, thick, high, colour) in sorted(enumerate(FOG), key=lambda q: -q[1][0]):
            t = (at + 10.15) / dy
            X, Z = u * t, 3.43 + dz * t
            row = np.full_like(X, (at + 8) * 8, dtype=np.float32)
            g = cv2.remap(
                ground, ((X + 26) * 8).astype(np.float32), row, cv2.INTER_LINEAR, borderMode=cv2.BORDER_REPLICATE
            )
            h = Z - g
            n = np.clip((clouds(X + k * 5.7, Z, 90 + k, 2.6, 0.85) - 0.34) / 0.34, 0, 1)
            a = (
                thick
                * n
                * np.exp(-np.clip(h - 0.15, 0, None) / high)
                * np.clip((z - t) / 0.8, 0, 1)
                * np.clip(1 + h / 0.3, 0, 1)
            )
            c = A(colour)[None, None] * (1 + 0.25 * (n[..., None] - 0.5))
            x = x * (1 - a[..., None]) + c * a[..., None]
        return x.astype(np.float32)


def no_sky(x, z):  # the colour of the neighbours, but never that of the empty sky
    w = (z < 60).astype(np.float32)
    o, k = cv2.blur(x * w[..., None], (3, 3)), cv2.blur(w, (3, 3))[..., None]
    far = cv2.blur(x * w[..., None], (15, 15)) / np.maximum(cv2.blur(w, (15, 15))[..., None], 1e-4)
    return np.where(k > 0, o / np.maximum(k, 1e-4), far).astype(np.float32)


def clouds(x, y, seed, wide, high):  # soft noise
    r, o, total = np.random.default_rng(seed), 0, 0
    step = lambda t: np.floor(t) + ease(t - np.floor(t))
    for k in range(3):
        a = cv2.copyMakeBorder(r.random((64, 64)).astype(np.float32), 0, 1, 0, 1, cv2.BORDER_WRAP)
        u, v = (x / wide * 2**k + k * 7.3) % 64, (y / high * 2**k + k * 3.1) % 64
        o = o + 0.5**k * cv2.remap(a, step(u).astype(np.float32), step(v).astype(np.float32), cv2.INTER_LINEAR)
        total += 0.5**k
    return o / total
