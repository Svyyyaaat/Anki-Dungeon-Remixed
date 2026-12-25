# third round: leafy bushes and crowns in several colours, flowers, vines, livelier ground
from tex_plants import *

RAMP = dict(
    g=["#1e1f14", "#30331c", "#474a24", "#63632e", "#85803e", "#a89c54"],
    r=["#2a0f12", "#4f1a1a", "#7c2a20", "#a84028", "#cf6236", "#ee9050"],
    y=["#3a1d0e", "#6a3614", "#a05a1e", "#cc8230", "#e8a848", "#f8cc7c"],
    o=["#34140e", "#632510", "#98401a", "#c66426", "#e88c3c", "#f8b868"],
)


def leafy(
    n, w, h, seed, ramp, dome=True, K=None
):  # made of many small bunches of leaves, lit from the upper right. K: how much smaller than usual, 0..1
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    B = []
    k = int(w * h / 9 / max(0.28, K**1.6)) if K else int(w * h / 11)
    for _ in range(k * 4):
        x, y = r.uniform(2, w - 3), r.uniform(1, h - 2)
        u = (x - w / 2) / (w / 2)
        v = (h - y) / h if dome else abs(y - h / 2) / (h / 2)
        if (u * u + v * v * (1.02 if dome else 1)) ** 0.5 < 0.90 + 0.10 * math.sin(5 * math.atan2(v, u) + seed):
            B.append((x, y))
        if len(B) >= k:
            break
    B.sort(key=lambda b: b[1] + r.normal(0, 2.5))
    for x, y in B:
        if K:
            rx, ry = r.uniform(1.7, 3.4) * max(0.48, K**0.85), r.uniform(1.6, 2.8) * max(0.52, K**0.8)
        else:
            rx, ry = r.uniform(2.0, 3.9), r.uniform(1.6, 2.7)
        g = 1 - y / h
        base = 0.13 + 0.50 * g + 0.16 * (x / w - 0.5) * 2 + r.normal(0, 0.07)
        for j in range(int(y - ry) - 1, int(y + ry) + 2):
            for i in range(int(x - rx) - 1, int(x + rx) + 2):
                if not (0 <= i < w and 0 <= j < h):
                    continue
                q = ((i - x) / rx) ** 2 + ((j - y) / ry) ** 2 + r.uniform(-0.25, 0.25)
                if q < 1:
                    s = base + 0.20 * ((i - x) / rx * 0.5 - (j - y) / ry) - (0.16 if (j - y) / ry > 0.45 else 0)
                    a[j, i] = hx4(ramp[int(np.clip(s * 6 + r.normal(0, 0.25), 0, 5))])
    Image.fromarray(a).save(TEX + n + ".png")


def make():
    for c, R in RAMP.items():
        leafy("h_sh_%s0" % c, 34, 24, ord(c), R)
        leafy("h_sh_%s1" % c, 48, 30, ord(c) + 5, R)
        leafy("h_cr_%s" % c, 72, 44, ord(c) + 9, R, False)
    small(
        "h_flp",
        ["..p..", ".pPp.", ".PpP.", "pPpPp", ".PpP.", "..g..", ".gg..", "..gg.", "..g.."],
        {"p": "#e07ab0", "P": "#f6b4d2", "g": "#4b7a3c"},
    )
    small(
        "h_flw",
        [".w.w.", "wwyww", ".www.", "..g..", ".gg..", "..g.."],
        {"w": "#fff2e0", "y": "#f2b632", "g": "#4b7a3c"},
    )
    small(
        "h_flb",
        [".b.b.", "bBbBb", ".b.b.", "..gb.", ".bg..", "..g..", "..gg."],
        {"b": "#6f7ae0", "B": "#a6b0ff", "g": "#3f6d3c"},
    )
    r = np.random.default_rng(5)
    for i, (w, h, c) in enumerate(((9, 46, "g"), (11, 60, "g"), (9, 38, "r"))):
        a = np.zeros((h, w, 4), np.uint8)
        R = RAMP[c]
        for y in range(h):
            x = int(w / 2 + 1.4 * math.sin(y * 0.18 + i))
            a[y, x] = hx4(R[1])
            if y % 3 == i % 3 and y < h - 1:
                s = 1 if (y // 3) % 2 else -1
                [
                    a.__setitem__(
                        (min(h - 1, y + q // 2), int(np.clip(x + s * (q + 1), 0, w - 1))), hx4(R[int(r.integers(2, 5))])
                    )
                    for q in range(int(r.integers(1, 4)))
                ]
        Image.fromarray(a).save(TEX + "h_vine%d.png" % i)
    leaves(
        "h_litter2",
        ["#33251a", "#48321f", "#5f4427", "#765530"],
        ["#a85526", "#b8702e", "#8a301d", "#c07c36", "#742720", "#b05e2a"],
        7,
        k=1900,
    )
    a = np.asarray(Image.open(TEX + "h_litter2.png")).astype(np.float32)[..., :3]
    m = tn(r, 128, 128, 7, 7, 3) > 0.68
    q = tn(r, 128, 128, 30, 30, 2)
    a[m] = pal(np.clip(q[m], 0, 0.999), ["#30331c", "#474a24", "#5e5f2c", "#7a7638"])
    k = r.random((128, 128)) > 0.955
    a[k & m] = hx("#e0a040")
    save("h_litter2", a)
