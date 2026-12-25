# what is left and right of the places in the wide pictures only. Nothing here is inside of the upright pictures
import places as Z
from places import *

mat("ban", tint=hxl("#a23c9c", 1.5))
mat("ban2", tint=hxl("#8a3088", 1.4))
out = lambda x, y, m=0.6: abs(x) > 0.30 * (y + 10.15) + m


def warrior():
    q = RN(101)
    for i in range(40):
        x = (26 + q.uniform(0, 13)) * (1 if i % 2 else -1)
        spr(
            "h_firb%d" % int(q.integers(2)),
            x,
            q.uniform(27, 30),
            q.uniform(0.2, 1.2),
            flip=q.random() < 0.5,
            scale=q.uniform(0.9, 1.3),
            trans=0.0,
        )
    for i in range(36):
        x = (20 + q.uniform(0, 15)) * (1 if i % 2 else -1)
        spr(
            "h_fir%d" % int(q.integers(4)),
            x,
            q.uniform(22.5, 25.5),
            0.5,
            flip=q.random() < 0.5,
            scale=q.uniform(0.72, 1.05),
            trans=0.0,
        )
    for i in range(34):
        x = (13 + q.uniform(0, 15)) * (1 if i % 2 else -1)
        spr(
            "h_fir%d" % int(q.integers(4)),
            x,
            q.uniform(19.4, 21.6),
            0.45,
            flip=q.random() < 0.5,
            scale=q.uniform(0.62, 1.0),
            trans=0.0,
        )
    ground2(
        "farw",
        -44,
        44,
        18.4,
        26,
        -0.05,
        lambda x, y, nx, ny: 4 + np.round(14 * fnoise(nx, ny, 22, 3, 15, 3) * np.clip((y - 18.4) / 3, 0, 1)),
        lambda x, y, nx, ny: (y > 19) & (np.abs(x) > 29.5),
        "snow",
        "snowside",
        down=4,
    )
    for n, x, y, s, f in (
        ("h_fir0", -10.4, 8.6, 1.12, 0),
        ("h_fir2", -12.6, 7.2, 1.2, 1),
        ("h_fir3", -8.7, 11.4, 0.95, 0),
        ("h_fir1", -14.4, 9.6, 1.15, 1),
        ("h_fir1", 10.8, 8.2, 1.15, 0),
        ("h_fir3", 13.2, 7.4, 1.2, 1),
        ("h_fir2", 9.2, 11.8, 0.95, 1),
        ("h_fir0", 15.2, 9.8, 1.1, 0),
        ("h_fir3", -11.4, 12.6, 0.9, 1),
        ("h_fir0", 12.2, 12.6, 0.92, 0),
    ):
        ground2(
            "iw%d" % int(x * 10),
            x - 1.5,
            x + 1.5,
            y - 0.9,
            y + 0.9,
            0.03,
            lambda X, Y, nx, ny, x=x, y=y: 1
            + np.round(5 * np.clip(1 - ((X - x) / 1.4) ** 2 - ((Y - y) / 0.8) ** 2, 0, 1)),
            lambda X, Y, nx, ny, x=x, y=y: ((X - x) / 1.4) ** 2
            + ((Y - y) / 0.8) ** 2
            + (fnoise(nx, ny, 5, 4, 7, 2) - 0.5) * 0.6
            < 0.95,
            "snow",
            "snowside",
        )
        spr(n, x, y, 0.32, flip=bool(f), scale=s, trans=0.0)
    spr("h_mtw1", -34, 58, -2.5, scale=4.6, trans=0.0)
    spr("h_mtw1", 37, 60, -2.5, scale=4.2, flip=True, trans=0.0)
    for n, x, y, s, f in (
        ("h_reed1", -4.3, -2.4, 0.9, 0),
        ("h_reed2", 4.4, -2.2, 0.95, 1),
        ("h_cat1", -5.4, -1.2, 1.0, 1),
        ("h_reed0", 6.2, -1.6, 1.0, 0),
        ("h_reed0", -7.4, -1.9, 1.0, 1),
    ):
        spr(n, x, y, 0.14, flip=bool(f), scale=s)
    for i, (x, y, r, h) in enumerate(
        (
            (-3.9, -3.4, 0.5, 0.42),
            (-6.1, -2.7, 0.7, 0.6),
            (4.3, -3.9, 0.45, 0.38),
            (6.9, -2.9, 0.8, 0.62),
            (-8.6, 0.6, 0.9, 0.8),
            (8.3, -0.6, 0.7, 0.6),
        )
    ):
        boulder("bq%d" % i, x, y, r, r * 0.75, h, 23 + i, "rock", 0.10)
        snowcap("bqs%d" % i, x - r * 0.62, x + r * 0.62, y - r * 0.30, y + r * 0.5, 0.08 + h * 0.98, 0.10, 61 + i, 0.22)


