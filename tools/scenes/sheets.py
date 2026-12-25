# hero.png: the hero as they stand in their place. Columns: looking right and left (the Kitsune: also as five monsters), rows: without and with the
# strong light, that flickers. air.png: what flies around, rows: kinds, columns: soft discs and sharp squares, each in 4 strengths
import math
import numpy as np
from PIL import Image
from light import lin, picture, soft, srgb, tone
from paths import GAME, OUT
from settings import settings

SPRITES = GAME + "sprites/"
A = np.array


def light(a, soft_, band, rim, strong, cool, cool_strong, side):
    """Light on a sprite, square by square, and a dark line around it. Two squares wider on every side"""
    L, a = A(soft_, float), np.pad(a, ((2, 2), (2, 2), (0, 0)))
    on = (a[..., 3] > 0.5).astype(np.float32)
    gy, gx = np.gradient(soft(on, 2.2) * 0.6 + soft(on, 1.1) * 0.4)  # as if it was round
    n = np.dstack([-gx * 3.2, -gy * 3.2, np.full_like(on, 0.55)])
    k = n / np.linalg.norm(n, axis=2, keepdims=True) @ (L / np.linalg.norm(L))
    own = lin(a[..., :3])
    c = own * A(band)[np.where(k > 0.62, 2, np.where(k > 0.22, 1, 0))]
    h, w = on.shape
    next_to = lambda dy, dx: np.roll(np.roll(on, dy, 0), dx, 1)
    top, right, left = [(on > 0) & (next_to(*d) < 1) for d in ((1, 0), (0, -1), (0, 1))]
    fade, across = np.clip((0.90 - np.arange(h)[:, None] / h) / 0.35, 0.25, 1), np.arange(w)[None] / w
    if side == 0:  # straight from behind
        r, q = np.maximum(top * 0.85, (right | left) * 0.55) * fade, top * 0.0
    else:
        near, far = (right, left) if side > 0 else (left, right)
        across = across if side > 0 else 1 - across
        r = np.maximum(top * (0.25 + 0.55 * (across > 0.45)), near * 0.75) * fade
        q = np.maximum(far * 0.55, top * 0.4 * (across <= 0.45)) * fade
    c = c * (1 - 0.35 * (r * min(1, strong))[..., None]) + (0.25 + 0.75 * own) * A(rim) * r[..., None] * 0.66 * strong
    c = c + (0.2 + 0.8 * own) * A(cool) * q[..., None] * cool_strong
    line = (on < 1) & ((next_to(1, 0) + next_to(-1, 0) + next_to(0, 1) + next_to(0, -1)) > 0)
    o = np.zeros(a.shape, np.float32)
    o[..., :3] = np.where(on[..., None] > 0, srgb(np.clip(c, 0, 1)), A((0.07, 0.05, 0.11)))
    o[..., 3] = np.where(on > 0, 1.0, line)
    return o


def shadow(
    shape, on, x0, feet, high, s
):  # on the ground, in the sprite's own squares. As something dark over the ground's colour
    slope, long, strong = s["shadow"]
    M, on = np.zeros(shape, np.float32), on.copy()
    h = len(on)
    for j in range(1, 4):  # no gap between the feet
        k = np.nonzero(on[h - j])[0]
        if len(k):
            on[h - j, k.min() : k.max() + 1] = True
    for y in range(min(int(np.ceil(high * long)) + 1, shape[0] - feet + 1)):
        for j in range(int(max(0, (y - 0.6) / long)), int(min(h - 1, (y + 0.6) / long)) + 1):
            for i in np.nonzero(on[h - 1 - j])[0]:
                x = int(round(x0 + i + slope * j))
                if 0 <= x < shape[1]:
                    M[feet - 1 + y, x] = max(M[feet - 1 + y, x], 1 - 0.55 * j / high)
    k = strong * M
    a = 1 - (1 - k) ** 0.4545
    dark = np.stack([(1 - f * k) ** 0.4545 for f in (1.0, 0.92, 0.78)], -1) - (1 - a[..., None])
    c = np.clip(A(s["ground"], np.float32) / 255 * dark / np.maximum(a[..., None], 1e-4), 0, 1)
    return np.dstack([np.where(a[..., None] > 0, c, 0), a]).astype(np.float32)


