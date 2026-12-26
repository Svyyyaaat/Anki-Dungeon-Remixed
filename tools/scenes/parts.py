# the place without what moves in the game (picture, how near everything is), and all of that as small lit pictures in one:
# SHAPE.jpg, SHAPE_depth.png, SHAPE_parts.png and SHAPE_parts.bin (where they are and how they move)
import json
import math
import struct
import cv2
import numpy as np
from PIL import Image
import hillside
from light import COS, FOCUS, SIN, VIEW, ease, lin, soft, texture, tone
from paths import OUT

SWAY = (0.26, 0.05)  # how far the camera goes to the side and up in the game
# how far the top goes to the side (in squares), and what it hangs on
KINDS = [
    (("n_h_vine",), 2.2, "top"),
    (("n_h_cr",), 0.9, "crown"),
    (("h_cr",), 1.0, "crown"),
    (("h_reed",), 2.6, "root"),
    (("h_cat",), 2.2, "root"),
    (("k_blade", "k_tuft"), 1.7, "root"),
    (("k_fern",), 1.4, "root"),
    (("k_sprout",), 0.9, "root"),
    (("k_flow",), 1.2, "root"),
    (("h_fir", "h_gr"), 1.7, "root"),
    (("h_och",), 1.9, "root"),
    (("h_hx", "h_sh_"), 1.25, "root"),
    (("h_bush",), 1.2, "root"),
    (("h_fern", "h_frn"), 1.5, "root"),
    (("h_flw",), 1.3, "root"),
    (("h_mist",), 0.0, "mist"),
    (("grass",), 1.5, "root"),
    (("tree",), 1.8, "root"),
    (("h_open", "h_page"), 0.0, "floats"),
    (("h_rat",), 0.0, "rat"),
    (("h_mtd",), 0.0, "still"),
]


def kind(name):
    for names, reach, k in KINDS:
        if name.startswith(names):
            return reach, k
    raise Exception("how does this move? " + name)


def bend(k, f):  # how much of the way each height goes. f: 0 bottom, 1 top
    f = np.clip(f, 0, 1)
    return dict(root=f**1.5, top=(1 - f) ** 1.3, crown=0.55 + 0.45 * f).get(k, f * 0.0)


def bobs(p):  # to the side and up, in the game's units
    if p["kind"] == "floats":
        return 0.03, 0.11 if "open" in p["name"] or "i3_book" in p["name"] else 0.09
    return dict(mist=(1.2, 0.0), fog=(0.8, 0.0), rat=(0.24, -0.413)).get(p["kind"], (0.0, 0.0))


nearness = lambda z: 1 / z - 1 / FOCUS


