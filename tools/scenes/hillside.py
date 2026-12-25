# what only the Kitsune's hill needs: bushes built of boxes, wisps of fog between the statues, and the sky behind the leaves
import json
import cv2
import numpy as np
from light import VIEW, clouds, soft, tone
from paths import RENDER
from settings import FOG


def behind(whole, rest, same, z_all, z, tall):
    """The still place: like the whole one where nothing moves, and without bright sky where a plant was"""
    H, W = z.shape
    n, s = (23, 3.0) if tall else (13, 1.7)
    near = soft(cv2.erode(same.astype(np.uint8), np.ones((n, n))).astype(np.float32), s)
    same = np.where(z < 17.5, near, same.astype(np.float32))[..., None]
    x = whole * same + rest * (1 - same)
    gone = (z - z_all) > 0.05
    x = np.where((gone & (z_all >= 22))[..., None], whole, x)  # the last row of trees is part of the picture
    hole = gone & (z_all < 22) & (z >= 40)  # the sky behind a bush: gets the colour of the trees around it
    w, o, todo = ((z_all >= 22) & ~hole).astype(np.float32), x.copy(), hole.copy()
    for s in (6, 18, 60, 200):
        k = soft(w, s)
        q = soft(whole * w[..., None], s) / np.maximum(k, 1e-5)[..., None]
        m = todo & (k > 0.04)
        o[m] = q[m]
        todo &= ~m
    # no brighter rim around it
    rim = (o.mean(2) - whole.mean(2) > 0.025) & ~cv2.erode(hole.astype(np.uint8), np.ones((5, 5))).astype(bool)
    rows, columns = np.arange(H)[:, None], np.arange(W)
    rim &= (z_all >= 16) & (rows < H * (0.36 if tall else 0.42))
    if tall:
        rim &= (rows > H * 0.17) & (np.abs(columns - W * 0.5) < W * 0.36)
    rim = cv2.dilate(rim.astype(np.uint8), np.ones((3, 3))) > 0
    return np.where((rim & (z_all >= 16) & (whole.mean(2) < o.mean(2)))[..., None], whole, o).astype(np.float32)


def depth(
    place, cover, patch, far
):  # how far away each square of a bush really is, and around it like the nearest ones
    a, b, c, e = patch
    if "z" not in place._things:
        z = np.load(place.file("moving", "large"))["z"]
        place._things["z"] = place.fit(z)
    z = np.where(cover > 0.5, place._things["z"][c:e, a:b], 0.0).astype(np.float32)
    z = np.where(z > 0, z, cv2.dilate(z, np.ones((25, 25))))
    return np.where(z > 0, z, far)


def order(parts, y):
    """y of everything in the still picture, so that a statue is in front of a bush or behind it as a whole"""
    H, W, place = parts.H, parts.W, parts.place
    ids = place.fit(place.things("still")).round().astype(np.int64)
    figures = json.load(open(place.file("still", "cold", ".json")))["figures"]
    f0, n, at = np.array(sorted((d["f0"], d["n"], d["y"]) for d in figures)).T
    i = np.maximum(np.searchsorted(f0, ids, side="right") - 1, 0)
    y = np.where((ids >= f0[i]) & (ids < f0[i] + n[i]), at[i], np.broadcast_to(y, ids.shape))
    bushes = []
    for p in parts.things:
        if "depth" in p:
            a, b, c, e = p["patch"]
            g = 10
            on = cv2.dilate(np.pad(p["on"], g).astype(np.uint8), np.ones((2 * g + 1,) * 2)) > 0
            a0, b0, c0, e0 = max(0, a - g), min(W, b + g), max(0, c - g), min(H, e + g)
            cut = slice(c0 - c + g, e0 - c + g), slice(a0 - a + g, b0 - a + g)
            z = np.pad(p["depth"], g, mode="edge")
            bushes.append((p["y"], (slice(c0, e0), slice(a0, b0)), on[cut], z[cut]))
    for at, s, on, z in bushes:  # what is behind it is drawn before it
        y[s] = np.where(on & (z < parts.z[s] - 0.03), np.maximum(y[s], at + 0.03), y[s])
    for at, s, on, z in bushes:  # and what is in front of it after it
        y[s] = np.where(on & (z > parts.z[s] + 0.03), np.minimum(y[s], at - 0.03), y[s])
    return y