def over(c, a, x, y):  # a over c, both with straight alpha
    y0, x0 = max(0, -y), max(0, -x)
    s = c[max(0, y) : y + a.shape[0], max(0, x) : x + a.shape[1]]
    a = a[y0 : y0 + s.shape[0], x0 : x0 + s.shape[1]]
    k = a[..., 3:]
    o = k + s[..., 3:] * (1 - k)
    s[..., :3] = np.where(o > 0, (a[..., :3] * k + s[..., :3] * s[..., 3:] * (1 - k)) / np.maximum(o, 1e-6), 0)
    s[..., 3:] = o


# ---- the sprites: pictures, and where the feet are in them
def hero(name):
    s = picture(SPRITES + name + ".png")
    return [s[90:105, 12 * k : 12 * k + 12] for k in (0, 1)], (6, 15)


def oni():  # looking right, to the front and left, with her hair
    s, hair = (Image.open(SPRITES + n + ".png").convert("RGBA") for n in ("oni", "oni_hair"))
    out = []
    for k in (0, 2, 1):
        c, body = Image.new("RGBA", (40, 26)), s.crop((12 * k, 90, 12 * k + 12, 105))
        if k == 2:  # no standing picture to the front: her head from another one
            body = s.crop((0, 90, 12, 105))
            body.paste(s.crop((192, 90, 204, 98)), (0, 0))
        c.alpha_composite(hair.crop((40 * (16 if k == 2 else k), 0, 40 * (16 if k == 2 else k) + 40, 26)))
        c.alpha_composite(body, (20, 7))
        out.append(np.asarray(c).astype(np.float32) / 255)
    return out, (26, 22)


# the Kitsune's shapes: size of a frame, its two standing pictures, line in fox/colors.png
SHAPES = dict(
    rat=(16, 15, (0, 1), 0),
    snake=(12, 11, (0, 1), 2),
    gnoll=(12, 15, (0, 1), 3),
    crab=(16, 16, (1, 2), 6),
    slime=(14, 12, (0, 1), 8),
)


