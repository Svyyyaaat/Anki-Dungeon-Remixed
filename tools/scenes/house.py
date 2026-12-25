# the old house in the snow
from kit import *
from paths import TEX

for n, t in (
    ("beam", "beam"),
    ("char", "char"),
    ("light", "beamlight"),
    ("planks", "planks"),
    ("floor", "floor"),
    ("tile", "tile"),
    ("tile2", "tile2"),
    ("stone", "stone"),
    ("plaster", "plaster"),
    ("bark", "bark"),
    ("tatami", "tatami"),
):
    mat(n, t, rough=0.75 if n.startswith("tile") else 0.9, spec=0.4 if n.startswith("tile") else 0.15)
mat("snow", "snow", rough=0.9, spec=0.0)
mat("snowside", "snowside", rough=0.9, spec=0.0)
mat("paper", "paper", trans=0.6, emit=1.0, emitcol=(1.0, 0.42, 0.12))
mat("dark", tint=(0.012, 0.010, 0.010))
mat("ice", tint=(0.62, 0.76, 0.95), rough=0.12, spec=0.8)
mat("ember", tint=(1.0, 0.22, 0.04), emit=5.0)
mat("coal", "coal", emit=3.2)
mat("ofuda", "ofuda", trans=0.3)
mat("gold", tint=(0.55, 0.34, 0.10), rough=0.4, spec=0.6)
mat("eye", tint=(1.0, 0.35, 0.08), emit=6.0)
WY, FZ, EY, EZ, EW, GW, AZ, SY, SZ = 5.6, 0.55, 3.7, 2.95, 8.0, 3.0, 6.9, 6.5, 4.7
GY = 6.3
LF = math.hypot(SY - EY, SZ - EZ)
zr = lambda a: EZ + (AZ - EZ) * (0.3 * (1 - a / EW) + 0.7 * (1 - a / EW) ** 2)


def front(u, v):
    t = v / LF
    return Vector(
        (u, EY + (SY - EY) * t, EZ + (SZ - EZ) * (0.6 * t + 0.4 * t * t) + 0.3 * (abs(u) / EW) ** 4 * (1 - t))
    )


def side(sg):
    return lambda u, v: Vector(
        (
            sg * (EW - v / 1.12),
            u,
            zr(max(0.0, EW - v / 1.12)) + 0.25 * (max(0.0, EW - v / 1.12) / EW) ** 6 * max(0.0, 1 - (u - EY) / 4),
        )
    )


def nrm(f, u, v, e=0.02):
    a = f(u + e, v) - f(u - e, v)
    b = f(u, v + e) - f(u, v - e)
    n = a.cross(b).normalized()
    return n if n.z > 0 else -n


wob = (
    lambda x, y, k=0: 0.5 * math.sin(x * 2.9 + k)
    + 0.3 * math.sin(y * 4.3 + x * 1.7 + k * 2)
    + 0.2 * math.sin(x * 7.1 - y * 5.3 + k)
)


def gone(p):  # where the fire ate through the roof
    x, y, z = p
    q = ((x - 2.1) / (0.95 + 0.2 * wob(y * 3, x))) ** 2 + (
        (y - 5.25) / (0.95 + 0.2 * wob(x * 3, y, 2))
    ) ** 2 < 1 and y < 6.35
    q |= ((x + 2.0) / (0.52 + 0.12 * wob(y * 3, x, 1))) ** 2 + ((y - 5.2) / (0.46 + 0.1 * wob(x * 4, y, 3))) ** 2 < 1
    return (
        q
        or (x > 4.6 + 0.5 * wob(y * 2, z * 2) + 0.35 * (6.5 - y) and y < 9.5)
        or (y >= 6 and ((x - 1.7) / (0.75 + 0.2 * wob(y * 3, x))) ** 2 + ((y - 7.6) / 1.1) ** 2 < 1)
    )


def tiles(name, f, u0, u1, v0, v1, inside, du=0.45, dv=0.4):
    mb = MB(name)
    nu = int(round((u1 - u0) / du))
    nv = int(math.ceil((v1 - v0) / dv))
    r_ = np.random.default_rng(3)

    def strip(pts0, pts1, m):  # two rows of points -> quads
        ou, ov = int(r_.integers(64)), int(r_.integers(64))
        c = 0
        for k in range(len(pts0) - 1):
            w = (pts0[k + 1] - pts0[k]).length
            h = (pts1[k] - pts0[k]).length
            mb.face(
                [pts0[k], pts0[k + 1], pts1[k + 1], pts1[k]],
                [
                    ((ou + c * TPU) / 64, ov / 64),
                    ((ou + (c + w) * TPU) / 64, ov / 64),
                    ((ou + (c + w) * TPU) / 64, (ov + h * TPU) / 64),
                    ((ou + c * TPU) / 64, (ov + h * TPU) / 64),
                ],
                m,
            )
            c += w

    for j in range(nv):
        a = v0 + j * dv
        b = min(a + dv * 1.12, v1)
        for i in range(nu + 1):
            uc = u0 + (i + 0.5) * du
            if i < nu and inside(uc, a + dv * 0.5) and not gone(f(uc, a + dv * 0.5)) and r_.random() > 0.012:
                n = nrm(f, uc, a + 0.05)
                m = "tile" if r_.random() < 0.7 else "tile2"
                jit = float(r_.normal(0, 0.008))
                L0, L1 = 0.075 + jit, 0.02
                lo = [
                    f(uc - du / 2 + du * k / 4, a) + n * (L0 + [0.03, -0.012, -0.026, -0.012, 0.03][k])
                    for k in range(5)
                ]
                hi = [
                    f(uc - du / 2 + du * k / 4, b) + n * (L1 + [0.03, -0.012, -0.026, -0.012, 0.03][k])
                    for k in range(5)
                ]
                strip(lo, hi, m)
                strip([p - n * 0.06 for p in lo], lo, "tile2")
            ub = u0 + i * du
            if inside(ub, a + dv * 0.5) and not gone(f(ub, a + dv * 0.5)) and r_.random() > 0.01:
                n = nrm(f, ub, a + 0.05)
                m = "tile" if r_.random() < 0.6 else "tile2"
                r0, r1 = 0.115, 0.098
                lat = (f(ub + 0.02, a) - f(ub - 0.02, a)).normalized()
                ring = lambda v, r, l: [
                    f(ub, v) + lat * (r * math.cos(t)) + n * (l + r * math.sin(t)) for t in np.linspace(math.pi, 0, 7)
                ]
                lo, hi = ring(a, r0, 0.05), ring(b, r1, 0.03)
                strip(lo, hi, m)
                mb.face(
                    lo,
                    [
                        ((8 + math.cos(t) * r0 * TPU) / 64, (8 + math.sin(t) * r0 * TPU) / 64)
                        for t in np.linspace(math.pi, 0, 7)
                    ],
                    "tile2",
                )
                if j == 0:  # round end tiles along the eave
                    c = f(ub, a) + n * 0.05
                    d = (f(ub, a) - f(ub, a + 0.1)).normalized()
                    q = [
                        c + d * 0.03 + lat * (0.13 * math.cos(t)) + n * (0.13 * math.sin(t))
                        for t in np.linspace(0, 2 * math.pi, 13)[:-1]
                    ]
                    mb.face(
                        q,
                        [
                            ((20 + math.cos(t) * 2) / 64, (20 + math.sin(t) * 2) / 64)
                            for t in np.linspace(0, 2 * math.pi, 13)[:-1]
                        ],
                        "tile",
                    )
                    strip(q + [q[0]], [p - d * 0.09 for p in q] + [q[0] - d * 0.09], "tile2")
    return mb.build()


