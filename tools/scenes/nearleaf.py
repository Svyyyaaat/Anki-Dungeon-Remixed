# bunches of leaves and vines drawn with fewer pixels (h_cr_*, h_vine*)
import os, math, numpy as np
from PIL import Image
import tex_ground, tex_leaves

from paths import TEX

DONE = {}


def crown(
    n, W, H, seed, ramp
):  # round puffs of leaves on each other, lit from the upper right, with dark gaps between them
    r = np.random.default_rng(seed)
    a = np.zeros((H, W, 4), np.uint8)
    hx = tex_ground.hx4
    m = max(11, int(round(W * H / 34)))
    P = []
    for k in range(m * 30):
        t = r.uniform(0, 2 * math.pi)
        q = r.random() ** 0.5
        R = r.uniform(0.085, 0.15) * H + 1.7
        ry = R * 0.74
        x = W / 2 + math.cos(t) * q * (W / 2 - R * 0.75)
        y = H / 2 + math.sin(t) * q * (H / 2 - ry * 0.75)
        if all(math.hypot(x - c[0], (y - c[1]) * 1.25) > 0.50 * max(R, c[2]) for c in P):
            P.append((x, y, R, ry))
        if len(P) >= m:
            break
    P.sort(key=lambda c: c[1] * 0.8 + r.normal(0, 1.0))  # the lower ones in front
    for x, y, R, ry in P:
        b = 0.15 + 0.34 * (1 - y / H) + 0.12 * (x / W - 0.5) * 2 + r.normal(0, 0.05)
        for j in range(int(y - ry) - 1, int(y + ry) + 3):
            for i in range(int(x - R) - 1, int(x + R) + 3):
                if not (0 <= i < W and 0 <= j < H):
                    continue
                u, v = (i + 0.5 - x) / R, (j + 0.5 - y) / ry
                d = u * u + v * v
                if d + r.uniform(-0.34, 0.24) > 1:
                    continue
                s = b + 0.34 * (u * 0.55 - v * 0.85) - (0.16 if d > 0.62 and v > 0.25 else 0) + r.normal(0, 0.085)
                a[j, i] = hx(ramp[int(np.clip(s * 6, 0, 5))])
    Image.fromarray(a).save(TEX + n + ".png")


def vine(n, w, h, i, c):
    r = np.random.default_rng(5 + i)
    a = np.zeros((h, w, 4), np.uint8)
    Q = tex_leaves.RAMP[c]
    hx = tex_ground.hx4
    for y in range(h):
        x = int(w / 2 + 1.1 * math.sin(y * 0.26 + i))
        a[y, min(w - 1, x)] = hx(Q[1])
        if y % 3 == i % 3 and y < h - 1:
            sg = 1 if (y // 3) % 2 else -1
            for q in range(int(r.integers(1, 3))):
                a[min(h - 1, y + q // 2), int(np.clip(x + sg * (q + 1), 0, w - 1))] = hx(Q[int(r.integers(2, 5))])
    Image.fromarray(a).save(TEX + n + ".png")


def make(n, K):  # K: how many of its pixels are left, along one side
    w, h = Image.open(TEX + n + ".png").size
    W = int(round(w * K))
    W = max(5, W) if "vine" in n else int(round(W / 3)) * 3
    H = max(4, int(round(h * (K if "vine" in n else W / w))))
    m = "n_%s_%d_%d" % (n, W, H)
    if m not in DONE:
        t = m + "_t%d" % os.getpid()
        if "vine" in n:
            i = int(n[-1])
            vine(t, W, H, i, "ggr"[i])
        else:
            crown(t, W, H, ord(n[-1]) + W, tex_leaves.RAMP[n[-1]])
        os.replace(TEX + t + ".png", TEX + m + ".png")
        DONE[m] = 1
    return m, W / w
