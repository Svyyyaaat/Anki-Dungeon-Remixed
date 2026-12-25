# pictures for the other heroes' places, 16 pixels = 1 unit
from tex_house import *
import math
from tex_snow import grass, small

hx4 = lambda s: tuple(int(s[i : i + 2], 16) for i in (1, 3, 5)) + (255,)
A = "/home/user/Anki-Dungeon-Remixed/core/src/main/assets/sprites/"


def streak(n, cols, seed, w=64, h=128, cx=14, cy=3, crack=0.10):  # bark: long upright streaks
    r = np.random.default_rng(seed)
    v = 0.7 * tn(r, w, h, cx, cy, 3) + 0.3 * tn(r, w, h, 30, 6, 2)
    a = pal(np.clip((v - 0.5) * 1.35 + 0.5, 0, 0.999), cols)
    d = tn(r, w, h, 18, 4, 2)
    a[d < np.quantile(d, crack)] = hx(cols[0]) * 0.55
    return save(n, a)


def leaves(n, base, leaf, seed, k=1500, w=128, h=128):  # ground full of fallen leaves
    r = np.random.default_rng(seed)
    v = 0.7 * tn(r, w, h, 8, 8, 3) + 0.3 * r.random((h, w))
    a = pal(np.clip((v - 0.5) * 1.3 + 0.5, 0, 0.999), base)
    for _ in range(k):
        x, y, c = r.integers(w), r.integers(h), hx(leaf[int(r.integers(len(leaf)))])
        a[y, x] = c
        a[y, (x + 1) % w] = c * 0.9
        if r.random() < 0.5:
            a[(y + 1) % h, x] = c * 0.7
    return save(n, a)