def rogue():
    mb = MB("shell")
    [mb.box((sg * 3.6, -4.5, 3.0), (1.2, 17.0, 9.0), "jet") for sg in (-1, 1)]
    mb.box((0, -6.5, 6.4), (9.0, 9.0, 1.2), "jet")
    mb.build()


def huntress():
    q = RN(107)
    CO = lambda y: "rgoy"[
        int(
            q.choice(
                4,
                p=[0.46, 0.32, 0.22, 0.0] if y < 2 else [0.34, 0.18, 0.38, 0.10] if y < 9 else [0.14, 0.06, 0.46, 0.34],
            )
        )
    ]
    put = lambda n, x, y, z, sc, f: (
        spr(n, x, y, z, flip=f, scale=sc, trans=0.45, emit=1.0),
        Z.EA.__setitem__("sp_" + n, 0.09),
        Z.EB.__setitem__("sp_" + n, 0.0),
    )
    for i in range(330):
        y = q.uniform(-4.2, 13)
        w = 0.86 * (y + 10.15)
        x = (1 if i % 2 else -1) * q.uniform(3.2 + 0.12 * max(0, y), max(5.0, w))
        if not out(x, y, 0.7):
            continue
        put(
            "h_sh_%s%d" % (CO(y), int(q.random() < 0.45)),
            x,
            y,
            0.12,
            q.uniform(0.8, 1.1) * (1 + 0.02 * max(0, y)),
            q.random() < 0.5,
        )
    for i in range(330):  # crowns behind each other up to the top
        y = q.uniform(9, 26)
        w = 0.86 * (y + 10.15)
        x = (1 if i % 2 else -1) * q.uniform(0.30 * (y + 10.15) + 1.6, w)
        put("h_cr_%s" % CO(y), x, y, q.uniform(0.3, 13.5), q.uniform(0.95, 1.35), q.random() < 0.5)
    for i in range(70):  # the roof of leaves
        y = q.uniform(1.5, 8.5)
        w = 0.86 * (y + 10.15)
        x = (1 if i % 2 else -1) * q.uniform(0.30 * (y + 10.15) + 1.2, w)
        n = "h_cr_%s" % ("r" if q.random() < 0.45 else "o")
        z = 2.4 + 0.36 * (y + 10.15) - 1.0 + q.uniform(-0.5, 1.4)
        sc = q.uniform(0.8, 1.15)
        n, sc = (Z.nearleaf(n, sc)[0], Z.NEARP * 16) if y < 4.5 else (n, sc)
        put(n, x, y, z, sc, q.random() < 0.5)
    for i, (x, y, r) in enumerate(
        (
            (-6.6, 6.6, 0.6),
            (5.6, 9.8, 0.6),
            (-10.6, 7.4, 0.8),
            (10.4, 7.8, 0.7),
            (-9.2, 12.5, 0.7),
            (11.4, 13.0, 0.8),
            (-13.0, 11.0, 0.8),
        )
    ):
        trunk("tw%d" % i, x, y, r, 15.0, 130 + i, "hbarkm")
    for n, x, y, z, sc in (
        (0, -3.9, 2.5, 4.4, 0.9),
        (1, 4.6, 3.6, 4.6, 0.9),
        (2, -5.6, 3.9, 4.7, 1.0),
        (0, 6.4, 4.2, 4.8, 1.0),
        (1, -8.4, 3.2, 4.5, 1.0),
        (2, 8.9, 2.8, 4.4, 1.0),
    ):
        spr(Z.nearleaf("h_vine%d" % n, sc)[0], x, y, z, scale=Z.NEARP * 16, trans=0.4)
    log("l5", (3.4, -1.6, 0.2), (5.6, -0.9, 0.34), 0.26, "hbarkm", 9, 15)
    boulder("bo8", -4.0, -2.7, 0.7, 0.5, 0.5, 19, "moss")
    scatter(
        ["h_frn0", "h_frn1", "h_frn2"], 70, 108, (-9, 9), (-6, 4), 0.12, (0.8, 1.2), lambda x, y, q: out(x, y, 0.5), 0.5
    )