# ---- wisps of fog that drift between the rows: y, x, width, height over the moss, height, how thick
WISPS = [
    (0.9, 1.5, 3.2, 0.22, 0.42, 0.30),
    (2.7, -1.4, 3.6, 0.30, 0.55, 0.36),
    (4.6, 1.2, 4.4, 0.30, 0.65, 0.40),
    (7.2, -1.0, 5.2, 0.35, 0.75, 0.42),
    (10.2, 1.6, 6.0, 0.40, 0.9, 0.30),
]
WIDE = [
    (1.6, -6.2, 3.4, 0.26, 0.5, 0.30),
    (2.4, 6.6, 3.6, 0.28, 0.5, 0.32),
    (5.4, -7.6, 4.6, 0.32, 0.7, 0.38),
    (6.0, 8.2, 4.8, 0.32, 0.7, 0.38),
    (9.0, -8.6, 5.6, 0.38, 0.8, 0.34),
    (9.6, 9.6, 5.6, 0.38, 0.8, 0.34),
]


def wisps(parts):
    place, H, W = parts.place, parts.H, parts.W
    ground = np.load(RENDER + "ground.npz")["T"]
    size = 8 if place.tall else 5  # of a square of fog, in points of the picture
    for k, (y, x, w, up, h, thick) in enumerate(WISPS if place.tall else WISPS + WIDE):
        z = float(ground[int((y + 8) * 8), int((x + 26) * 8)]) + up
        u0, v0, _ = place.project(x - w / 2, y, z + h)
        u1, v1, far = place.project(x + w / 2, y, z)
        a, b, c, e = [int(round(q)) for q in (place.column(u0), place.column(u1), v0 * H, v1 * H)]
        nw, nh = max(8, round((b - a) / size)), max(4, round((e - c) / size))
        b, e = a + nw * size, c + nh * size
        j, i = np.mgrid[0:nh, 0:nw].astype(np.float32)
        X, Y = (i + 0.5) / nw * 2 - 1, (j + 0.5) / nh * 2 - 1
        n = clouds(i * w / nw + k * 7.7, j * h / nh, 300 + k, 1.5, 0.42)
        alpha = (
            thick
            * np.clip(1 - X * X, 0, 1) ** 1.1
            * np.clip(1 - np.abs(Y) ** 2.2, 0, 1)
            * np.clip((n - 0.30) / 0.38, 0, 1)
        )
        alpha[alpha < 0.012] = 0
        colour = tone(np.array([[FOG[min(9, k + 2)][3]]], np.float32) * 1.45, place.s)[0, 0]
        colour = colour * float(place.vignette[int(np.clip((c + e) / 2, 0, H - 1)), W // 2, 0])
        tile = np.zeros((nh + 2, nw + 2, 4), np.uint8)
        tile[..., :3] = (colour * 255).round()
        tile[1:-1, 1:-1, 3] = (alpha * 255).round()
        on = np.repeat(np.repeat(alpha, size, 0), size, 1) > 0.03
        p = dict(name="fog", kind="fog", patch=(a, b, c, e), x=x, y=y, z=z, far=far, q=1 / 16.0, w=b - a, h=e - c, n=0)
        parts.things.append(dict(p, reach=0.0, on=on, tile=tile, size=size, phase=k * 2.1 + 0.4))


def wisp_quad(parts, p):  # corners, size of a square, softness, phase, speed
    a, b, c, e = p["patch"]
    how = 1 / p["far"] - 1 / 8.961, 0.8 / (p["far"] * VIEW), 0.05 / (p["far"] * VIEW)
    corners = [(*parts.spot(x, y), *how) for x, y in ((a, c), (b, c), (b, e), (a, e))]
    return corners, p["size"] / parts.H, 1.0, p["phase"], 1
