# second round: real firs, heather without a dark block, books, leaves, rat, bow
from tex_ground import *


def fir3(
    n,
    w,
    h,
    seed,
    G=("#0f1b20", "#172a2f", "#21403f", "#33594c", "#4d7558"),
    S=("#8ea7c4", "#c4d4e6", "#eef4fa"),
    snow=0.55,
    gap=6.0,
    trunk=("#2a1d18", "#3f2c22"),
):  # spruce: hanging boughs one above the other, snow on top of each
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    cx = w / 2
    put = lambda x, y, c: (0 <= int(x) < w and 0 <= int(y) < h) and a.__setitem__((int(y), int(x)), hx4(c))
    for y in range(4, h):
        t = y / h
        tw = 0.6 + 2.2 * t
        for x in range(int(cx - tw), int(cx + tw) + 1):
            put(x, y, trunk[int(x > cx)])
    ys = []
    y = 3.0
    while y < h * 0.93:
        ys.append(y)
        y += gap * (0.55 + 0.75 * y / h) * r.uniform(0.8, 1.2)
    for y in reversed(ys):
        t = y / h
        back = r.random() < 0.5
        for sg in ((-1, 1) if back else (1, -1)):
            for sub in range(1 + int(t > 0.35)):
                L = max(2.0, w * 0.49 * t**0.82 * r.uniform(0.66, 1.06) * (1 - 0.28 * sub))
                dr = (2.0 + 8 * t) * r.uniform(0.8, 1.2)
                y0 = y + sub * gap * 0.55
                for k in range(int(L) + 1):
                    s = k / L
                    bx = cx + sg * k
                    by = y0 + dr * s**1.25 - 2.2 * max(0, s - 0.75) * 4 * 0.6
                    th = (2.0 + 6.5 * t) * (1 - s) ** 0.55 * (0.75 + 0.25 * math.sin(k * 1.9 + seed + y)) + r.uniform(
                        0, 1.6
                    )
                    if s < 0.12 and r.random() < 0.3:
                        continue
                    for q in range(int(th) + 1):
                        v = 1 - q / (th + 1)
                        lit = 0.16 * (sg > 0)
                        put(bx, by + q, G[int(np.clip(v * 3.1 + lit * 3 + r.normal(0, 0.45) - 0.3 * (sub == 0), 0, 4))])
                    if r.random() < snow * (0.55 + 0.8 * math.sin(s * 3.1)):
                        put(bx, by - 1, S[int(np.clip(1 + (sg > 0) * 0.7 + r.normal(0, 0.5), 0, 2))])
                        if r.random() < 0.62:
                            put(bx, by, S[int(np.clip((sg > 0) * 0.8 + r.normal(0.2, 0.5), 0, 2))])
    for k in range(5):
        put(cx, k, G[3])
    Image.fromarray(a).save(TEX + n + ".png")


def heather(
    n,
    w,
    h,
    seed,
    stem=("#38402a", "#4a5633", "#5f6c3e", "#7a8248"),
    top=("#5a2a7c", "#7b3a9c", "#9d4fbc", "#bf6cd6", "#de98ea"),
    k=None,
):  # single stems with flowers from top to bottom; open at the foot
    r = np.random.default_rng(seed)
    a = np.zeros((h, w, 4), np.uint8)
    k = k or int(w * 1.7)
    X = np.sort(r.normal(w / 2, w * 0.24, k))
    order = r.permutation(k)
    for i in sorted(order, key=lambda i: -abs(X[i] - w / 2) + r.normal(0, 3)):
        x0 = X[i]
        q = abs(x0 - w / 2) / (w * 0.5)
        if q > 0.96:
            continue
        l = h * (1 - 0.62 * q**2) * r.uniform(0.70, 1.0)
        bend = (x0 - w / 2) * 0.30 + r.normal(0, 0.8)
        dep = r.random()
        for j in range(int(l)):
            t = j / l
            x = int(round(x0 - (x0 - w / 2) * 0.34 * (1 - t) ** 2 + bend * t**1.6))
            y = h - 1 - j
            if not 0 <= x < w:
                continue
            side = 0.6 * ((x - w / 2) / (w / 2))
            if t < 0.26:
                c = stem[int(np.clip(t * 7 + dep * 1.6, 0, 3))]
            else:
                c = top[int(np.clip((t - 0.26) * 3.6 + side * 1.1 + dep * 1.1 - 0.3 + r.normal(0, 0.55), 0, 4))]
            a[y, x] = hx4(c)
            if t > 0.32 and r.random() < 0.62 * (1 - 0.4 * t):
                xx = x + int(r.choice((-1, 1)))
                0 <= xx < w and a.__setitem__(
                    (y, xx),
                    hx4(top[int(np.clip((t - 0.26) * 3.4 + side * 1.1 + dep * 0.8 - 0.6 + r.normal(0, 0.5), 0, 4))]),
                )
    Image.fromarray(a).save(TEX + n + ".png")


