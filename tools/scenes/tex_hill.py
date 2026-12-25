# pictures for the Kitsune's hill: leaves in deep greens, small plants, misty light behind the trees, her standing sprite
import tex_leaves
from tex_leaves import *

GREENS = dict(
    d=["#0c1716", "#142523", "#1d3630", "#2a4b3c", "#3d6446", "#5a8452"],
    e=["#0f1a12", "#1b2e1a", "#2b4624", "#42632e", "#61833b", "#8aa64c"],
    m=["#4a6f58", "#5b8265", "#6e9672", "#84aa80", "#9cbd90", "#b5cfa3"],
    l=["#1b2a14", "#2f461c", "#4a6726", "#6c8a33", "#97af48", "#c2cf6c"],
)
tex_leaves.RAMP.update(GREENS)


def tuft(n, w, h, seed, k, cols):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    for b in range(k):
        x = w / 2 + r.normal(0, w * 0.15)
        l = h * r.uniform(0.4, 0.98)
        d = (x - w / 2) / w * 2.2 + r.normal(0, 0.35)
        c = cols[int(r.integers(1, len(cols)))]
        for j in range(int(l)):
            t = j / l
            X = int(round(x + d * w * 0.40 * t**1.7))
            Y = h - 1 - j + (int((t - 0.8) * l * 0.9) if t > 0.8 else 0)
            0 <= X < w and 0 <= Y < h and a.__setitem__((Y, X), hx4(cols[0] if t < 0.25 else c))
    Image.fromarray(a).save(TEX + n + ".png")


def fern(n, w, h, seed, cols):  # a few bent fronds with little leaves on both sides
    a = np.zeros((h, w, 4), np.uint8)
    m = 5
    for f in range(m):
        s = (f - (m - 1) / 2) / ((m - 1) / 2)
        L = h * (1.05 - 0.22 * abs(s))
        c = int(1 + (f * 7) % 3)
        for j in range(int(L)):
            t = j / L
            x = w / 2 + s * w * 0.50 * t**1.25
            y = h - 1 - (L * 0.92 * t - L * 0.42 * abs(s) * t * t * 1.35)
            lw = int(round((1 - t) * 3.0 * min(1, t * 5) + 0.4)) if j % 2 == 0 else 0
            for q in range(-lw, lw + 1):
                X, Y = int(round(x + q * 0.9)), int(round(y + abs(q) * 0.55))
                0 <= X < w and 0 <= Y < h and a.__setitem__(
                    (Y, X), hx4(cols[min(len(cols) - 1, c + (q < 0) - (abs(q) == lw) * 1 + (t > 0.6))])
                )
    Image.fromarray(a).save(TEX + n + ".png")