def tiles(n, cols, seed, t=12, w=96, h=96, joint=0.4):  # square floor tiles
    r = np.random.default_rng(seed)
    v = 0.6 * tn(r, w, h, 10, 10, 3) + 0.4 * r.random((h, w))
    a = np.zeros((h, w, 3), np.float32)
    for j in range(h // t):
        for i in range(w // t):
            o = (r.random() - 0.5) * 0.55
            a[j * t : j * t + t, i * t : i * t + t] = pal(
                np.clip((v[j * t : j * t + t, i * t : i * t + t] - 0.5) * 0.6 + 0.5 + o, 0, 0.999), cols
            )
            a[j * t, i * t : i * t + t] *= 1.22
            a[j * t + t - 1, i * t : i * t + t] = hx(cols[0]) * joint
            a[j * t : j * t + t, i * t + t - 1] = hx(cols[0]) * joint
    return save(n, a)


def tuft(n, w, h, seed, stem, top, dens=0.75):  # low bush: dark below, coloured tips above
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    env = [
        h * (0.35 + 0.62 * math.sqrt(max(0, 1 - ((x - w / 2 + 0.5) / (w * 0.52)) ** 2))) * r.uniform(0.72, 1.0)
        for x in range(w)
    ]
    for x in range(w):
        e = int(env[x])
        for y in range(e):
            t = y / max(1, h)
            q = r.random()
            if y > e - 4 and q > 0.86:
                continue
            if t > 0.34 + 0.18 * math.sin(x * 1.3 + seed) and q < dens:
                c = top[int(np.clip((t - 0.3) / 0.7 * len(top) + r.normal(0, 0.7), 0, len(top) - 1))]
            else:
                c = stem[int(np.clip(t * 2 * len(stem) + r.normal(0, 0.6), 0, len(stem) - 1))]
            a[h - 1 - y, x] = hx4(c)
    Image.fromarray(a).save(TEX + n + ".png")


def cattail(n, w, h, seed, k=7, cols=("#5b4d38", "#7d6a4a", "#a08a62")):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    for b in range(k):
        x = w / 2 + r.normal(0, w * 0.2)
        l = int(h * r.uniform(0.6, 0.97))
        bend = (x - w / 2) / w * 1.2 + r.normal(0, 0.2)
        c = hx4(cols[int(r.integers(3))])
        for j in range(l):
            X = int(round(x + bend * w * 0.3 * (j / l) ** 2))
            Y = h - 1 - j
            if 0 <= X < w:
                a[Y, X] = c
                if l - 9 < j < l - 2 and b % 2 == 0 and X + 1 < w:
                    a[Y, X] = hx4("#3a2418")
                    a[Y, X + 1] = hx4("#55341f")
    Image.fromarray(a).save(TEX + n + ".png")


def rid(r, w, h, cx, cy, o=5):
    z = np.zeros((h, w))
    t = 0
    for k in range(o):
        z += 0.52**k * (1 - np.abs(2 * tn(r, w, h, cx * 2**k, cy * 2**k, 1) - 1)) ** 1.4
        t += 0.52**k
    return z / t


def mountain(
    n, W, H, peaks, seed, lit, dark, L=(-0.6, -0.5, 0.6), rock=None, rockat=0.6, cx=5
):  # a real height map, looked at from the front, few colours
    r = np.random.default_rng(seed)
    Dp = W // 2
    X, Y = np.meshgrid(np.arange(W), np.arange(Dp))
    env = np.zeros((Dp, W))
    for px, ph, pr in peaks:
        q = np.hypot(X - px * W, (Y - Dp * 0.55) * 1.15) / (pr * W)
        env = np.maximum(env, ph * H * np.clip(1 - q, 0, 1) ** 1.12)
    z = env * (0.50 + 0.66 * rid(r, W, Dp, cx, cx // 2 + 1))
    gy, gx = np.gradient(z * 1.0)
    nn = np.dstack([-gx, -gy, np.ones_like(z) * 0.42])
    nn /= np.linalg.norm(nn, axis=2, keepdims=True)
    l = nn @ (np.array(L) / np.linalg.norm(L))
    st = 1 - nn[..., 2]
    nz = tn(r, W, Dp, 40, 40, 2)
    a = np.zeros((H, W, 4), np.uint8)
    cur = np.zeros(W, int)
    q = np.clip(l * 0.5 + 0.5 + (nz - 0.5) * 0.14, 0, 0.999)
    PL = np.array([hx4(c) for c in lit])
    PD = np.array([hx4(c) for c in dark])
    PR = np.array([hx4(c) for c in (rock or dark)])
    for y in range(Dp):
        t = np.clip(z[y] * 1.0 + y * 0.02, 0, H - 1).astype(int)
        for x in np.nonzero(t > cur)[0]:
            v = q[y, x]
            isr = rock is not None and st[y, x] + (nz[y, x] - 0.5) * 0.5 > rockat
            P = PR if isr else (PL if v > 0.52 else PD)
            k = int(
                np.clip(
                    (v - 0.52) / 0.40 * len(PL) if (P is PL) else v / 0.52 * len(P) if P is PD else v * len(P),
                    0,
                    len(P) - 1,
                )
            )
            a[H - 1 - t[x] : H - cur[x], x] = P[k]
            cur[x] = t[x] + 1
    Image.fromarray(a).save(TEX + n + ".png")
    return a


def sky(n, cols, seed, cloud=0.0, ccol="#ffffff", W=480, H=200, cx=7, cy=5, lo=0.0, hi=1.0):
    r = np.random.default_rng(seed)
    v = (1 - np.arange(H)[:, None] / H) + 0.06 * (tn(r, W, H, 7, 5, 3) - 0.5) * 4 * 0.5
    v = np.clip((v - lo) / (hi - lo), 0, 0.999)
    P = np.stack([hx(c) for c in cols])
    a = P[(v * len(cols)).astype(int)]  # cols: from the horizon up
    if cloud:
        c = tn(r, W, H, cx, cy * 3, 4)
        m = np.clip((c - (1 - cloud)) / 0.16, 0, 1)
        m = np.round(m * 3) / 3
        a = a * (1 - m[..., None] * 0.75) + hx(ccol) * m[..., None] * 0.75
    return save(n, a)


def mist(n, w, h, seed, cols, al=0.6):
    r = np.random.default_rng(seed)
    v = tn(r, w, h, 6, 2, 4)
    y = np.arange(h)[:, None] / h
    x = np.arange(w)[None] / w
    m = (
        v
        + 0.55 * np.minimum(1, (1 - np.abs(2 * y - 1.1)) * 1.4)
        + 0.4 * np.minimum(1, (1 - np.abs(2 * x - 1)) * 2)
        - 0.95
    )
    b = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16.0
    b = np.tile(b, (h // 4 + 1, w // 4 + 1))[:h, :w]
    on = m > 0.10 + b * 0.16
    a = pal(np.clip((v - 0.3) * 1.5 + (1 - y) * 0.35 - 0.1, 0, 0.999), cols)
    save(n, a, on * 1.0)


def books(n, seed, w=128, h=96):
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 3), np.float32)
    a[:] = hx("#1b120d")
    C = ["#6b2a22", "#2f4a3a", "#7a5a2a", "#39355c", "#8a7a5a", "#4a2436", "#23424f"]
    for s in range(h // 16):
        y = s * 16
        a[y : y + 2] = hx("#5a3a22")
        a[y + 2] = hx("#2a1a10")
        x = 1
        while x < w - 3:
            bw, bh = int(r.integers(2, 5)), int(r.integers(8, 13))
            c = hx(C[int(r.integers(len(C)))])
            if r.random() < 0.10:
                x += bw
                continue
            a[y + 16 - bh : y + 16, x : x + bw] = c
            a[y + 16 - bh : y + 16, x] = c * 1.3
            a[y + 16 - bh : y + 16, min(w - 1, x + bw - 1)] = c * 0.6
            if r.random() < 0.5:
                a[y + 16 - bh + 2, x : x + bw] = hx("#c9a24a")
            x += bw
    return save(n, a)


def glass(n, W=144, H=144, seed=5):  # the church window: a sun with rays
    r = np.random.default_rng(seed)
    Y, X = np.mgrid[0:H, 0:W]
    cx, cy = W / 2, 46
    d = np.hypot(X - cx + 0.5, Y - cy + 0.5)
    an = np.arctan2(Y - cy + 0.5, X - cx + 0.5)
    ray = np.floor((an + np.pi) / (2 * np.pi) * 20 + 0.5).astype(int) % 20
    g = 8
    pane = (Y // g) * 97 + (X // g)
    pr = r.random(pane.max() + 1)[pane]
    A_ = ["#f7b48a", "#f9cf95", "#f2a58e", "#fbdcae"]
    B_ = ["#d94fcb", "#b34be0", "#ee78c0", "#c65ad8"]
    a = np.zeros((H, W, 3), np.float32)
    PA = np.stack([hx(c) for c in A_])
    PB = np.stack([hx(c) for c in B_])
    a[:] = PA[(pr * 4).astype(int)]
    o = (ray % 2 == 0) & (d > 26) & ((d + pr * 14) < 118)
    a[o] = PB[(pr * 4).astype(int)][o]
    a[(d <= 24)] = hx("#ffd977")
    a[(d <= 17)] = hx("#fff0b4")
    a[(d > 21) & (d <= 24)] = hx("#d08a35")
    a *= (0.86 + 0.22 * r.random(pane.max() + 1)[pane])[..., None]
    lead = (X % g == 0) | (Y % g == 0)
    a[lead & (d > 24)] *= 0.36
    a[(d > 24) & (d <= 25.5)] = hx("#5a2a2e")
    return save(n, a)


def shift(src, n, f):
    a = np.asarray(Image.open(TEX + src + ".png").convert("RGBA")).astype(np.float32)
    a[..., :3] = np.clip(f(a[..., :3]), 0, 255)
    Image.fromarray(a.astype(np.uint8)).save(TEX + n + ".png")


def cut(png, box, n):
    Image.open(A + png).convert("RGBA").crop(box).save(TEX + n + ".png")


def make():
    # warrior: frozen lake
    r = np.random.default_rng(2)
    v = 0.75 * tn(r, 128, 128, 4, 9, 3) + 0.25 * tn(r, 128, 128, 20, 20, 2)
    a = pal(np.clip((v - 0.5) * 1.3 + 0.5, 0, 0.999), ["#6d8799", "#7f98a9", "#93aab8", "#a8bcc7"])
    for _ in range(26):
        x, y = r.integers(128), r.integers(128)
        an = r.uniform(0, 6.28)
        for k in range(int(r.integers(12, 40))):
            an += r.normal(0, 0.25)
            x = (x + math.cos(an)) % 128
            y = (y + math.sin(an) * 0.6) % 128
            a[int(y), int(x)] = hx("#d3e0e8")
    save("h_ice", a)
    speck("h_rock", ["#59646f", "#6a7681", "#7d8a94", "#939fa8"], 4, cr=8)
    speck("h_moss", ["#56614f", "#69765f", "#7f8c74", "#99a58c"], 6, cr=5)
    for i, (w, h, k) in enumerate(((34, 40, 26), (28, 32, 18), (40, 52, 34))):
        grass("h_reed%d" % i, w, h, 50 + i, k, ["#6a5a44", "#8b7858", "#ab9872", "#cbbb96"], snow=True)
    cattail("h_cat0", 20, 56, 3)
    cattail("h_cat1", 16, 46, 4, 5)
    snowc = ["#aebfce", "#c4d2dd", "#dae4eb", "#eef3f6"]
    snowd = ["#5f7386", "#748899", "#8a9dad"]
    rk = ["#3e4a58", "#4f5c6a", "#65727f"]
    mountain(
        "h_mtw0",
        260,
        66,
        [(0.46, 1.0, 0.34), (0.74, 0.72, 0.30), (0.14, 0.66, 0.30), (0.96, 0.5, 0.2)],
        7,
        snowc,
        snowd,
        L=(0.8, -0.16, 0.34),
        rock=rk,
        rockat=0.74,
    )
    mountain(
        "h_mtw1",
        260,
        34,
        [(0.2, 0.9, 0.25), (0.55, 0.7, 0.24), (0.85, 1.0, 0.26)],
        9,
        ["#a3b5c4", "#b9c8d3", "#d0dce4"],
        ["#6b7f91", "#8094a4"],
        L=(0.8, -0.16, 0.34),
        rock=rk,
        rockat=0.66,
    )
    sky(
        "h_skyw",
        ["#e8c9a6", "#d6c0b0", "#b9b7bd", "#9aa9ba", "#7f95ac", "#6a839d", "#57718d"],
        3,
        0.42,
        "#e3e8ea",
        lo=0.30,
        hi=0.95,
    )
    # mage: wooden floor, books, fire
    planks("h_floor", ["#2a1a12", "#3a2418", "#4d3120", "#62402a"], 8, ph=8)
    books("h_books", 3)
    speck("h_dstone", ["#2b2730", "#37323c", "#453f4a", "#554e5a"], 5, cr=6)
    save(
        "h_fire",
        np.stack(
            [hx(c) for c in ("#5a0f0a", "#8e1c0c", "#c4350f", "#ee6414", "#ff9a26", "#ffc94a", "#ffeb96", "#fffbe0")]
        )[None].repeat(2, 0),
    )
    # rogue: sewer
    speck("h_block", ["#39435a", "#48546b", "#59677e", "#6c7a90"], 3, cr=9, contrast=1.35)
    speck("h_block2", ["#323b50", "#404b61", "#505d74", "#627087"], 13, cr=8, contrast=1.35)
    speck("h_wet", ["#2b3440", "#36414d", "#434f5b", "#525f6b"], 14, cr=9)
    speck("h_water", ["#121d26", "#172530", "#1e2f3b"], 15)
    # huntress: red forest
    streak("h_bark", ["#28100f", "#3c1917", "#542420", "#6f332a"], 3)
    leaves(
        "h_litter",
        ["#33251a", "#453220", "#5a4227", "#70542e"],
        ["#a8702e", "#c68a3a", "#8a3a22", "#d9a24c", "#6b2d1e"],
        5,
    )
    for i, (w, h) in enumerate(((44, 30), (34, 22), (56, 38))):
        tuft(
            "h_bush%d" % i,
            w,
            h,
            20 + i,
            ["#1c1712", "#2a2217", "#3b3019"],
            ["#4a3d1e", "#5f4d22", "#7a5f2a", "#94602c"],
        )
    for i in range(2):
        grass("h_fern%d" % i, 26, 20, 70 + i, 16, ["#3b3019", "#5f4d22", "#8a6a2c", "#b0803a"], snow=False)
    small(
        "h_shroom",
        [".ccc.", "cwccd", ".dsd.", "..s..", "..s.."],
        {"c": "#7fe6f2", "w": "#e8ffff", "d": "#3fa6c4", "s": "#9ab7b8"},
    )
    small("h_shroom1", [".cc.", "cwcd", ".s.."], {"c": "#7fe6f2", "w": "#e8ffff", "d": "#3fa6c4", "s": "#9ab7b8"})
    r = np.random.default_rng(6)
    a = np.zeros((60, 120, 4), np.uint8)  # leaves hanging into the picture
    for x in range(120):
        e = int((34 * (1 - x / 125) + 6 * math.sin(x * 0.21) + 4 * math.sin(x * 0.53 + 1)) * r.uniform(0.75, 1.05))
        for y in range(max(0, e)):
            if r.random() < 0.93 - 0.5 * (y / max(1, e)) ** 3:
                a[y, x] = hx4(
                    ("#1f0f0e", "#2a1510", "#3b1d13", "#54291a")[
                        int(np.clip(y / max(1, e) * 3 + r.normal(0, 0.6), 0, 3))
                    ]
                )
    Image.fromarray(a).save(TEX + "h_hang.png")
    sky("h_skyh", ["#ffe9bd", "#ffdcae", "#fdc79e", "#f7ab92", "#ea9088", "#d8787c"], 6, 0.0, lo=0.2, hi=0.9)
    cut("spirit_hawk.png", (0, 0, 15, 15), "h_hawk")
    # duelist: heather
    speck("h_gravel", ["#5c565b", "#716a6c", "#8a8280", "#a59b93"], 7, w=128, h=128, contrast=1.3)
    r = np.random.default_rng(8)
    g = np.asarray(Image.open(TEX + "h_gravel.png")).astype(np.float32)
    m = tn(r, 128, 128, 9, 9, 3) > 0.62
    g[m] = pal(r.random(m.sum()) * 0.99, ["#4d5230", "#626738", "#7c7c42"])
    save("h_gravel", g)
    speck("h_heath", ["#3a2c38", "#4b3843", "#5a4a3a", "#6b5a3e"], 9, w=128, h=128)
    for i, (w, h) in enumerate(((36, 22), (28, 17), (46, 28), (22, 13))):
        tuft(
            "h_hea%d" % i,
            w,
            h,
            40 + i,
            ["#2c2a22", "#3d3a28", "#4e4a2e"],
            ["#6a2f86", "#8a3fa8", "#aa55c6", "#cc7ade"],
            dens=0.86,
        )
    for i, (w, h, k) in enumerate(((26, 22, 18), (34, 28, 24))):
        grass("h_och%d" % i, w, h, 90 + i, k, ["#5f4a20", "#86682a", "#b08a38", "#d3b058"], snow=False)
    mountain(
        "h_mtd0",
        230,
        74,
        [(0.60, 1.0, 0.22), (0.78, 0.62, 0.22), (0.40, 0.45, 0.24), (0.1, 0.5, 0.24)],
        21,
        ["#c9553c", "#e8743f", "#f79a55", "#ffc684"],
        ["#54415f", "#66506e", "#7c627c"],
        L=(0.8, -0.16, 0.34),
        cx=6,
    )
    mountain(
        "h_mtd1",
        260,
        40,
        [(0.30, 1.0, 0.28), (0.62, 0.66, 0.26), (0.95, 0.9, 0.22)],
        23,
        ["#8a6a62", "#a17c6a", "#b99176"],
        ["#4a3d58", "#5a4b66", "#6c5b74"],
        L=(0.8, -0.16, 0.34),
        cx=6,
    )
    mountain(
        "h_mtd2",
        260,
        30,
        [(0.05, 1.0, 0.3), (0.42, 0.6, 0.2), (0.80, 1.0, 0.26)],
        25,
        ["#6b5a4e", "#7d6a54", "#8f7a5a"],
        ["#3d3448", "#4a3f52"],
        L=(0.8, -0.16, 0.34),
        cx=7,
    )
    sky(
        "h_skyd",
        ["#f4c3b4", "#e6b2b8", "#cfa6bf", "#b59fc4", "#a199c2", "#9292bb", "#8488b0"],
        5,
        0.40,
        "#efd3d8",
        lo=0.28,
        hi=0.95,
    )
    [mist("h_mist%d" % i, 150, 34, 60 + i, ["#a79cc8", "#c3b7dc", "#ded2ec", "#f4e9f4"]) for i in range(3)]
    # nobody: the night over the way down
    sky("e_sky", ["#131a33", "#10162c", "#0d1226", "#0a0e1e", "#080b18"], 12, 0.30, "#1c2442", lo=0.2, hi=0.9)
    speck("e_smooth", ["#435069", "#4a5771", "#515f79", "#586781"], 21, cr=0, contrast=1.0)
    for i in range(3):
        grass("e_gr%d" % i, 20 + i * 4, 12 + i * 3, 195 + i, 16, ["#1f2b2e", "#2b3a3b", "#3a4b48", "#4c5f58"], snow=False)
    # cleric: church
    glass("h_glass")
    speck("h_sand", ["#7a6660", "#94806f", "#ad9882", "#c6b299"], 5, cr=5)
    speck("h_sand2", ["#6c5a58", "#857169", "#9d8879", "#b5a08b"], 15, cr=6)
    tiles("h_ctile", ["#7d6a72", "#92807f", "#a8968f", "#bfada2"], 6)