def snow_on(
    name, f, u0, u1, v0, v1, inside, seed, thick=0.2, cover=0.55, cx=7, cy=3, low=0.0, over=0.0
):  # snow left lying on a roof, ragged edge pixel by pixel
    nu, nv = int((u1 - u0) * TPU), int((v1 - v0 + over) * TPU)
    n = fnoise(nu, nv, cx, cy, seed, 4)
    us = u0 + np.arange(nu + 1) / TPU
    vs = v0 - over + np.arange(nv + 1) / TPU
    vv = (np.arange(nv) + 0.5) / nv
    h = n - (1 - cover) + low * np.exp(-(((vv * (v1 - v0)) / 0.5) ** 2))[:, None]
    mask = h > 0
    for j in range(nv):
        for i in range(nu):
            if mask[j, i]:
                u, v = us[i] + 0.03, vs[j] + 0.03
                p = f(u, max(v, v0))
                if (
                    not inside(u, max(v, v0))
                    or gone(p)
                    or gone(p + Vector((0.07, 0, 0)))
                    or gone(p - Vector((0.07, 0, 0)))
                ):
                    mask[j, i] = False
    if not mask.any():
        return
    e = cdist(mask)
    H = 2 + (e > 2.5) + (e > 5) * 1 + (n > np.quantile(n[mask], 0.6)) * (e > 4)
    P = np.zeros((nv + 1, nu + 1, 3))
    N = P.copy()
    need = (
        np.pad(mask, ((0, 1), (0, 1)))
        | np.pad(mask, ((1, 0), (0, 1)))
        | np.pad(mask, ((0, 1), (1, 0)))
        | np.pad(mask, ((1, 0), (1, 0)))
    )
    for j, i in zip(*np.nonzero(need)):
        v = max(vs[j], v0)
        dr = max(0.0, v0 - vs[j])
        p = f(us[i], v)
        nn = nrm(f, us[i], v)
        P[j, i] = p + nn * 0.06 + Vector((0, -dr, -dr * 0.4))
        N[j, i] = nn
    return steps(name, P, N, H, mask)


def cdist(m):  # distance to the nearest empty cell
    import cv2

    return cv2.distanceTransform(np.pad(m, 1).astype(np.uint8), cv2.DIST_L2, 3)[1:-1, 1:-1]