def make():
    for c, Q in GREENS.items():
        leafy("h_sh_%s0" % c, 34, 24, ord(c), Q)
        leafy("h_sh_%s1" % c, 48, 30, ord(c) + 5, Q)
        leafy("h_cr_%s" % c, 72, 44, ord(c) + 9, Q, False)
    G = ["#1d2916", "#30411f", "#48602a", "#667d3a", "#879a4c"]
    for i, (w, h, k) in enumerate(((12, 8, 9), (16, 11, 13), (9, 6, 7))):
        tuft("k_tuft%d" % i, w, h, 40 + i, k, G)
    fern("k_fern0", 26, 16, 1, G)
    fern("k_fern1", 34, 21, 2, G)
    fern("k_fern2", 18, 12, 3, G)
    small("k_sprout", [".gG.", "gGLg", ".gg.", "..d.", "..d."], {"g": G[2], "G": G[3], "L": G[4], "d": G[0]})
    r = np.random.default_rng(7)
    for i, h in enumerate((40, 54)):  # hanging roots and vines
        a = np.zeros((h, 9, 4), np.uint8)
        for y in range(h):
            x = int(4 + 1.3 * math.sin(y * 0.17 + i))
            a[y, x] = hx4("#1b2a14")
            y % 3 == i and [
                a.__setitem__(
                    (min(h - 1, y + q // 2), int(np.clip(x + (1 if (y // 3) % 2 else -1) * (q + 1), 0, 8))),
                    hx4(GREENS["e"][int(r.integers(1, 5))]),
                )
                for q in range(int(r.integers(1, 4)))
            ]
        Image.fromarray(a).save(TEX + "k_vine%d.png" % i)
    # light between the trees, in few steps
    W, H = 200, 130
    y, x = np.mgrid[0:H, 0:W]
    d = ((x - W * 0.52) / (W * 0.30)) ** 2 + ((y - H * 0.52) / (H * 0.40)) ** 2
    v = 1.0 - d * 0.55 + (tn(r, W, H, 12, 9, 2) - 0.5) * 0.9 + (tn(r, W, H, 46, 32, 2) - 0.5) * 1.15
    C_ = ["#16302a", "#25483a", "#3c674c", "#5d8a60", "#86ad76", "#b2cc90", "#d6e4ae", "#eaf0ca"]
    a = np.zeros((H, W, 4), np.uint8)
    for j in range(H):
        for i in range(W):
            a[j, i] = hx4(C_[int(np.clip(v[j, i] * 7.2, 0, 7))])
    Image.fromarray(a).save(TEX + "k_sky.png")
    P = [
        "#2c302b",
        "#434840",
        "#5b6055",
        "#757a6b",
        "#90947f",
        "#b0b49a",
        "#1a1d19",
        "#141612",
        "#212c1a",
        "#32421f",
        "#475a28",
        "#607435",
        "#7d8e46",
        "#9da65c",
        "#75562e",
        "#75562e",
    ]
    a = np.zeros((1, 16, 4), np.uint8)
    a[0] = [hx4(c) for c in P]
    Image.fromarray(a).save(TEX + "k_pal.png")
    P2 = [
        "#212c1a",
        "#32421f",
        "#475a28",
        "#607435",
        "#7d8e46",
        "#9da65c",
        "#1a2a1b",
        "#263f22",
        "#38592c",
        "#4e7338",
        "#6b8e45",
        "#8fae58",
        "#0f1a12",
        "#1b2e1a",
        "#2b4624",
        "#42632e",
        "#61833b",
        "#8aa64c",
        "#1b2a14",
        "#2f461c",
        "#4a6726",
        "#6c8a33",
        "#97af48",
        "#c2cf6c",
        "#434840",
        "#5b6055",
        "#757a6b",
        "#90947f",
        "#1d1a14",
        "#2e281c",
        "#75562e",
        "#8a6a38",
    ]
    a = np.zeros((1, 32, 4), np.uint8)
    a[0] = [hx4(c) for c in P2]
    Image.fromarray(a).save(TEX + "k_pal2.png")
    B_ = ["#1a2c1a", "#2a4724", "#406430", "#5d833c", "#87a94e"]
    tuft("k_blade0", 14, 10, 51, 14, B_)
    tuft("k_blade1", 19, 14, 52, 20, B_)
    tuft("k_blade2", 10, 7, 53, 10, B_)
    fern("k_fern3", 30, 18, 4, B_)
    fern("k_fern4", 22, 14, 5, B_)
    F_ = dict(w="#e6e8d2", y="#d8bc5c", g="#38633a", G="#558747", c="#b98a5e", C="#dcb98a", s="#cfc6aa", d="#8a6242")
    small("k_flow0", [".w.w.", "wywyw", ".w.w.", ".g.g.", "..Gg."], F_)
    small("k_flow1", [".w...", "wyw..", ".w.w.", ".gwyw", ".g.w.", "..Gg."], F_)
    small("k_shr0", [".CC..", "CCcc.", ".ss..", ".ssCc", ".s.s."], F_)
    small("k_shr1", ["..CCc.", ".CCccd", "...s..", "Cc.s..", ".s.s.."], F_)