def clump(n, w, h, seed, cols, dens=0.92, holes=0.28):  # bunch of leaves
    r = np.random.default_rng(seed)
    v = tn(r, w, h, 6, 4, 3)
    Y, X = np.mgrid[0:h, 0:w]
    q = ((X - w / 2 + 0.5) / (w * 0.5)) ** 2 + ((Y - h / 2 + 0.5) / (h * 0.5)) ** 2
    m = (q + (tn(r, w, h, 9, 6, 2) - 0.5) * 1.1 < 0.86) & (v > holes) & (r.random((h, w)) < dens)
    l = np.clip(0.75 - Y / h * 0.75 + (X / w - 0.5) * 0.35 + (v - 0.5) * 0.9 + r.normal(0, 0.10, (h, w)), 0, 0.999)
    a = np.zeros((h, w, 4), np.uint8)
    P = np.array([hx4(c) for c in cols])
    a[m] = P[(l * len(cols)).astype(int)][m]
    Image.fromarray(a).save(TEX + n + ".png")


def make():
    for i, (w, h, g) in enumerate(((66, 128, 6.4), (56, 104, 6.0), (74, 146, 7.0), (44, 74, 5.4))):
        fir3("h_fir%d" % i, w, h, 10 + i, gap=g)
    for i, (w, h) in enumerate(((56, 112), (48, 92))):
        fir3(
            "h_firb%d" % i,
            w,
            h,
            30 + i,
            G=("#2c3f50", "#34495a", "#3e5565", "#496171", "#546d7c"),
            S=("#7d93aa", "#93a8bd", "#a9bccd"),
            snow=0.40,
            trunk=("#2f3a48", "#374453"),
        )
    for i, (w, h) in enumerate(((34, 26), (26, 20), (42, 30), (20, 15))):
        heather("h_hx%d" % i, w, h, 60 + i)
    for i in range(3):
        grass(
            "h_gr%d" % i, 20 + i * 4, 12 + i * 3, 95 + i, 18, ["#4d5a30", "#69773c", "#8a9448", "#b0ac58"], snow=False
        )
    R1 = ["#3a1412", "#5c2016", "#84321a", "#b04e22", "#d97a34", "#f0a552"]
    [clump("h_leaf%d" % i, w, h, 120 + i, R1) for i, (w, h) in enumerate(((60, 34), (44, 26), (76, 44)))]
    clump("h_leafd", 90, 52, 130, ["#170a0b", "#24100f", "#371913", "#552618"], dens=1.1)
    for i in range(3):
        w, h = ((26, 18), (20, 14), (32, 22))[i]
        r = np.random.default_rng(140 + i)
        a = np.zeros((h, w, 4), np.uint8)
        G = ["#282b18", "#3e4220", "#5a5c2c", "#7e7a3e"]  # olive ferns
        for b in range(9):
            an = math.pi * (0.12 + 0.76 * (b + 0.5) / 9) + r.normal(0, 0.06)
            L = w * 0.5 * r.uniform(0.8, 1.05)
            for k in range(int(L)):
                s = k / L
                x = w / 2 + math.cos(an) * k
                y = h - 1 - math.sin(an) * k * 1.25 + 5 * s * s
                W = 2.4 * (1 - s)
                for q in range(-int(W + 0.5), int(W + 0.5) + 1):
                    X, Y = int(round(x)), int(round(y + q))
                    if 0 <= X < w and 0 <= Y < h and (k % 2 == 0 or q == 0):
                        a[Y, X] = hx4(G[int(np.clip(2.2 - abs(q) * 0.7 + (q < 0) * 0.8 + r.normal(0, 0.4), 0, 3))])
        Image.fromarray(a).save(TEX + "h_frn%d.png" % i)
    small(
        "h_quiver",
        ["r.w..", "rrwr.", "wrrrw", ".bbb.", "bBBBd", "bBgBd", "bBBBd", "bBgBd", "bBBBd", ".BBd.", ".bbd."],
        {"r": "#c0402e", "w": "#f0e6d2", "b": "#6b4326", "B": "#8a5a34", "d": "#4a2c1a", "g": "#d8b04a"},
    )
    rat = [
        "....AA.AAAA..",
        "....ABACCCCA.",
        ".....ADDECEA.",
        ".....ADDDDCCA",
        "....ACDDDDDDA",
        "....ACCDFGGGH",
        "...ACDDDDFG..",
        "...ADDDDIDI..",
        "...JDDAACDCA.",
        "...GFDDDADDA.",
        "...GFFDDJDFJ.",
        "KKLBGGGMHGGH.",
    ]
    pc = dict(
        A="#241a14",
        B="#5e3638",
        C="#4a3d33",
        D="#382e27",
        F="#2a221d",
        G="#100b08",
        H="#8a3a40",
        I="#4a261f",
        J="#1c1410",
        K="#7d4a50",
        L="#74444a",
        M="#5a262a",
    )
    small(
        "h_rat",
        rat,
        dict(
            {
                k: "#%02x%02x%02x" % tuple(min(255, int(int(v[i : i + 2], 16) * 1.45)) for i in (1, 3, 5))
                for k, v in pc.items()
            },
            E="#160c08",
        ),
    )
    small("h_rateye", ["".join("E" if c == "E" else "." for c in q) for q in rat], {"E": "#ff7a4a"})
    streak("h_bark", ["#2b1311", "#421d1a", "#5c2a23", "#7a3b2e"], 3)
    a = np.asarray(Image.open(TEX + "h_bark.png").convert("RGB")).astype(np.float32)
    r = np.random.default_rng(4)
    m = tn(r, 64, 128, 8, 6, 3)
    Y = np.arange(127, -1, -1)[:, None]
    mo = (m > 0.40 + 0.012 * np.clip(Y, 0, 60)) & (Y < 44)
    a[mo] = pal(np.clip(tn(r, 64, 128, 20, 20, 2)[mo], 0, 0.999), ["#282a18", "#3a3c1e", "#50522a", "#6a6834"])
    save("h_barkm", a)
    speck("h_mossy", ["#2a2c1a", "#3d4020", "#565a2a", "#74743a"], 31, contrast=1.4)
    a = np.zeros((32, 32, 3), np.float32)
    Y, X = np.mgrid[0:32, 0:32]
    d = np.hypot(X - 15.5, Y - 15.5)
    a[:] = pal(np.clip(((d * 0.9).astype(int) % 3) / 3.0 + 0.0 * d, 0, 0.999), ["#a8794c", "#c4945f", "#8c603a"])
    a[d > 13] = hx("#5c2a23")
    save("h_rings", a)
    r = np.random.default_rng(9)
    v = 0.7 * tn(r, 64, 128, 3, 26, 3) + 0.3 * tn(r, 64, 128, 6, 50, 2)
    a = pal(
        np.clip((v - 0.5) * 1.45 + 0.44, 0, 0.999),
        ["#141d21", "#1b2a30", "#273a40", "#364f53", "#4f6765", "#85887a", "#d09a7c"],
    )
    save("h_brook", a)
    # library: carpet, night window
    W, H = 56, 64
    a = np.zeros((H, W, 3), np.float32)
    a[:] = hx("#7a1f22")
    r = np.random.default_rng(3)
    a *= (0.86 + 0.28 * tn(r, W, H, 12, 12, 2))[..., None]
    e = np.minimum(
        np.minimum(np.arange(W)[None], W - 1 - np.arange(W)[None]),
        np.minimum(np.arange(H)[:, None], H - 1 - np.arange(H)[:, None]),
    )
    a[(e == 2) | (e == 7)] = hx("#d49a3a")
    a[(e > 2) & (e < 7)] = hx("#3a2350")
    X, Y = np.meshgrid(np.arange(W), np.arange(H))
    a[(e >= 4) & (e <= 5) & ((X + Y) % 6 < 2)] = hx("#d49a3a")
    q = np.abs(X - W / 2 + 0.5) + np.abs(Y - H / 2 + 0.5) * 0.85
    a[(np.abs(q - 15) < 1.2) | (np.abs(q - 9) < 1.0)] = hx("#d49a3a")
    a[q < 4] = hx("#e8b85a")
    a[(e > 7) & (q > 19) & ((X * 3 + Y * 5) % 23 == 0)] = hx("#b0543a")
    save("h_rug", a)
    W, H = 40, 96
    r = np.random.default_rng(8)
    y = np.arange(H)[:, None] / H
    v = np.clip(y * 0.9 + 0.12 * (tn(r, W, H, 5, 8, 3) - 0.5) * 2, 0, 0.999)
    a = pal(np.broadcast_to(v, (H, W)), ["#101a44", "#18285e", "#223a7c", "#31549c", "#4a78bc"])
    s = r.random((H, W)) > 0.984
    a[s & (y < 0.8)] = hx("#dcecff")
    X, Y = np.meshgrid(np.arange(W), np.arange(H))
    d = np.hypot(X - 24, Y - 22)
    a[d < 8] = hx("#f2f6ff")
    a[(d < 8) & (np.hypot(X - 27, Y - 20) < 7)] = hx("#c4d8f6")
    a[(d >= 8) & (d < 10)] = hx("#5b86c8")
    save("h_night", a)
    small(
        "h_open",
        [
            "..www...www..",
            ".wwwwwbwwwww.",
            "wwlllwbwlllww",
            "wwwwwwbwwwwww",
            "wwlllwbwlllww",
            "cwwwwwbwwwwwc",
            "ccccwwbwwcccc",
            "..ccccbcccc..",
        ],
        {"w": "#e8d8b0", "l": "#b89a62", "b": "#9a7238", "c": "#a8702a"},
    )
    small(
        "h_openfly",
        ["wW.....Ww", "wwWW.WWww", "wllwWwllw", "cwwwWwwwc", ".ccwWwcc.", "...ccc..."],
        {"w": "#a8946e", "W": "#c4b088", "l": "#6e5a3c", "c": "#6a2420"},
    )
    small("h_page", ["www.", "wllw", "wwww", "wllw", ".www"], {"w": "#a89570", "l": "#75623f"})
    small("h_page1", [".ww", "wlw", "wwl", "ww."], {"w": "#a89570", "l": "#75623f"})