def snowcap(name, x0, x1, y0, y1, z, h, seed, miss=0.0, M=None, rag=0.35, cx=None):
    nx, ny = max(1, int(round((x1 - x0) * TPU))), max(1, int(round((y1 - y0) * TPU)))
    n = fnoise(nx, ny, cx or max(1, nx / 14), max(1, ny / 14), seed, 3)
    mask = n > miss
    e = np.ones((ny, nx))
    e[[0, -1]] = 0
    e[:, [0, -1]] = 0
    mask &= (e > 0) | (n > np.quantile(n, rag * 0.6))
    top = max(1, round(h * TPU))
    H = np.where(cdist(mask) > 1.5, top, max(1, top - 1))
    X, Y = np.meshgrid(x0 + np.arange(nx + 1) / TPU, y0 + np.arange(ny + 1) / TPU)
    P = np.stack([X, Y, np.full_like(X, z)], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    if M is not None:
        Q = np.array(M)
        P = P @ Q[:3, :3].T + Q[:3, 3]
        N = N @ Q[:3, :3].T
    return steps(name, P, N, H, mask, tex0=(seed * 7, seed * 3))


def frame(a, b):  # local axes of a beam: x along, y sideways, z up
    a, b = Vector(a), Vector(b)
    x = (b - a).normalized()
    y = Vector((0, 0, 1)).cross(x).normalized()
    z = x.cross(y)
    m = Matrix.Identity(4)
    for i in range(3):
        m[i][0], m[i][1], m[i][2], m[i][3] = x[i], y[i], z[i], a[i]
    return m, (b - a).length


nsnow = [100]


def sbeam(mb, a, b, w, h, m, snow=0.12, miss=0.2):
    mb.beam(a, b, w, h, m)
    if snow:
        M, L = frame(a, b)
        nsnow[0] += 3
        snowcap("s%d" % nsnow[0], 0, L, -w / 2 - 0.03, w / 2 + 0.03, h / 2, snow, nsnow[0], miss, M)


def roof():
    inF = lambda u, v: abs(u) < EW - (EW - GW) * v / LF + 0.05
    tiles("front", front, -EW, EW, 0, LF, inF)
    for sg in (-1, 1):
        f = side(sg)
        inS = lambda u, v: u > EY + (SY - EY) * min(1, (v / 1.12) / (EW - GW)) if v / 1.12 < EW - GW else u > 5.95
        tiles("side%d" % sg, f, EY, 14, 0, EW * 1.12, inS)
    snow_on("snowF", front, -EW, EW, 0, LF, inF, 11, 0.24, 0.60, 9, 2.6, 0.16, 0.10)
    snow_on(
        "snowL",
        side(-1),
        EY,
        14,
        0,
        EW * 1.12 - 0.1,
        lambda u, v: u > EY + (SY - EY) * min(1, (v / 1.12) / (EW - GW)) if v / 1.12 < EW - GW else u > 5.95,
        12,
        0.22,
        0.66,
        5,
        5,
    )
    snow_on(
        "snowR",
        side(1),
        EY,
        14,
        0,
        EW * 1.12 - 0.1,
        lambda u, v: u > EY + (SY - EY) * min(1, (v / 1.12) / (EW - GW)) if v / 1.12 < EW - GW else u > 5.95,
        13,
        0.22,
        0.6,
        5,
        5,
    )
    mb = MB("timber")
    m_ = lambda x: "char" if x > 0.6 or -2.8 < x < -1.4 else "beam"
    for x in np.arange(-7.75, 7.8, 0.36):  # rafters, their ends show under the eave
        x = float(x + rng.normal(0, 0.012))
        p = [front(x, LF * t) - Vector((0, 0, 0.12)) for t in (0.035, 0.35, 0.68)]
        if x > 5.3 and (rng.random() < 0.6 or x > 5.9):
            continue
        for a, b in zip(p, p[1:]):
            mb.beam(a, b, 0.115, 0.13, m_(x))
        if gone(front(x, LF * 0.45)) or gone(front(x, LF * 0.6)):
            mb.beam(p[-1], front(x, LF * 1.0) - Vector((0, 0, 0.12)), 0.115, 0.13, "char")
    for t in (0.2, 0.42, 0.62, 0.85):  # battens, only seen in the holes
        for x in np.arange(-3.2, 4.4, 0.6):
            if gone(front(x + 0.3, LF * t)):
                mb.beam(
                    front(x - 0.05, LF * t) - Vector((0, 0, 0.03)),
                    front(x + 0.62, LF * t) - Vector((0, 0, 0.03)),
                    0.07,
                    0.05,
                    "char",
                )
    for a in range(-32, 32):  # boards on the rafters
        for t0, t1 in ((0.0, 0.34), (0.34, 0.68), (0.68, 1.0)):
            x = (a + 0.5) * 0.25
            c = front(x, LF * (t0 + t1) / 2)
            if (
                gone(c)
                or gone(front(x + 0.12, LF * (t0 + t1) / 2))
                or gone(front(x - 0.12, LF * (t0 + t1) / 2))
                or abs(x) > EW - (EW - GW) * t1
            ):
                continue
            mb.beam(
                front(x, LF * t0) - Vector((0, 0, 0.035)), front(x, LF * t1) - Vector((0, 0, 0.035)), 0.25, 0.03, m_(x)
            )
    for x0, x1 in zip(np.arange(-8, 8, 0.5), np.arange(-7.5, 8.5, 0.5)):
        if x1 < 5.2:
            mb.beam(
                front(x0, 0.02) - Vector((0, 0.02, 0.03)), front(x1, 0.02) - Vector((0, 0.02, 0.03)), 0.07, 0.15, "beam"
            )  # eave board
    # gable: boards, fox lattice, sweeping barge boards, pendant
    zb = SZ - 0.1
    for x in np.arange(-2.9, 2.95, 0.25):
        top = zr(abs(x)) - 0.2
        if top > zb + 0.1 and not 0.1 < x < 1.9:
            mb.box((x, GY + 0.22, (zb + top) / 2), (0.24, 0.05, top - zb), "char" if x > 0.3 else "planks", grain=2)
    burnt = (
        lambda x, z: ((x - 0.95) / (0.62 + 0.12 * wob(z * 4, x))) ** 2
        + ((z - 5.35) / (0.50 + 0.1 * wob(x * 5, z))) ** 2
        < 1
    )
    for x in np.arange(-2.75, 2.8, 0.25):
        z = zb
        top = zr(abs(x)) - 0.34
        while z < top - 0.03:
            q = min(z + 0.25, top)
            if not burnt(x, (z + q) / 2):
                mb.box((x, GY, (z + q) / 2), (0.07, 0.07, q - z), "light" if x < 0.2 else "beam", grain=2)
            z += 0.25
    for z in np.arange(zb + 0.12, 6.5, 0.25):
        w = 2.9
        while w > 0 and zr(w) - 0.34 < z:
            w -= 0.05
        for x in np.arange(-w, w - 0.05, 0.25):
            if not burnt(x + 0.12, z):
                mb.box(
                    (min(x + 0.125, w - 0.06), GY - 0.03, z),
                    (0.25, 0.06, 0.06),
                    "light" if x < 0.2 else "beam",
                    grain=0,
                )
    mb.box((0, GY - 0.06, zb + 0.02), (5.9, 0.2, 0.2), "beam")
    for sg in (-1, 1):
        P = [Vector((sg * a, 5.95, zr(a) - 0.13)) for a in np.linspace(0, 3.55, 15)]
        for k, (a, b) in enumerate(zip(P, P[1:])):
            if sg > 0 and k in (9, 10):
                continue  # burnt through
            mb.beam(a, b, 0.12, 0.34, "light" if sg < 0 or k < 4 else "char", over=0.03)
            mb.beam(a + Vector((0, -0.05, 0.13)), b + Vector((0, -0.05, 0.13)), 0.10, 0.08, "beam", over=0.03)
    voxels(
        mb,
        [
            "......oo......",
            "..oo.oOOo.oo..",
            ".oOOooOOooOOo.",
            ".oOooOOOOooOo.",
            "..o.oOooOo.o..",
            "....oOooOo....",
            "....ooOOoo....",
            ".....oOOo.....",
            "......oo......",
        ],
        (0, 5.92, 5.92),
        0.06,
        {"o": ("beam", 0), "O": ("light", 0.05)},
    )
    # ridge, demon tile, hip ridges
    for k, (w, h, z) in enumerate(((0.52, 0.14, AZ + 0.02), (0.42, 0.13, AZ + 0.15), (0.34, 0.12, AZ + 0.27))):
        mb.box((0, 10, z), (w, 8.1, h), "tile2" if k % 2 else "tile", grain=1)
    for y in np.arange(5.98, 14, 0.36):
        mb.box((0, y + 0.17, AZ + 0.38), (0.24, 0.34, 0.14), "tile", grain=1)
    ONI = [
        ".h............h.",
        ".hh..........hh.",
        ".hhh........hhh.",
        "..hhh......hhh..",
        "...hhtttttthh...",
        "...tTTttttTTt...",
        "..tTTTTttTTTTt..",
        "..tkkTTttTTkkt..",
        "..tkekkttkkekt..",
        "..ttkkTTTTkktt..",
        "..tTTtTTTTtTTt..",
        "..tTkkkkkkkkTt..",
        "..tTwkwkkwkwTt..",
        "..ttTkkkkkkTtt..",
        "...tttTTTTttt...",
        ".tttttttttttttt.",
        "tttt........tttt",
    ]
    voxels(
        mb,
        ONI,
        (0, 5.86, AZ - 0.02),
        0.2,
        {
            "h": ("light", 0.06),
            "t": ("tile2", 0),
            "T": ("tile", 0.08),
            "k": ("dark", -0.05),
            "e": ("eye", -0.02),
            "w": ("snow", 0.02),
        },
        px=1 / 16.0,
    )
    for sg in (-1, 1):
        P = [front(sg * (EW - (EW - GW) * t), LF * t) + Vector((0, 0, 0.12)) for t in np.linspace(0, 1, 12)]
        for k, (a, b) in enumerate(zip(P, P[1:])):
            if sg > 0 and k < 6:
                continue
            mb.beam(a, b, 0.26, 0.2, "tile", over=0.02)
            mb.beam(a + Vector((0, 0, 0.13)), b + Vector((0, 0, 0.13)), 0.18, 0.1, "tile2", over=0.02)
        P = [Vector((sg * a, 6.1, zr(a) + 0.13)) for a in np.linspace(0.15, GW + 0.3, 9)]
        for a, b in zip(P, P[1:]):
            mb.beam(a, b, 0.3, 0.12, "tile", over=0.02)
    mb.build()
    snowcap("s_ridge", -0.17, 0.17, 6.0, 14, AZ + 0.44, 0.13, 31, 0.12)
    snowcap("s_oni", -0.32, 0.32, 5.62, 5.86, AZ + 0.80, 0.07, 33, 0.1)
    for sg in (-1, 1):
        P = [Vector((sg * a, 6.0, zr(a) + 0.2)) for a in np.linspace(0.3, GW + 0.4, 8)]
        for k, (a, b) in enumerate(zip(P, P[1:])):
            if sg < 0 or k not in (4, 5):
                M, L = frame(a, b) if sg > 0 else frame(b, a)
                snowcap("s_b%d%d" % (sg, k), 0, L + 0.02, -0.2, 0.2, 0.0, 0.13, 40 + k * 3 + sg, 0.08, M)
    ic = MB("ice")
    r_ = np.random.default_rng(9)
    for x in np.arange(-7.6, 5, 0.0625):
        if r_.random() < (0.34 if math.sin(x * 2.1) + math.sin(x * 0.9 + 1) > 0.2 else 0.06) and not gone(
            front(x, 0.3)
        ):
            p = front(x, 0)
            n = int(2 + abs(r_.normal(0, 3.2)))
            w = 0.055
            for k in range(n):
                ic.box(
                    (x, p.y - 0.03, p.z - 0.09 - (k + 0.5) / TPU),
                    (w * (1 - k / n * 0.65), w * (1 - k / n * 0.65), 1 / TPU),
                    "ice",
                )
    ic.build()


def panel(
    mb, x, y, w, z0, z1, seed, torn=0.12, cols=3, rows=5, koshi=0.42, lit=None, m="beam", tilt=0.0
):  # paper sliding door
    r_ = np.random.default_rng(seed)
    M = Matrix.Translation((x, y, z0)) @ Euler((0, tilt, 0)).to_matrix().to_4x4()
    R3 = M.to_3x3()
    bx = lambda c, s, m, g=None: mb.box(M @ Vector(c), s, m, R3, g)
    for a in (-w / 2 + 0.04, w / 2 - 0.04):
        bx((a, 0, (z1 - z0) / 2), (0.08, 0.07, z1 - z0), m, 2)
    for z in (0.05, koshi, z1 - z0 - 0.05):
        bx((0, 0, z), (w, 0.07, 0.1 if z != koshi else 0.07), m, 0)
    if koshi > 0.15:
        bx((0, 0.01, koshi / 2), (w - 0.1, 0.03, koshi - 0.1), "planks", 0)
    W_ = w - 0.16
    H_ = z1 - z0 - 0.1 - koshi
    for i in range(1, cols):
        bx((-W_ / 2 + W_ * i / cols, -0.01, koshi + H_ / 2), (0.045, 0.04, H_), m, 2)
    for j in range(1, rows):
        bx((0, -0.01, koshi + H_ * j / rows), (W_, 0.04, 0.045), m, 0)
    for i in range(cols):
        for j in range(rows):
            cx, cz, cw, ch = -W_ / 2 + W_ * (i + 0.5) / cols, koshi + H_ * (j + 0.5) / rows, W_ / cols, H_ / rows
            q = r_.random()
            if q < torn * 0.55:
                continue
            n = int(round(cw * TPU)), int(round(ch * TPU))
            k = np.zeros((max(1, n[1]), max(1, n[0])), bool)
            if q < torn:
                a = r_.integers(0, n[0]), r_.integers(0, n[1])
                yy, xx = np.mgrid[0 : n[1], 0 : n[0]]
                k = np.hypot(xx - a[0], (yy - a[1])) + r_.random((n[1], n[0])) * 1.6 < min(n) * 0.62
            if not k.any():
                bx((cx, 0.02, cz), (cw, 0.008, ch), "paper", 0)
                continue
            for b in range(n[1]):
                for a in range(n[0]):
                    if not k[b, a]:
                        bx(
                            (cx - cw / 2 + (a + 0.5) * cw / n[0], 0.02, cz - ch / 2 + (b + 0.5) * ch / n[1]),
                            (cw / n[0], 0.008, ch / n[1]),
                            "paper",
                            0,
                        )


def body():
    mb = MB("body")
    post = lambda x, y, z0, z1, m, w=0.2, b=0.03: mb.beam((x, y, z0), (x + rng.normal(0, b), y, z1), w, w, m)
    # posts of the wall, lintels, rails
    for x in (-7.3, -5.5, -3.65, -1.27, 1.27):
        post(x, WY, 0.2, 3.9, "beam", 0.22, 0.01)
    for x, h in ((3.65, 3.6), (5.5, 2.5), (7.3, 1.7)):
        post(x, WY, 0.2, h, "char", 0.21, 0.1)
    mb.box((-1.8, WY - 0.02, 2.44), (11, 0.2, 0.16), "beam")
    mb.box((-1.8, WY - 0.02, 2.98), (11, 0.2, 0.2), "beam")
    mb.box((-1.8, WY - 0.04, FZ + 0.02), (11, 0.22, 0.1), "beam")
    mb.beam((3.6, WY, 2.44), (6.4, WY - 0.3, 1.1), 0.16, 0.18, "char")
    for x in np.arange(-7.2, 3.6, 0.125):  # openwork above the doors
        if min(abs(x - p) for p in (-7.3, -5.5, -3.65, -1.27, 1.27, 3.65)) > 0.13:
            mb.box((x, WY, 2.7), (0.05, 0.05, 0.4), "light", grain=2)
    mb.box((-1.8, WY, 2.7), (10.8, 0.05, 0.05), "light", grain=0)
    mb.box((-3.2, WY + 0.03, 3.5), (8.2, 0.05, 0.9), "plaster")
    # doors
    for k, (x, t) in enumerate(
        (
            (1.92, 0.10),
            (3.02, 0.34),
            (-1.92, 0.08),
            (-3.02, 0.2),
            (-4.1, 0.25),
            (-5.0, 0.15),
            (-5.98, 0.2),
            (-6.85, 0.3),
        )
    ):
        panel(mb, x, WY + (0.05 if k % 2 else -0.03), 1.1 if abs(x) < 3.6 else 0.92, FZ + 0.06, 2.38, 50 + k, t)
    panel(mb, 4.35, WY - 0.3, 1.0, FZ + 0.06, 2.3, 71, 0.75, m="char", tilt=0.16)
    for z in np.arange(0.72, 2.36, 0.105):
        mb.box((-0.86, WY + 0.10, z), (0.56, 0.03, 0.035), "light", grain=0)  # wooden sliding door, pushed open
    mb.box((-0.86, WY + 0.13, 1.47), (0.60, 0.04, 1.76), "planks", grain=2)
    [mb.box((x, WY + 0.11, 1.47), (0.06, 0.06, 1.78), "beam", grain=2) for x in (-1.14, -0.58)]

    def charm(x, y, z, rot, k=0):
        tw, th = 4 / TPU, 10 / TPU
        c_ = Vector((x, y, z))
        a_ = Vector((math.cos(rot), 0, math.sin(rot))) * tw / 2
        b_ = Vector((-math.sin(rot), 0, math.cos(rot))) * th / 2
        q_ = k / 2
        cm = MB("charm%d" % round(100 * x) + "_%d" % round(100 * z))
        cm.face(
            [c_ - a_ - b_, c_ + a_ - b_ + Vector((0, -0.02, 0)), c_ + a_ + b_, c_ - a_ + b_],
            [(q_, 0), (q_ + 0.5, 0), (q_ + 0.5, 1), (q_, 1)],
            "ofuda",
        )
        cm.build()

    for x, y, z, ro, k in (
        (-0.99, WY + 0.065, 1.78, 0.09, 0),
        (-0.72, WY + 0.065, 1.50, -0.14, 1),
        (-0.97, WY + 0.065, 1.08, -0.05, 1),
        (-1.27, WY - 0.13, 2.05, 0.05, 0),
        (1.28, WY - 0.13, 1.90, -0.16, 1),
    ):
        charm(x, y, z, ro, k)
    # veranda
    for k, y in enumerate(np.arange(4.36, 5.5, 0.29)):
        for x0, x1 in (
            ((-8, -2.6), (-2.6, 1.4), (1.4, 3.9)) if k % 2 else ((-8, -4.2), (-4.2, 0.3), (0.3, 2.9), (3.3, 5.2))
        ):
            mb.box(
                ((x0 + x1) / 2, y, FZ - 0.045 + rng.normal(0, 0.006)),
                (x1 - x0 - 0.02, 0.275, 0.08),
                "planks" if x1 < 2 else "char",
                (0, rng.normal(0, 0.004), 0),
                0,
            )
    mb.box((-2.2, 4.27, FZ - 0.09), (11.6, 0.12, 0.15), "beam")
    mb.beam((3.7, 4.28, FZ - 0.1), (5.6, 4.1, 0.16), 0.12, 0.14, "char")
    for x in np.arange(-7.6, 5.4, 1.27):
        mb.box((x, 4.42, 0.24), (0.16, 0.16, 0.42), "beam", grain=2)
        mb.box((x, 4.40, 0.07), (0.34, 0.32, 0.16), "stone", (0, 0, rng.normal(0, 0.3)))
    for x in (-7.3, -4.4, -1.62, 1.62):
        post(x, 4.40, FZ, 2.74, "beam", 0.19, 0.02)
        mb.box((x, 4.4, 2.68), (0.5, 0.17, 0.12), "beam")
    post(4.4, 4.4, 0.1, 1.5, "char", 0.19, 0.2)
    mb.box((-1.4, 4.40, 2.82), (12.3, 0.2, 0.2), "beam")
    mb.beam((4.6, 4.4, 2.8), (6.6, 4.2, 1.2), 0.18, 0.18, "char")
    # step stones
    mb.box((0.05, 3.86, 0.15), (1.75, 0.62, 0.32), "stone", (0, 0, 0.02))
    mb.box((0, 3.36, 0.06), (1.3, 0.46, 0.2), "stone", (0, 0, -0.04))
    # inside: straw mats, back wall of painted doors, a low lamp
    for i in range(4):
        for j in range(3):
            mb.box(
                (-2.7 + i * 1.82 - 0.03, 6.6 + j * 1.75, FZ + 0.03),
                (1.8, 1.72, 0.05),
                "tatami",
                grain=0 if (i + j) % 2 else 1,
            )
    mb.box((0, WY + 0.32, FZ + 0.03), (7.2, 0.6, 0.05), "floor", grain=0)
    for i in range(4):
        x = -2.7 + i * 1.8
        mb.box((x, 10.6, 1.5), (1.7, 0.04, 1.9), "paper")
        [mb.box((x + d, 10.56, 1.5), (0.07, 0.08, 1.95), "beam", grain=2) for d in (-0.86, 0.86)]
        mb.box((x, 10.56, 0.62), (1.76, 0.08, 0.12), "beam")
        mb.box((x, 10.56, 2.45), (1.76, 0.08, 0.12), "beam")
    mb.box((0, 10.65, 3.4), (7.6, 0.06, 1.8), "plaster")
    [mb.box((sg * 3.7, 8.1, 1.8), (0.08, 5, 2.6), "plaster") for sg in (-1, 1)]
    mb.box((-5.5, 9.2, 1.8), (3.7, 0.06, 3.2), "plaster")
    mb.box((-5.5, 7.4, FZ), (3.7, 3.6, 0.06), "floor", grain=0)
    mb.box((-7.35, 7.4, 1.8), (0.06, 3.6, 2.8), "plaster")
    mb.box((-6.3, 8.9, 1.05), (0.9, 0.4, 1.0), "char")
    for x in np.arange(-2.9, 2.95, 0.25):
        top = zr(abs(x)) - 0.22
        mb.box((x, 9.3, (3.9 + top) / 2), (0.245, 0.05, top - 3.9), "planks", grain=2)  # attic: back wall and beams
    for y_ in (7.9, 9.1):
        for sg in (-1, 1):
            P = [Vector((sg * a_, y_, zr(a_) - 0.34)) for a_ in np.linspace(0, 3.2, 7)]
            [mb.beam(a_, b_, 0.16, 0.17, "beam" if y_ < 8.5 else "char", over=0.03) for a_, b_ in zip(P, P[1:])]
    mb.box((0.2, 7.9, 4.72), (5.6, 0.17, 0.2), "beam", grain=0)
    mb.box((0.0, 7.9, 5.6), (0.17, 0.17, 1.7), "beam", grain=2)
    mb.beam((0.05, 7.9, 4.8), (1.1, 7.9, 5.55), 0.11, 0.12, "beam")
    for y in (7.2, 9.0):
        mb.box((0, y, 2.95), (7.4, 0.24, 0.28), "char", grain=0)
    mb.beam((0.2, 7.6, 2.95), (2.9, 6.6, 0.65), 0.2, 0.2, "char")  # a roof beam that fell into the room
    hx_, hy_ = 0.36, 7.9
    mb.box((hx_, hy_, 2.35), (0.05, 0.05, 1.5), "char", grain=2)
    mb.box((hx_ + 0.02, hy_, 1.80), (0.34, 0.05, 0.09), "char", (0, 0.25, 0))
    mb.box((hx_, hy_, 1.52), (0.035, 0.035, 0.3), "dark", grain=2)
    voxels(
        mb,
        ["...oo...", "..o..o..", ".o....o.", ".oooooo.", "ooooooooo", "ooooooooo", ".oooooo."],
        (hx_, hy_ + 0.2, 1.0),
        0.38,
        {"o": ("dark", 0)},
    )
    mb.box((hx_, hy_, FZ + 0.09), (1.05, 0.9, 0.14), "char")
    mb.box((hx_, hy_, FZ + 0.165), (0.8, 0.66, 0.02), "coal", grain=0)
    mb.box((1.05, 9.9, 1.0), (0.75, 0.5, 0.85), "char")
    [mb.box((1.05, 9.64, z), (0.68, 0.03, 0.03), "beam") for z in (0.8, 1.1)]
    lx, ly = -0.42, 8.2  # paper floor lamp
    for a in (-0.17, 0.17):
        for b in (-0.17, 0.17):
            mb.box((lx + a, ly + b, FZ + 0.42), (0.05, 0.05, 0.78), "char", grain=2)
    mb.box((lx, ly, FZ + 0.80), (0.42, 0.42, 0.05), "char")
    mb.box((lx, ly, FZ + 0.12), (0.42, 0.42, 0.05), "char")
    mb.box((lx, ly, FZ + 0.5), (0.3, 0.3, 0.52), "lamp")
    mb.build()
    snowcap("s_step", -0.85, 0.95, 3.58, 4.16, 0.31, 0.07, 61, 0.30)
    snowcap("s_step2", -0.62, 0.62, 3.14, 3.58, 0.16, 0.06, 63, 0.3)
    snowcap("s_v1", -8, -1.5, 4.2, 5.0, FZ, 0.14, 65, 0.22, cx=6)
    snowcap("s_v2", 1.35, 5.0, 4.2, 5.2, FZ, 0.15, 67, 0.24, cx=5)
    snowcap("s_v3", -1.5, 1.4, 4.2, 4.5, FZ, 0.07, 69, 0.5)


def extras():  # left: an old fence. right: what fell down in the fire
    r_ = np.random.default_rng(77)
    mb = MB("extras")
    n = [300]

    def cap(a, b, w, h, snow=0.10, miss=0.12):
        n[0] += 3
        M, L = frame(a, b)
        snowcap("e%d" % n[0], 0, L, -w / 2 - 0.03, w / 2 + 0.03, h / 2, snow, n[0], miss, M)

    P = []
    for k, x in enumerate(np.arange(-14.0, -3.6, 0.92)):
        y = 2.7 + 0.25 * math.sin(x * 0.8) - 0.10 * (x + 8)
        if k in (4,):
            P.append(None)
            continue
        h = 1.30 + r_.normal(0, 0.08)
        lean = r_.normal(0, 0.06) + (0.22 if k == 5 else 0)
        mb.beam((x, y, -0.1), (x + lean, y, h), 0.15, 0.15, "beam")
        snowcap("fp%d" % k, x + lean - 0.11, x + lean + 0.11, y - 0.11, y + 0.11, h, 0.09, 900 + k, 0.0)
        P.append((x + lean * 0.6, y, h))
    for z, dz in ((1.06, 0.0), (0.68, 0.0)):
        for k, (a, b) in enumerate(zip(P, P[1:])):
            if a is None or b is None or (k == 8 and z < 0.8):
                continue
            drop = -0.34 if (k == 5 and z > 0.8) else 0
            A = (a[0], a[1] - 0.09, z)
            B = (b[0] + 0.05, b[1] - 0.09, z + drop)
            mb.beam(A, B, 0.05, 0.11, "planks")
            cap(A, B, 0.07, 0.11, 0.07, 0.18)
    # a piece of roof that slid down
    o = Vector((6.2, 3.55, 0.10))
    a = Vector((0.96, 0.24, 0.10))
    b = Vector((0.02, 0.80, 0.60))
    f = lambda u, v: o + a * u + b * v + Vector((0, 0, 0.10 * math.sin(u * 1.3)))
    ins = lambda u, v: (u - 2.1 - 0.2 * math.sin(v * 5)) ** 2 / 4.6 + (v - 1.1) ** 2 / 1.5 < 1
    tiles("slab", f, 0, 4.3, 0, 2.3, ins)
    snow_on("slabsnow", f, 0, 4.3, 0, 2.3, ins, 83, 0.2, 0.62, 3, 2, 0.1)
    for t in np.arange(0.4, 4.0, 0.55):
        mb.beam(
            f(t, -0.1) - Vector((0, 0, 0.10)), f(t + r_.normal(0, 0.05), 2.5) - Vector((0, 0, 0.10)), 0.11, 0.11, "char"
        )
    for k in range(16):  # burnt beams across each other
        x, y = 8.4 + r_.normal(0, 1.5), 5.6 + r_.normal(0, 0.9)
        an = r_.uniform(0, math.pi)
        L = r_.uniform(1.4, 3.6)
        up = r_.uniform(0.0, 0.55) * L
        dx = Vector((math.cos(an) * L / 2, math.sin(an) * L * 0.35, 0))
        A = Vector((x, y, 0.10)) - dx
        B = Vector((x, y, 0.15 + up)) + dx
        w = r_.uniform(0.13, 0.24)
        mb.beam(A, B, w, w, "char")
        cap(A, B, w, w, 0.10, 0.2) if up / L < 0.4 else None
    for x, h, l in ((8.9, 2.3, 0.25), (10.3, 1.5, -0.3), (7.3, 1.2, 0.1)):
        mb.beam((x, 6.2, 0), (x + l, 6.1, h), 0.22, 0.22, "char")
        snowcap("st%d" % int(x * 10), x + l - 0.13, x + l + 0.13, 5.97, 6.23, h, 0.08, 950 + int(x), 0.0)
    # stones and lumps under the snow
    for x, y, w, h in (
        (-5.6, 1.2, 0.7, 0.35),
        (-9.4, 0.3, 1.1, 0.45),
        (4.9, 1.7, 0.6, 0.3),
        (6.9, -1.2, 1.0, 0.4),
        (-3.9, -1.7, 0.55, 0.26),
        (11.2, 1.5, 1.2, 0.5),
        (3.6, -2.9, 0.5, 0.25),
        (-11.5, 2.2, 0.9, 0.4),
    ):
        q = MB("rock")
        a_ = np.linspace(0, 2 * math.pi, 9)[:-1]
        jit = r_.uniform(0.8, 1.15, 8)
        lo = [Vector((x + w * 0.62 * math.cos(t) * j, y + w * 0.5 * math.sin(t) * j, 0.05)) for t, j in zip(a_, jit)]
        hi = [
            Vector((x + w * 0.44 * math.cos(t) * j, y + w * 0.36 * math.sin(t) * j, h + 0.10 + 0.05 * j))
            for t, j in zip(a_, jit)
        ]
        for i in range(8):
            j = (i + 1) % 8
            q.face(
                [lo[i], lo[j], hi[j], hi[i]],
                [(i * 0.1, 0), (i * 0.1 + 0.1, 0), (i * 0.1 + 0.1, h / 4), (i * 0.1, h / 4)],
                "stone",
            )
        q.face(hi, [(0.5 + 0.1 * math.cos(t), 0.5 + 0.1 * math.sin(t)) for t in a_], "stone")
        q.build()
        snowcap(
            "rk%d" % int(x * 10),
            x - w * 0.42,
            x + w * 0.42,
            y - w * 0.36,
            y + w * 0.36,
            h + 0.12,
            0.17,
            970 + int(abs(x) * 7),
            0.0,
            rag=0.6,
        )
    mb.build()


def ground():
    from PIL import Image

    x0, x1, y0, y1 = -14.0, 14.0, -7.5, 6.2
    nx, ny = int((x1 - x0) * TPU), int((y1 - y0) * TPU)
    X, Y = np.meshgrid(x0 + np.arange(nx + 1) / TPU, y0 + np.arange(ny + 1) / TPU)
    r_ = np.random.default_rng(21)
    c = lambda a: (a[:-1, :-1] + a[1:, 1:]) / 2
    xc, yc = c(X), c(Y)
    n2 = fnoise(nx + 1, ny + 1, 42, 20, 2, 2)
    n3 = fnoise(nx + 1, ny + 1, 64, 30, 8, 2)
    cx = 0.10 * np.sin(Y * 0.9 + 0.6)
    PW = 1.02
    tile = lambda n, k: np.tile(np.array(bpyimg(n)), (ny // k + 1, nx // k + 1, 1))[:ny, :nx].copy()
    n4 = fnoise(nx + 1, ny + 1, 34, 17, 11, 1)
    on = (np.abs(xc - c(cx)) < PW + 0.34 * (c(n4) - 0.5)) & (yc < 3.55)
    keep = c(n3)
    e = np.abs(xc - c(cx))
    # paving: uneven rows of flat wet slabs with a dark joint around each
    sid = np.zeros((ny + 1, nx + 1), int)
    joint = np.zeros((ny, nx), bool)
    jy = 0
    k = 1
    H_ = [0.0]
    TX = [0.0]
    TY = [0.0]
    tone = [0.8]
    ro = [90]
    X0 = [0.0]
    Y0 = [0.0]
    while jy < ny:
        rh = int(r_.integers(6, 10))
        i = int((-1.4 - x0) * TPU) + int(r_.integers(0, 6))
        joint[min(ny - 1, jy + rh - 1), :] = True
        while i < (1.45 - x0) * TPU:
            w = int(r_.integers(8, 16))
            sid[jy : jy + rh, i : i + w] = k
            joint[jy : jy + rh, i + w - 1] = True
            H_.append(float(r_.normal(0.03, 0.007)))
            TX.append(float(r_.normal(0, 0.007)))
            TY.append(float(r_.normal(0, 0.009)))
            tone.append(float(r_.uniform(0.60, 1.06)))
            ro.append(int(r_.integers(74, 112)))
            X0.append(x0 + (i + w / 2) / TPU)
            Y0.append(y0 + (jy + rh / 2) / TPU)
            for a, b in ((jy, i), (jy + rh - 2, i), (jy, i + w - 2), (jy + rh - 2, i + w - 2)):
                if r_.random() < 0.55 and a < ny:
                    joint[a, b] = True
            k += 1
            i += w
        jy += rh
    H_, TX, TY, tone, ro, X0, Y0 = map(np.array, (H_, TX, TY, tone, ro, X0, Y0))
    sc = sid[:-1, :-1]
    base = np.array([[104, 112, 142], [122, 131, 160], [90, 97, 127], [136, 145, 172]], float)
    T = base[(sid[:-1, :-1] * 5 % 4)]
    blot = np.repeat(np.repeat(r_.random((ny // 3 + 1, nx // 4 + 1)), 3, 0), 4, 1)[:ny, :nx]
    T = np.where((blot > 0.90)[..., None], T * 1.22, T)
    T = np.where((blot < 0.10)[..., None], T * 0.74, T)
    hl = np.roll(joint, -1, 0) & ~joint
    T[hl] *= 1.40
    T[joint] = np.array([30, 33, 54])
    sh = ((xc / 0.46) ** 2 + ((yc + 1.72) / 0.30) ** 2 < 1) | (
        ((xc - 0.74) / 0.25) ** 2 + ((yc + 1.78) / 0.19) ** 2 < 1
    )
    T[sh] *= 0.30
    Rg = ro[sc].astype(float)
    pud = (c(n2) * 0.6 + keep * 0.4) < 0.40
    Rg[pud] = 60
    Rg[joint] = 190
    Rg[sh] = 250
    k5 = c(fnoise(nx + 1, ny + 1, 30, 15, 23, 1))
    snowp = on & (((k5 > 0.70) & (e > 0.55)) | ((k5 > 0.84) & (e > 0.30)))
    stone = on & ~snowp
    snow = ~stone
    save_ = lambda a, n: Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)[::-1]).save(TEX + "%s.png" % n)
    save_(T, "path")
    save_(np.dstack([Rg] * 3), "path_r")
    save_(tile("snow", 128) * np.where(on, 0.92, 1.0)[..., None], "ground")
    m = mat("path", "path", spec=0.55)
    n = m.node_tree.nodes
    t = n.new("ShaderNodeTexImage")
    t.image = img("path_r")
    t.image.colorspace_settings.name = "Non-Color"
    t.interpolation = "Closest"
    m.node_tree.links.new(t.outputs["Color"], n["Principled BSDF"].inputs["Roughness"])
    mat("ground", "ground", rough=0.72, spec=0.3)
    P = np.stack([X, Y, np.full_like(X, 0.0)], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    pm = (np.abs(xc) < 1.7) & (yc < 3.7)
    lift = (sid[:-1, :-1] * 7 % 5 < 1).astype(int)
    mat("pathside", "stone", spec=0.1)
    steps("path", P, N, np.where(joint, 0, 1 + lift), pm, "path", "pathside", down=1)
    # snow: terraces cut out of square lumps, higher away from the path
    B3 = 3
    co = lambda a: np.repeat(np.repeat(a[::B3, ::B3], B3, 0), B3, 1)[:ny, :nx]
    big = fnoise(nx, ny, 11, 6, 41, 2)
    sm = fnoise(nx, ny, 60, 30, 42, 1)
    dd = np.abs(xc - c(cx)) - PW
    v = co(big * 0.55 + sm * 0.45)
    k = dd + (v - 0.5) * 1.7
    H = (
        3
        + 3 * (k > 0.16)
        + 4 * (k > 0.62)
        + 4 * (k > 1.45)
        + 4 * (k > 2.6) * (co(big) > 0.45)
        + 4 * (k > 4.4) * (co(big) > 0.52)
    )
    H = np.where(yc > 2.6, np.minimum(H, 6), H)
    H = np.where((yc < -3.6), np.minimum(H, 7), H)
    th = snowp | (on & snow)
    H = np.where(th, 1 + (cdist(th) > 2), H)
    fine = (fnoise(nx, ny, 40, 20, 43, 1) > 0.80) & ~th
    H = H + fine
    P = np.stack([X, Y, np.full_like(X, 0.055)], -1)
    steps("ground", P, N, H, snow, tex0=(5, 9))
    mb = MB("far")
    mb.face(
        [(-60, 6.2, 0.24), (60, 6.2, 0.24), (60, 60, 0.7), (-60, 60, 0.7)], [(0, 0), (15, 0), (15, 7), (0, 7)], "snow"
    )
    [
        mb.face(
            [(a, -7.5, 0.12), (b, -7.5, 0.12), (b, 6.2, 0.12), (a, 6.2, 0.12)],
            [(0, 0), (5, 0), (5, 1.6), (0, 1.6)],
            "snow",
        )
        for a, b in ((-54, -14), (14, 54))
    ]
    mb.build()


def bpyimg(n):
    from PIL import Image

    return np.asarray(Image.open(TEX + "%s.png" % n).convert("RGB")).astype(np.float32)