def duelist():
    path = lambda y: 0.55 * np.sin(y * 0.42 + 0.62) * np.clip((y + 1.5) / 5, 0, 1.4)
    zz = lambda x, y: 0.02 + 0.34 * max(0, abs(x - path(y)) - 1.02) ** 1.15 * 0.98
    scatter(
        ["h_hx0", "h_hx1", "h_hx2"],
        240,
        109,
        (-7.5, 7.5),
        (-6.6, -1.6),
        lambda x, y: zz(x, y) - 0.02,
        (0.62, 0.92),
        lambda x, y, q: out(x, y, 0.45),
        0.55,
    )
    scatter(
        ["h_och0", "h_och1", "h_gr1", "h_gr2"],
        70,
        110,
        (-7.5, 7.5),
        (-6.8, -1.0),
        lambda x, y: zz(x, y) + 0.03,
        (0.7, 1.0),
        lambda x, y, q: out(x, y, 0.3),
        0.5,
    )
    for i, (x, y, r, h) in enumerate(
        ((-3.1, -4.0, 0.5, 0.42), (3.4, -3.7, 0.6, 0.5), (-5.4, -2.6, 0.8, 0.7), (5.9, -2.4, 0.7, 0.6))
    ):
        boulder("bz%d" % i, x, y, r, r * 0.72, h, 90 + i, "moss" if i % 2 else "rock", zz(x, y) - 0.05)
    spr("h_mtd1", -25, 50, -2.4, scale=2.6, trans=0.0)
    spr("h_mtd2", 27, 46, -2.4, scale=2.2, flip=True, trans=0.0)


def cleric():
    y = 8.4
    mb = MB("side")
    [mb.box((sg * 18.0, y + 0.3, 6.0), (8.0, 0.6, 12.0), "sand2") for sg in (-1, 1)]
    [mb.box((sg * 18.0, y + 0.3, 1.2), (8.0, 0.6, 2.4), "sand2") for sg in (-1, 1)]
    for i in range(3):
        [mb.box((sg * 15.0, 2.6 + i * 0.75 + 3.0, 0.14 + 0.28 * i), (6.5, 6.0, 0.28), "sand") for sg in (-1, 1)]
    for x in (4.35, 8.7, 11.6):  # banners with a sun
        for sg in (-1, 1):
            X = sg * x
            mb.box((X, y - 0.10, 8.62), (1.75, 0.12, 0.12), "bgold")
            mb.box((X, y - 0.06, 6.2), (1.44, 0.05, 4.8), "ban")
            [mb.box((X + s * 0.66, y - 0.10, 6.2), (0.10, 0.04, 4.8), "bgold") for s in (-1, 1)]
            [
                mb.box(
                    (X + k * 0.18, y - 0.06, 3.76 - 0.16 * (3.5 - abs(k)) / 2),
                    (0.18, 0.05, 0.16 * (4 - abs(k))),
                    "ban2",
                )
                for k in range(-3, 4)
            ]
            for k in range(8):
                a = k * math.pi / 4
                mb.box((X + 0.36 * math.cos(a), y - 0.11, 6.7 + 0.36 * math.sin(a)), (0.10, 0.03, 0.10), "bgold")
            mb.box((X, y - 0.11, 6.7), (0.38, 0.03, 0.38), "bgold")
    mb.build()
    q = RN(111)
    mb = MB("canw")
    P = []
    for x in (4.6, 8.0, -4.6, -8.0):
        for k in range(3):
            h = q.uniform(0.3, 0.7)
            X, Y = x + (k - 1) * 0.24, 2.35 + 0.14 * (k % 2)
            mb.box((X, Y, h / 2), (0.13, 0.13, h), "wax")
            P.append((X, Y - 0.08, h + 0.12))
            ribbon(
                "cw%d%d" % (int(x * 10), k),
                (lambda a, b, c: lambda t: np.array([a, b - 0.04, c + 0.02 + 0.22 * t]))(X, Y, h),
                0.15,
                0.24,
                int(q.integers(99)),
                0.95,
                1.5,
            )
    mb.build()
    Z.LB.append(lambda: [point(p, 5.0, (1.0, 0.55, 0.22), 0.05) for p in P])
    Z.LB.append(
        lambda: [aim("AREA", (sg * 6, 3, 5), (sg * 8, 8.4, 6), 60.0, (1.0, 0.62, 0.45), size=3.0) for sg in (-1, 1)]
    )


SIDES = dict(warrior=warrior, rogue=rogue, huntress=huntress, duelist=duelist, cleric=cleric)