class Near:  # how near the still picture is: a grid of points that the game moves
    def __init__(self, place, z):
        self.gx, self.gy = (20, 32) if place.tall else (36, 20)
        W, H = place.W, place.H
        if place.hero == "entrance":  # the stones against the sky have to stay straight, so it moves with the wall
            z = np.where(z > 40, 15.2, z)
        d = (1 / np.clip(z, 2, 60) - 1 / place.info["zf"]).astype(np.float32)
        circle = lambda n: cv2.getStructuringElement(cv2.MORPH_ELLIPSE, (n * H // 2048,) * 2)
        if place.hero == "mage":  # books and candles alone don't bend the picture
            d = cv2.morphologyEx(d, cv2.MORPH_OPEN, circle(150))
        if place.hero == "cleric":
            d = cv2.morphologyEx(d, cv2.MORPH_CLOSE, circle(340))
        d = soft(cv2.dilate(d, np.ones((31, 31))), W / self.gx * 0.3)
        y = [min(H - 1, round(j * H / self.gy)) for j in range(self.gy + 1)]
        x = [min(W - 1, round(i * W / self.gx)) for i in range(self.gx + 1)]
        self.picture = np.clip((d[y][:, x] / 0.25 + 0.5) * 255 + 0.5, 0, 255).astype(np.uint8)
        self.grid = (self.picture / 255.0 - 0.5) * 0.25

    def at(self, u, v):  # like in the game
        x, y, g = np.clip(u, 0, 0.9999) * self.gx, np.clip(v, 0, 0.9999) * self.gy, self.grid
        a, b = x.astype(int), y.astype(int)
        f, h = x - a, y - b
        return (g[b, a] * (1 - f) + g[b, a + 1] * f) * (1 - h) + (g[b + 1, a] * (1 - f) + g[b + 1, a + 1] * f) * h


# ---- light for squares that can't be seen
def tint(c, a):  # what the light makes of the colours of a whole thing
    mc, ma = c.mean(0), a.mean(0)
    return mc, ma, float(np.clip(((a - ma) * (c - mc)).sum() / (((a - ma) ** 2).sum() + 1e-3 * len(a)), 0, 2.0))


tinted = lambda t, a: np.clip(t[0] + t[2] * (a - t[1]), 0, 1)


def fill(c, a, seen):  # like those around them: how bright, and how much fog
    for s in (2.2, 6.6, 26.4):
        w = seen.astype(np.float32)
        k = soft(w, s)[..., None]
        mean = lambda q: soft(q * w[..., None], s) / np.maximum(k, 1e-6)
        mc, ma = mean(c), mean(a)
        va = (mean(a * a) - ma * ma).sum(-1, keepdims=True)
        slope = np.clip((mean(a * c) - ma * mc).sum(-1, keepdims=True) / (va + 1e-3), 0, 2.0)
        m = (~seen) & (k[..., 0] > 0.02)
        c[m] = np.clip(mc + slope * (a - ma), 0, 1)[m]
        seen = seen | m
        if seen.all():
            break
    return c, seen


def cut_out(c, on, s, pad):  # a picture with soft edges, straight alpha
    c = np.pad(c, ((pad, pad), (pad, pad), (0, 0)))
    a = np.pad(on.astype(np.float32), pad)
    x = c * a[..., None]
    if s > 0.05:
        x, a = soft(x, s), soft(a, s)
    around = soft(x, 1.5) / np.maximum(soft(a, 1.5)[..., None], 1e-5)
    c = np.where(a[..., None] > 0.004, x / np.maximum(a[..., None], 1e-4), around)
    return np.clip(np.concatenate([c, a[..., None]], -1), 0, 1)


def no_gaps(x, z, H, W):  # thin slits of bright sky between two far trunks: the further one goes on there
    m = (z > 60).astype(np.uint8)
    m &= ~cv2.morphologyEx(m, cv2.MORPH_OPEN, np.ones((1, int(0.03 * H)), np.uint8))
    x, smooth = x.copy(), soft(x, 2.0)
    far, near = int(0.0105 * H), max(3, int(0.0040 * H))
    for v in np.flatnonzero(m.any(1)):
        e = np.flatnonzero(np.diff(np.pad(m[v], 1).astype(int)))
        for a, b in zip(e[::2], e[1::2]):
            if a >= far + 4 and b <= W - far - 4:
                left = z[v, a - 3] > z[v, b + 2]
                a, b = (a - far, b + near) if left else (a - near, b + far)
                x[v, a:b] = smooth[v, a - 3] if left else smooth[v, b + 2]
    return x


class Parts:
    def __init__(self, place):
        self.place, self.hero, self.H, self.W = place, place.hero, place.H, place.W
        self.random = np.random.default_rng(7)
        self.out = OUT + self.hero + "/" + place.shape
        self.pictures()
        self.things = []
        self.plants()
        if self.hero in ("mage", "oni", "cleric", "kitsune"):
            self.boxes()
        if self.hero == "kitsune":
            hillside.wisps(self)
        self.things.sort(key=lambda p: -p["y"])
        for p in self.things:
            p["shift"] = self.shift(p) if self.hero == "kitsune" or "patch" not in p else 0.0
        self.try_out()
        self.tiles, self.quads = (
            [],
            [],
        )  # small pictures; where they go: order, picture, corners, size of a square, softness, phase, speed, overlap
        self.strips()
        for n, p in enumerate(self.things):
            if p["used"] is not None:
                self.cut(n, p)
        self.in_front()
        self.save()

    # ---- the place with and without them
    def pictures(self):
        p, H, W = self.place, self.H, self.W
        fire = "fire" if self.hero == "mage" else None
        self.sharp, z_all = p.finished("place", 0.0, fire)
        whole, _ = p.finished("place", None, fire)
        # the lamps glow like in the whole picture, if the game draws no flames
        glow = fire or (None if self.hero in ("oni", "rogue", "cleric", "entrance") else "place")
        rest, self.z = p.finished("still", None, glow)
        if self.hero in ("mage", "oni", "cleric", "kitsune"):
            self.only = p.finished("moving", 0.0, fire)[0]
        # what is still and could be seen before looks exactly like before
        same = np.abs(z_all - self.z) < 0.012
        if self.hero not in ("mage", "oni"):
            same &= np.abs(p.fit(p.things("still")) - p.fit(p.things("place"))) < 0.5
        if self.hero == "kitsune":
            rest = hillside.behind(whole, rest, same, z_all, self.z, p.tall)
        elif self.hero not in ("rogue", "cleric", "entrance"):  # not even the soft rim of a moving thing may stay behind
            same = cv2.morphologyEx(same.astype(np.uint8), cv2.MORPH_CLOSE, np.ones((2, 2), np.uint8))
            d = cv2.distanceTransform(same, cv2.DIST_L2, 5)
            same = np.clip((d / H - 0.005) / 0.006, 0, 1)[..., None].astype(np.float32)
            rest = whole * same + rest * (1 - same)
        if self.hero == "huntress":
            rest = no_gaps(rest, self.z, H, W)
        grain = np.random.default_rng(1).random((H, W))[..., None] - 0.5
        x = np.clip(rest * 255 + grain * 0.6 + 0.5, 0, 255).astype(np.uint8)
        Image.fromarray(x).save(self.out + ".jpg", quality=92, subsampling=0, optimize=True, progressive=False)
        self.jpg = np.asarray(Image.open(self.out + ".jpg").convert("RGB"))
        self.near = Near(p, z_all if self.hero in ("mage", "cleric") else self.z)
        Image.fromarray(np.repeat(self.near.picture[..., None], 3, 2)).save(self.out + "_depth.png", optimize=True)

    # ---- the things. x, y, z: middle of the bottom. w, h: squares, q: size of one. c: their colours, seen: those that can be seen
    def plants(self):  # flat pictures. Every square has a number
        p, r = self.place, self.random
        ids = np.round(p.fit(p.things("place"))).astype(np.int64)
        self.ids = ids.ravel()
        order = np.argsort(self.ids, kind="stable")
        numbers, colour = self.ids[order], self.sharp.reshape(-1, 3)
        for d in json.load(open(p.file("still", "cold", ".json")))["plants"]:
            name = d["name"]
            if self.hero == "kitsune" and name[:2] in ("c_", "n_") and name[2:4] in ("k_", "h_"):
                name = name[2:]
            reach, k = kind(name)
            reach *= 1.0 if d["name"].startswith(("h_fir", "tree", "h_mist")) else 1.25
            a = texture(d["png"])[::-1]
            a = a[:, ::-1] if d["flip"] else a
            w, h = d["w"], d["h"]
            j, i = np.nonzero(a[..., 3] > 0.5)
            assert a.shape[:2] == (h, w) and len(j) == d["n"], d["name"]
            lo, up = np.searchsorted(numbers, [d["f0"], d["f0"] + d["n"]])
            at, e = order[lo:up], numbers[lo:up] - d["f0"]
            n = np.bincount(e, minlength=len(j))
            n = np.where(n < 0.3 * (np.median(n[n > 0]) if (n > 0).any() else 0), 0, n)
            s, ok = np.stack([np.bincount(e, colour[at, m], minlength=len(j)) for m in range(3)], 1), n > 0
            c, seen = np.zeros((h, w, 3), np.float32), np.zeros((h, w), bool)
            seen[j[ok], i[ok]] = True
            c[j[ok], i[ok]] = s[ok] / n[ok, None]
            phase = 0.55 * d["x"] + 0.35 * d["y"] + r.uniform(-0.45, 0.45)
            speed = dict(floats=int(r.integers(11, 20)), mist=1).get(k, 0)
            more = dict(reach=reach, kind=k, q=d["scale"] / d["tpu"], flat=a, on=a[..., 3] > 0.5, c=c, seen=seen)
            self.things.append(dict(d, **more, phase=phase, speed=speed))
        for p in self.things:  # the rat's eyes are a thing of their own, but move with it
            if p["name"] == "h_rateye":
                p["phase"] = [q for q in self.things if q["name"] == "h_rat"][0]["phase"]

    def boxes(self):  # things made of boxes: cut out of a picture that has only them. patch: left, right, top, bottom
        r, place = self.random, self.place
        for d in place.boxes("moving"):
            m = place.covered("moving", [d])
            v, u = np.nonzero(m)
            if len(v) < 8:
                continue
            a, b, c, e = u.min(), u.max() + 1, v.min(), v.max() + 1
            x, y, z = [(d["lo"][i] + d["hi"][i]) / 2 for i in range(3)]
            far, m = place.project(x, y, z)[2], m[c:e, a:b]
            p = dict(name=d["name"], patch=(a, b, c, e), x=x, y=y, z=z, far=far, q=1 / 16.0, w=b - a, h=e - c, n=0)
            p.update(on=m > 0, cover=m, c=self.only[c:e, a:b], seen=m >= 0.99, reach=0.0, kind="floats")
            p["phase"], p["speed"] = 0.55 * x + float(r.uniform(-0.45, 0.45)), 0
            if self.hero == "oni":  # the charms on the door
                p.update(reach=0.7, kind="top")
            elif self.hero == "kitsune":  # bushes
                foot = (d["lo"][0] + d["hi"][0]) / 2, d["lo"][1] * 0.8 + d["hi"][1] * 0.2, d["lo"][2]
                p.update(reach=1.5, kind="root", foot=foot, depth=hillside.depth(place, m, p["patch"], far))
            else:
                p["speed"] = int(r.integers(11, 17))
            self.things.append(p)

    def shift(self, p):  # things with roots stay where the ground under them is in the picture
        if p["kind"] != "root":
            return 0.0
        x, y, z = self.place.project(*p.get("foot", (p["x"], p["y"], p["z"])))
        u = self.place.column(x) / self.W
        if not (0 <= u <= 1 and 0 <= y <= 1):
            return 0.0
        e = float(self.near.at(np.array(u), np.array(y)) - nearness(p.get("far", z)))
        return e if abs(e) < 0.012 else 0.0

    def aside(self, p, z, m):  # to the side, in the game's units, at height z
        return p["reach"] * p["q"] * bend(p["kind"], (z - p["z"]) / (p["h"] * p["q"])) * m

    def raster(self, p, sx, sy, m, bx=0.0, by=0.0):
        """Where the squares of one thing are, with the camera at sx, sy and the wind m: part of the picture, column and row of the square, how far away"""
        H, W, place = self.H, self.W, self.place
        if p["kind"] == "still":
            m = bx = by = 0.0
        if "patch" in p:
            a, b, c, e = p["patch"]
            n = nearness(p["far"]) + p["shift"]
            x = int(round((-sx / VIEW * n + (bx + p["reach"] * p["q"] * m * 0.6) / (p["far"] * VIEW)) * H))
            y = int(round((sy / VIEW * n - by / (p["far"] * VIEW)) * H))
            a0, b0, c0, e0 = max(0, a + x), min(W, b + x), max(0, c + y), min(H, e + y)
            if a0 >= b0 or c0 >= e0:
                return None
            j, i = np.mgrid[c0 - y - c : e0 - y - c, a0 - x - a : b0 - x - a]
            return a0, b0, c0, e0, i, j, p["on"][j, i], p["depth"][j, i] if "depth" in p else np.float64(p["far"])
        x0, x1 = p["x"] - p["w"] / 2 * p["q"], p["x"] + p["w"] / 2 * p["q"]
        z0, z1 = p["z"], p["z"] + p["h"] * p["q"]
        far = p["reach"] * p["q"] * abs(m) + abs(bx)
        xs, ys = [], []
        for x in (x0 - far, x1 + far):
            for z in (z0 + by, z1 + by):
                u, v, d = place.project(x, p["y"], z)
                n = nearness(d) + p["shift"]
                xs.append(place.column(u - sx / VIEW * n))
                ys.append((v + sy / VIEW * n) * H)
        a, b = max(0, int(min(xs)) - 1), min(W, int(max(xs)) + 2)
        c, e = max(0, int(min(ys)) - 1), min(H, int(max(ys)) + 2)
        if a >= b or c >= e:
            return None
        row = (np.arange(c, e) + 0.5) / H
        n = nearness(place.project(p["x"], p["y"], (z0 + z1) / 2)[2]) + p["shift"]
        for _ in range(2):
            t = (0.5 - (row - sy / VIEW * n)) * VIEW
            high = (p["y"] + 10.15) * (t * COS - SIN) / (COS + t * SIN)
            d = (p["y"] + 10.15) * COS - high * SIN
            n = nearness(d) + p["shift"]
        z = high + place.camera - by
        x = ((np.arange(a, b) + 0.5) / W * place.part + place.left) * 16 / 9
        x = (x[None] + sx / VIEW * n[:, None] - 0.5 * 16 / 9) * VIEW * d[:, None] - bx - self.aside(p, z, m)[:, None]
        i = np.floor((x - x0) / p["q"]).astype(int)
        j = np.broadcast_to(np.floor((z - z0) / p["q"]).astype(int)[:, None], i.shape)
        ok = (i >= 0) & (i < p["w"]) & (j >= 0) & (j < p["h"])
        i, j = np.where(ok, i, 0), np.where(ok, j, 0)
        return a, b, c, e, i, j, ok & p["on"][j, i], d[:, None]

    def shifted(self, sx, sy):  # the still place with the camera there: where each point comes from, how far away it is
        y, x = np.mgrid[0 : self.H, 0 : self.W].astype(np.float32)
        n = self.near.at((x + 0.5) / self.W, (y + 0.5) / self.H).astype(np.float32)
        x, y = x + n * sx / VIEW * self.H, y - n * sy / VIEW * self.H
        return cv2.remap(self.z, x, y, cv2.INTER_NEAREST, borderMode=cv2.BORDER_REPLICATE), x, y

    # ---- which squares are ever seen: with the camera in every corner and all kinds of wind
    def try_out(self):
        H, W, r, P = self.H, self.W, self.random, self.things
        SX, SY = SWAY
        views = [(0, 0, 0), (1, 1, 1.4), (-1, 1, 1.4), (1, -1, -1), (-1, -1, -1)]
        views += [(1, 0, "any"), (-1, 0, "any"), (0, 1, "any"), (0, -1, "any"), (0.5, 0, 1.4), (-0.5, 0, -1)]
        if any(p["kind"] == "rat" for p in P):  # it hides, and is seen on its way there too
            views += [(a, b, f / 8) for f in range(1, 8) for a in (-1, 0, 1) for b in (-1, 1)]
        self.views, keep = [], [np.zeros((p["h"], p["w"]), bool) for p in P]
        for number, (sx, sy, wind) in enumerate(views):
            sx, sy = sx * SX, sy * SY
            z = self.shifted(sx, sy)[0]
            m = r.uniform(-1, 1.4, len(P)) if wind == "any" else np.full(len(P), float(wind))
            bob = []
            for p, k in zip(P, m):
                k = min(1, max(0, k)) if p["kind"] == "rat" else k / 1.4 if wind == "any" else np.sign(k)
                bob.append((bobs(p)[0] * (-k if p["kind"] == "rat" else k), bobs(p)[1] * k))
            self.views.append((sx, sy, m, bob))
            top = np.full((H, W), -1, np.int32)
            ti, tj = np.zeros((H, W), np.int16), np.zeros((H, W), np.int16)
            for n, p in enumerate(P):
                q = self.raster(p, sx, sy, m[n], *bob[n])
                if q is not None:
                    a, b, c, e, i, j, ok, d = q
                    ok = ok & (d < z[c:e, a:b] + 0.02)
                    top[c:e, a:b][ok], ti[c:e, a:b][ok], tj[c:e, a:b][ok] = n, i[ok], j[ok]
            on = top >= 0
            o = np.argsort(top[on], kind="stable")
            i, j, e = ti[on][o], tj[on][o], np.searchsorted(top[on][o], np.arange(len(P) + 1))
            for n in range(len(P)):
                keep[n][j[e[n] : e[n + 1]], i[e[n] : e[n + 1]]] = True
            if number == 0 and any(p["n"] for p in P):  # check: at rest it is the picture we had
                numbers = np.full(H * W, -1, np.int64)
                where = np.flatnonzero(on.ravel())[o]
                for n, p in enumerate(P):
                    k = slice(e[n], e[n + 1])
                    if p["n"]:
                        numbers[where[k]] = (
                            p["f0"] + (np.cumsum(p["on"].ravel()).reshape(p["on"].shape) - 1)[j[k], i[k]]
                        )
                f0, count = np.array(sorted((p["f0"], p["n"]) for p in P if p["n"])).T
                w = np.maximum(np.searchsorted(f0, self.ids, side="right") - 1, 0)
                real = np.where((self.ids >= f0[w]) & (self.ids < f0[w] + count[w]), self.ids, -1)
                print("    squares where they should be: %.2f%%" % (100 * (real == numbers).mean()), flush=True)
        for n, p in enumerate(P):  # and those next to them, as the wind can be a bit different
            if p["kind"] in ("root", "top", "crown") and "patch" not in p:
                keep[n] = (cv2.dilate(keep[n].astype(np.uint8), np.ones((3, 3))) > 0) & p["on"]
            if p["kind"] in ("mist", "fog"):  # drifts away from the others: nothing of it may be missing
                q = self.raster(p, 0, 0, 0.0)
                if q is not None:
                    m = np.zeros_like(keep[n])
                    m[q[5][q[6]], q[4][q[6]]] = True
                    keep[n] |= cv2.dilate(m.astype(np.uint8), np.ones((1, 2 * int(3 / p["q"]) + 1))) > 0
        for p, k in zip(P, keep):  # how soft it is, and the squares to cut out. unit: size of a square in the picture
            far = p.get("far") or place_far(self.place, p)
            unit = 1.0 if "patch" in p else p["q"] / (far * VIEW) * self.H
            p["soft"], p["s"] = softness(self.radius(far) / unit)
            p["pad"] = pad = 0 if p["s"] < 0.05 else int(math.ceil(2.2 * p["s"]))
            p["unit"], p["keep"] = unit / self.H, k
            k = np.pad(k & p["on"], pad)
            p["used"] = (
                (cv2.dilate(k.astype(np.uint8), np.ones((2 * pad + 1,) * 2)) > 0 if pad else k) if k.any() else None
            )

    def radius(self, z):  # of the blur
        z, K = min(z, self.place.s["furthest"]), self.place.s["blur"]
        c = 1 / np.clip(z, 1.5, 70) - 1 / (self.place.info["zf"] * 1.02)
        r = K * abs(c) * self.H * (1 + 2.2 * ease(np.clip((z - 19) / 7, 0, 1)))
        return 0.0 if abs(c) < 0.010 else min(r, 0.02 * self.H)

    # ---- still things that something further away goes behind: cut out of the still picture, drawn once more in front of it
    def strips(self):
        H, W, P = self.H, self.W, self.things
        mark = np.zeros((H, W), bool)
        for sx, sy, m, bob in self.views:
            z, x, y = self.shifted(sx, sy)
            hit = np.zeros((H, W), bool)
            for n, p in enumerate(P):
                if p["used"] is None:
                    continue
                q = self.raster(dict(p, on=p["keep"] & p["on"]), sx, sy, m[n], *bob[n])
                if q is not None:
                    a, b, c, e, _, _, ok, d = q
                    g = max(1, int(round(p["pad"] * p["unit"] * H)) + 1)
                    ok = cv2.dilate(ok.astype(np.uint8), np.ones((2 * g + 1, 2 * g + 1))) > 0
                    hit[c:e, a:b] |= ok & (d > z[c:e, a:b] + 0.03)
            v, u = np.nonzero(hit)
            x = np.clip(np.round(x[v, u]).astype(int), 0, W - 1)
            mark[np.clip(np.round(y[v, u]).astype(int), 0, H - 1), x] = True
        mark = cv2.dilate(mark.astype(np.uint8), np.ones((3, 3))) > 0
        z = np.minimum(self.z, 200.0)  # y of what is in the still picture
        still = -10.15 + z * COS + (0.5 - (np.arange(H)[:, None] + 0.5) / H) * VIEW * z * SIN
        if self.hero == "kitsune":
            still = hillside.order(self, still)
        mark &= still < max((p["y"] for p in P if p["used"] is not None), default=0) + 0.1
        area = [(0, 0, 0, 0, 0)]  # where each thing can be, and how far away
        for n, p in enumerate(P):
            for sx, sy, m, bob in self.views[:5] if p["used"] is not None else []:
                q = self.raster(p, sx, sy, m[n], *bob[n])
                if q is not None:
                    g = int(p["pad"] * p["unit"] * H) + 30
                    area.append((q[0] - g, q[1] + g, q[2] - g, q[3] + g, p["y"]))
        area, S, O = np.array(area), 24, 0.25  # neighbours overlap a bit, so that no gap can open between them
        for t in range(0, H, S):
            for l in range(0, W, S):
                m = mark[t : t + S, l : l + S]
                if not m.any():
                    continue
                ys = area[(area[:, 0] < l + S) & (area[:, 1] > l) & (area[:, 2] < t + S) & (area[:, 3] > t), 4]
                ys = np.unique(ys)
                slot = np.searchsorted(ys, still[t : t + S, l : l + S] + 0.02)
                for k in np.unique(slot[m]):
                    on = m & (slot == k)
                    if k >= len(ys) or on.sum() < 4:  # nothing is behind it
                        continue
                    v, u = np.nonzero(on)
                    a, b, c, e = l + u.min(), l + u.max() + 1, t + v.min(), t + v.max() + 1
                    y, x = np.clip(np.arange(c - 1, e + 1), 0, H - 1), np.clip(np.arange(a - 1, b + 1), 0, W - 1)
                    alpha = mark[y][:, x] & (np.searchsorted(ys, still[y][:, x] + 0.02) == k)
                    alpha[1:-1, 1:-1] |= on[c - t : e - t, a - l : b - l]
                    self.tiles.append(np.dstack([self.jpg[y][:, x], alpha * np.uint8(255)]))
                    box = ((a - O, c - O), (b + O, c - O), (b + O, e + O), (a - O, e + O))
                    corners = [
                        (*self.spot(x, y), float(self.near.at(np.array(x / W), np.array(y / H))), 0.0, 0.0)
                        for x, y in box
                    ]
                    order = (ys[k] + (ys[k - 1] if k else ys[k] - 1)) / 2
                    self.quads.append((float(order), len(self.tiles) - 1, corners, 1 / H, 1.0, 0.0, 0, O))

    def spot(self, x, y):  # of the picture, in heights of the wide one
        return (self.place.left + x / self.W * self.place.part) * 16 / 9, y / self.H

    # ---- one lit picture in tiles, from the top down
    def add(self, p, picture, used, order, corner, whole=False):
        h, w = picture.shape[:2]
        size = 8 if p["unit"] * self.H > 4 and len(self.things) > 60 else 16
        if whole:
            size = 99 if self.hero == "kitsune" else size
        over = 0.0 if whole else 0.02 if p["soft"] >= 1.0 else 0.08
        for t in range(0, h, size):
            for l in range(0, w, size):
                part = picture[t : t + size, l : l + size, 3]
                m = used[t : t + size, l : l + size] & (part > 0.01)
                if whole:
                    around = picture[max(0, t - 1) : t + size + 1, max(0, l - 1) : l + size + 1, 3]
                    m = np.full(part.shape, bool((around > 0.004).any()))
                if not m.any():
                    continue
                v, u = np.nonzero(m)
                a, b, c, e = l + u.min(), l + u.max() + 1, t + v.min(), t + v.max() + 1
                y, x = np.arange(c - 1, e + 1), np.arange(a - 1, b + 1)
                ok = ((y >= 0) & (y < h))[:, None] & ((x >= 0) & (x < w))[None]
                y, x = np.clip(y, 0, h - 1), np.clip(x, 0, w - 1)
                tile = picture[y][:, x].copy()
                tile[..., 3] *= ok & used[y][:, x]
                self.tiles.append((tile * 255 + 0.5).astype(np.uint8))
                box = ((a - over, c - over), (b + over, c - over), (b + over, e + over), (a - over, e + over))
                speed = -4 if p.get("kind") == "rat" else p["speed"]
                corners = [corner(*q) for q in box]
                self.quads.append((order, len(self.tiles) - 1, corners, p["unit"], p["soft"], p["phase"], speed, over))

    def cut(self, n, p):
        place, (bx, by) = self.place, bobs(p)
        if p["kind"] == "fog":
            self.tiles.append(p["tile"])
            self.quads.append((p["y"], len(self.tiles) - 1, *hillside.wisp_quad(self, p), 0.0))
        elif "patch" in p:
            pad, far, (left, _, up, _) = max(1, p["pad"]), p["far"], p["patch"]
            cover, k = p["cover"].copy(), p["seen"].astype(np.float32)[..., None]
            around = soft(p["c"] * k, 1.2) / np.maximum(soft(k, 1.2)[..., None], 1e-3)
            if self.hero == "kitsune":  # slivers too thin to have a colour of their own
                cover[soft(k[..., 0], 0.8) < 0.12] = 0
            c = np.where(k > 0, p["c"], np.where(around.sum(-1, keepdims=True) > 0.01, around, p["c"]))
            c, a = np.pad(c, ((pad, pad), (pad, pad), (0, 0)), mode="edge"), np.pad(cover, pad)
            if p["s"] > 0.05:
                x, a = soft(c * a[..., None], p["s"]), soft(a, p["s"])
                c = np.where(a[..., None] > 0.004, x / np.maximum(a[..., None], 1e-4), c)
            p["soft"] = 1.0

            def corner(i, j):
                x = p["reach"] * p["q"] * float(bend(p["kind"], np.array(1 - (j - pad) / p["h"]))) + bx
                n = nearness(far) + p["shift"]
                return *self.spot(left + i - pad, up + j - pad), n, x / (far * VIEW), by / (far * VIEW)

            used = cv2.dilate(np.pad(p["keep"], pad).astype(np.uint8), np.ones((2 * pad + 1,) * 2)) > 0
            self.add(p, np.clip(np.dstack([c, a]), 0, 1), used, p["y"], corner)
        else:
            pad, w = p["pad"], p["flat"].shape[1]

            def corner(i, j):
                z = p["z"] + (p["h"] - (j - pad)) * p["q"]
                u, v, d = place.project(p["x"] + (i - pad - w / 2) * p["q"], p["y"], z)
                x = float(self.aside(p, np.array(z), 1.0)) + bx
                return u, v, nearness(d) + p["shift"], x / (d * VIEW), abs(by) / (d * VIEW)

            picture = cut_out(self.colours(p), p["on"], p["s"], pad)[::-1]
            self.add(p, picture, p["used"][::-1], p["y"], corner, p["kind"] == "mist")

    def colours(self, p):  # of all its squares
        flat, seen, c = p["flat"][..., :3], p["seen"], p["c"]
        if seen.sum() < 8:  # like the nearest one of its kind
            others = [q for q in self.things if "flat" in q and q["seen"].sum() > 7]
            like = lambda q: abs(q["x"] - p["x"]) + 2 * abs(q["y"] - p["y"]) + (q["name"][:5] != p["name"][:5]) * 1.5
            q = min(others, key=like) if others else None
            t = tint(q["c"][q["seen"]], q["flat"][..., :3][q["seen"]]) if q else (0.0, 0.0, 1.0)
            return np.where(seen[..., None], c, tinted(t, flat)).astype(np.float32)
        t = tint(c[seen], flat[seen])
        c, done = fill(c.copy(), flat, seen.copy())
        c[~done] = tinted(t, flat[~done])
        return c

    def in_front(self):  # out of focus, right in front of the camera
        place, H, W = self.place, self.H, self.W
        moon = place.beams() * np.array([150, 196, 255]) / 255 * 0.37 if self.hero == "oni" else None
        for (a, x0, y0, k, r, colour), (name, cx, *_) in zip(place.front(), place.s["front"]):
            h, w = a.shape[:2]
            softly, s = softness(r * H / k)
            pad = (int(math.ceil(2.2 * s)) + (self.hero == "kitsune")) if s > 0.05 else 0
            top = name.startswith(("h_cr", "branch"))
            c = lin(a[..., :3]) * np.array(colour)
            if name == "branch":
                hue, much, *_ = place.s["haze"]
                c = c * (1 - much) + np.array(hue) * much
            y = np.clip((y0 + (np.arange(h) + 0.5) * k).astype(int), 0, H - 1)
            x = np.clip((x0 + (np.arange(w) + 0.5) * k).astype(int), 0, W - 1)
            c = tone(c.astype(np.float32), place.s) * place.vignette[y][:, x]
            c = (c if moon is None else c + moon[y][:, x]).astype(np.float32)
            picture = cut_out(c, a[..., 3] > 0.5, s, pad)

            def corner(i, j):
                f = float(bend("crown" if top else "root", np.array(1 - (j - pad) / h)))
                return *self.spot(x0 + (i - pad) * k, y0 + (j - pad) * k), 0.135, (1.0 if top else 1.7) * k / H * f, 0.0

            phase = 0.55 * (cx - 0.5) * 2 + float(self.random.uniform(-0.5, 0.5)) - 2.5
            p = dict(unit=k / H, soft=softly, phase=phase, speed=0)
            self.add(p, picture, np.ones(picture.shape[:2], bool), -99.0, corner, True)

    # ---- one picture with all of them, and the list
    def save(self):
        self.quads.sort(key=lambda q: -q[0])
        behind = len(self.quads)
        if self.hero == "mage":  # what is in front of the fire is drawn after it
            behind = self.around_fire()
        sheet, at = pack(self.tiles, 1000 * 1000) if self.tiles else (np.zeros((4, 4, 4), np.uint8), {})
        Image.fromarray(sheet).save(self.out + "_parts.png", optimize=True)
        number = lambda v, k: int(np.clip(round(v * k), -32768, 32767))
        o = struct.pack(">hh", len(self.quads), behind)
        for _, i, corners, unit, softly, phase, speed, over in self.quads:
            (x, y), (h, w) = at[i], self.tiles[i].shape[:2]
            how = (
                number(unit, 2e5),
                int(np.clip(round(softly * 100), 0, 100)),
                speed,
                round(over * 100),
                number(phase, 1000),
            )
            o += struct.pack(">hhhhhbbbh", x + 1, y + 1, x + w - 1, y + h - 1, *how)
            for x, y, near, dx, dy in corners:
                o += struct.pack(">ffhhh", x, y, number(near, 1e5), number(dx, 2e5), number(dy, 2e5))
        open(self.out + "_parts.bin", "wb").write(o)
        print("    %d things, %d parts, %d x %d" % (len(self.things), len(self.quads), sheet.shape[1], sheet.shape[0]))

    def around_fire(self):
        streams = json.load(open(self.place.file("still", "cold", ".json")))["fire"]
        fire = np.array([q for s in streams for row in s["p"] for q in row])
        fx, fz = np.stack([fire[:, 0] * 16 / 9, 1 - fire[:, 1]], 1), fire[:, 2]

        def front(corners):
            c = np.array([v[:2] for v in corners])
            m = ((fx > c.min(0) - 0.012) & (fx < c.max(0) + 0.012)).all(1)
            return m.any() and 1 / (np.mean([v[2] for v in corners]) + 1 / FOCUS) < np.median(fz[m])

        front = [front(q[2]) for q in self.quads]
        glow = np.asarray(Image.open(self.out + "_glow.png").convert("RGB")).astype(np.float32)
        for q, f in zip(self.quads, front):  # those get no light from the game: a bit of it is in them
            if f:
                x, y = np.mean([v[:2] for v in q[2]], 0)
                y, x = np.clip(y, 0, 0.999), np.clip(self.place.column(x) / self.W, 0, 0.999)
                light = glow[int(y * glow.shape[0]), int(x * glow.shape[1])] * 0.19
                tile = self.tiles[q[1]]
                tile[..., :3] = np.clip(tile[..., :3] + light + 0.5, 0, 255).astype(np.uint8)
        self.quads = [q for q, f in zip(self.quads, front) if not f] + [q for q, f in zip(self.quads, front) if f]
        return len(self.quads) - sum(front)


def place_far(place, p):
    return place.project(p["x"], p["y"], p["z"] + p["h"] * p["q"] / 2)[2]


def softness(
    r,
):  # for a blur of so many squares: how soft the game draws their edges, and how much the picture itself is blurred
    return (max(r * 1.73, 0.0), 0.0) if r <= 0.577 else (1.0, math.sqrt(r * r / 4 - 1 / 12))


def pack(tiles, large, gap=0):  # all in one picture, and where each is
    W = 2048 if sum((t.shape[0] + 2 * gap) * (t.shape[1] + 2 * gap) for t in tiles) > large else 1024
    x = y = high = 0
    at = {}
    for i in sorted(range(len(tiles)), key=lambda i: (-tiles[i].shape[0], 0 if gap else -tiles[i].shape[1])):
        h, w = tiles[i].shape[0] + 2 * gap, tiles[i].shape[1] + 2 * gap
        if x + w > W:
            x, y, high = 0, y + high, 0
        at[i] = x + gap, y + gap
        x, high = x + w, max(high, h)
    sheet = np.zeros((y + high, W, 4), np.uint8)
    for i, (x, y) in at.items():
        sheet[y : y + tiles[i].shape[0], x : x + tiles[i].shape[1]] = tiles[i]
    return sheet, at