def kitsune():
    s, tail = Image.open(SPRITES + "kitsune.png"), Image.open(SPRITES + "kitsune_tails.png").convert("RGBA")
    W, H, X, Y = 44, 34, 24, 28
    out = []
    for k in (0, 1):
        c = Image.new("RGBA", (W, H))
        c.alpha_composite(tail.crop((11, 1, 40, 25)), (X - 15, Y - 21))
        c.alpha_composite(s.convert("RGBA").crop((12 * k, 90, 12 * k + 12, 105)), (X - 6, Y - 15))
        out.append(c)
    colours = np.asarray(Image.open(SPRITES + "fox/colors.png").convert("RGBA"))
    for name, (w, h, frames, line) in SHAPES.items():
        s, t = (Image.open(SPRITES + n + name + ".png").convert("RGBA") for n in ("", "fox/"))
        columns, rows = s.width // w, s.height // h
        tw, th = t.width // columns, t.height // rows // 3
        for k in frames:  # like FoxSkin.java does it
            x, y = k % columns, k // columns
            body = np.asarray(s.crop((x * w, y * h, x * w + w, y * h + h)))
            tails = np.asarray(t.crop((x * tw, y * th, x * tw + tw, y * th + th)))
            both, index, on = np.zeros((th, tw, 4), np.uint8), tails[..., 0] >> 4, tails[..., 3] > 0
            both[th - h :, tw - w :] = body
            both[on] = np.where(index[on, None] == 15, 0, np.dstack([colours[line][index][..., :3], tails[..., 3]])[on])
            low = np.nonzero((body[..., 3] > 40).any(1))[0].max() + 1
            c = Image.new("RGBA", (W, H))
            c.alpha_composite(Image.fromarray(both), (X - w // 2 - (tw - w), Y - low - (th - h)))
            if name == "slime":  # it is see-through in the game
                c.paste(
                    Image.alpha_composite(Image.new("RGBA", (W, H), (26, 44, 34, 255)), c),
                    (0, 0),
                    c.getchannel("A").point(lambda a: 255 * (a > 40)),
                )
            out.append(c)
    return [np.asarray(c).astype(np.float32) / 255 for c in out], (X, Y)


def sheet(name):
    s = settings(name)
    how = dict(s["hero"])
    how["soft_"] = how.pop("soft")
    pictures, (cx, cy) = dict(oni=oni, kitsune=kitsune).get(name, lambda: hero(name))()
    if name in ("oni", "kitsune"):
        pad = 2 if name == "oni" else 0
        h, w = pictures[0].shape[0] + 2 * pad, pictures[0].shape[1] + 2 * pad
        x, y = cx + pad, cy + pad
    else:
        w, h, x, y = 80, 56, 40, 30
    rows = [[], []]
    for a in pictures:
        for strong in (0, 1):
            c = np.zeros((h, w, 4), np.float32)
            lit = light(a, **dict(how, strong=how["strong"] * strong))
            lit[..., :3] = np.where(lit[..., 3:] > 0, tone(lin(lit[..., :3]) * 1.05, s), 0)
            if not strong and s["shadow"]:
                c = shadow((h, w), a[:cy, :, 3] > 0.5, x - cx, y, 16 if name == "kitsune" else cy, s)
            if not strong and s["reflection"]:  # on the wet floor
                r = lit[::-1].copy()[2:]
                r[..., :3] *= A([0.70, 0.76, 0.86])
                rows_ = np.arange(len(r))
                r[..., 3] *= (np.linspace(1, 0.15, len(r)) * np.where(rows_ % 3 == 2, 0.35, 1) * s["reflection"])[
                    :, None
                ]
                over(c, r, x - cx - 2, y - 1)
            over(c, lit, x - cx - 2, y - cy - 2)
            rows[strong].append(c)
    if name not in ("oni", "kitsune"):  # no empty space around it
        v, u = np.nonzero(np.max([c[..., 3] for r in rows for c in r], 0) > 0.02)
        a, b, t, e = u.min() - 1, u.max() + 2, v.min() - 1, v.max() + 2
        rows = [[c[t:e, a:b] for c in r] for r in rows]
        w, h, x, y = b - a, e - t, x - a, y - t
    im = Image.fromarray((np.vstack([np.hstack(r) for r in rows]) * 255 + 0.5).astype(np.uint8))
    if name == "kitsune":
        both = Image.new("RGBA", (im.width, 3 * h))
        both.paste(im, (0, 0))
        both.paste(puff(w, h), (0, 2 * h))
        im = both
    im.save(OUT + name + "/hero.png", optimize=True)
    print("    %s: %d x %d, feet at %d %d" % (name, w, h, x, y))


def puff(W, H, X=20.0, Y=19.5, floor=29, frames=7):
    """Third row: little clouds that pop up around her when she changes, drift apart and shrink. Whole pixels, no brighter than the stones in the sun"""
    r = np.random.default_rng(5)
    colours = [[int(c[i : i + 2], 16) for i in (0, 2, 4)] for c in ("56695a", "8c9d88", "aebba0", "c9d0b6", "dcdfc8")]
    clouds = []  # x, y, size, speed, how late, in the outer ring
    for k in range(9):
        a = (k + r.uniform(-0.25, 0.25)) / 9 * 6.283
        clouds.append(
            (math.cos(a) * 8.2, math.sin(a) * 5.8, r.uniform(3.6, 5.0), r.uniform(0.85, 1.2), r.uniform(0, 1), 1)
        )
    inner = [(-6.5, 1.5, 5.0, 0.2), (5.0, -3.5, 4.8, 0.5), (0.0, -1.5, 5.2, 0.0), (4.5, 3.0, 5.0, 0.3)]
    inner += [(-1.5, 4.2, 4.8, 0.6), (-3, -3.5, 4.4, 0.8)]
    clouds += [(x, y, size, 0.35, late, 0) for x, y, size, late in inner]
    clouds.sort(key=lambda b: (-b[5], b[1]))
    o = np.zeros((H, W * frames, 4), np.uint8)
    yy, xx = np.mgrid[0:H, 0:W] + 0.5
    for f in range(frames):
        k, out = np.zeros((H, W), int), o[:, f * W : f * W + W]
        for x, y, size, speed, late, ring in clouds:
            t = f - 0.8 * late * (f < 2)
            apart = np.interp(t, range(7), [0.55, 0.85, 1.02, 1.2, 1.34, 1.44, 1.5]) - 1
            if ring:
                size *= np.interp(t, [-0.8, 0, 1, 2, 3, 4, 5, 6], [0.2, 0.60, 0.94, 0.92, 0.66, 0.46, 0.30, 0.18])
            else:
                size *= np.interp(t, [-0.8, 0, 1, 2, 2.7, 3.4], [0.3, 0.72, 1.0, 0.90, 0.42, 0.0])
            cx, cy = X + x * (1 + apart * speed), Y + y * (1 + apart * speed) - 0.5 * f
            if size < 0.75 or f > 3 and abs(cx - X - 1) < 9 and cy > Y - 6.5:  # nothing stays in front of the face
                continue
            nx, ny = (xx - cx) / size, (yy - cy) / size
            d = nx * nx + ny * ny
            lit = 0.40 * nx - 0.72 * ny + 0.56 * np.sqrt(np.clip(1 - d, 0, 1))
            k = np.where((d < 1) & (yy < floor), np.select([lit > 0.90, lit > 0.50, lit > 0.02], [4, 3, 2], 1), k)
        on = k > 0
        p = np.pad(on, 1)
        line = ~on & (p[2:, 1:-1] | p[:-2, 1:-1] | p[1:-1, 2:] | p[1:-1, :-2]) & (yy < floor)
        for t in range(1, 5):
            out[k == t] = (*colours[t], 255)
        if f < 5:
            out[line] = (*colours[0], 255 if f < 4 else 150)
    return Image.fromarray(o)


def air(name):
    y, x = np.mgrid[0:32, 0:32]
    r = np.hypot(x - 15.5, y - 15.5) / 14
    disc = np.clip((1 - r) * 5, 0, 1) * (0.55 + 0.45 * np.clip(r, 0, 1) ** 3)
    o = np.zeros((128, 256, 4), np.float32)
    for j, (kind, colour) in enumerate(settings(name)["air"]):
        on, half = np.ones((32, 32), np.float32), np.ones((32, 32), np.float32)
        if kind in ("leaf", "petal"):  # not square, and one side darker
            on = 1.0 - ((x < 16) & (y >= 16)) if kind == "leaf" else 1.0 * (y < 16)
            half = np.where(x >= 16, 0.74, 1.0)
        thick = dict(dust=0.75, leaf=1.12, petal=1.1).get(kind, 1.0)
        faint = dict(dust=0.8, leaf=0.8).get(kind, 1.0)
        for i in range(4):
            soft_, sharp = (o[j * 32 : j * 32 + 32, k * 32 : k * 32 + 32] for k in (i, 4 + i))
            soft_[..., :3], soft_[..., 3] = colour, disc * (0.08 + 0.08 * i) * faint
            sharp[..., :3] = np.clip(A(colour) * half[..., None], 0, 1)
            sharp[..., 3] = on * np.minimum(1, (0.2, 0.4, 0.6, 0.8)[i] * thick)
    Image.fromarray((o * 255 + 0.5).astype(np.uint8)).save(OUT + name + "/air.png", optimize=True)


def make(name):
    if name != "entrance":
        sheet(name)
    air(name)
