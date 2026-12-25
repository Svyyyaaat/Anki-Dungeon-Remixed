# the Kitsune's place: a mossy hill full of sitting stone figures that nobody visits any more
import math, os, numpy as np
import places as Z, chunk, job, kit
from places import *
from paths import RENDER
import tex_hill  # noqa: F401 (adds her greens to the colours of the leaves)

WIDE = job.WIDE
XW = 26 if WIDE else 9
XP = 9
sm = lambda t: np.clip(t, 0, 1) ** 2 * (3 - 2 * np.clip(t, 0, 1))


class Boxes(MB):  # boxes with the pixel size of the place where they stand
    def box(s, c, size, m, rot=(0, 0, 0), grain=None, skip=()):
        p = chunk.pix(c[1], c[2])
        snap = lambda q: max(1, round(q * 16)) / 16 if max(size) > 10 * p or p <= 1 / 16 else max(1, round(q / p)) * p
        with chunk.at(p):
            MB.box(s, c, [snap(q) for q in size], m, rot, grain, skip, whole=False)


class Noise:  # smooth noise over the whole place, asked at any point
    def __init__(s, cell, seed, o=2):
        s.x0, s.y0, s.w, s.h = -32.0, -10.0, 64.0, 48.0
        s.q = 0.25 * min(1, cell)
        s.a = fnoise(int(s.w / s.q), int(s.h / s.q), s.w / cell, s.h / cell, seed, o)

    def __call__(s, x, y):
        u = np.clip((np.asarray(x, float) - s.x0) / s.q, 0, s.a.shape[1] - 1.01)
        v = np.clip((np.asarray(y, float) - s.y0) / s.q, 0, s.a.shape[0] - 1.01)
        i, j = u.astype(int), v.astype(int)
        f, g = u - i, v - j
        a = s.a
        return (a[j, i] * (1 - f) + a[j, i + 1] * f) * (1 - g) + (a[j + 1, i] * (1 - f) + a[j + 1, i + 1] * f) * g


N1, N2, N3, N4 = Noise(3.1, 3), Noise(1.25, 4), Noise(0.42, 5, 1), Noise(2.2, 9)
path = (
    lambda y: 0.34 * np.sin(np.asarray(y) * 0.42 + 0.75)
    - 0.22
    + 0.06 * np.clip(y, 0, 20) * 0.5
    + 0.23 * np.exp(-(((np.asarray(y) + 1.5) / 3.0) ** 2))
)  # the last part: she stands a little right of the middle, so that she and her tail together are centred


def lumps(x, y):
    return 0.50 * (1 - np.abs(2 * N1(x, y) - 1) * 1.5) + 0.15 * (1 - np.abs(2 * N2(x, y) - 1) * 1.4)


N5, N6, N7 = Noise(1.05, 21), Noise(0.19, 22, 1), Noise(1.7, 23)
STR = chunk.strips(-8.0, 24.0)
SA = np.array([a for a, _, _ in STR])
SP = np.array([p for _, _, p in STR])


def cell(y):
    return SP[np.clip(np.searchsorted(SA, np.asarray(y, float), "right") - 1, 0, len(SP) - 1)]


def T(
    x, y, fine=True
):  # height of the moss: a soft hill (fine=False), cut into thick steps of whole pixels (fine=True)
    x, y = np.asarray(x, float), np.asarray(y, float)
    if fine:
        p = cell(y)
        x = -XW + (np.floor((x + XW) / p) + 0.5) * p
    k = sm((y + 1.6) / 3.4) * 0.85 + 0.15 * sm((np.abs(x) - 1.2) / 1.2)
    d = np.abs(x - path(y))
    way = 1 - sm((d - 0.40) / 1.35)
    h = (
        4.9 * sm((y - 0.1) / 19.0) ** 0.86 * 1.02
        + 0.35 * sm((np.abs(x) - 1.3) / 3.0) * sm((y + 4) / 5.0)
        + 0.10
        - 0.012 * np.clip(np.abs(x) - 3, 0, 9) ** 2 * sm((y - 3) / 8)
    )
    h = h + k * (lumps(x, y) - 0.25) * (1 - 0.72 * way) - 0.05 * way
    e = sm((d - 0.44) / 0.26)
    h = h + e * np.minimum(
        0.34 * sm((N5(x, y) - 0.44) / 0.12) + 0.20 * sm((d - 1.0) / 1.3) + 0.16 * sm((N7(x, y) - 0.5) / 0.14), 0.50
    ) * (
        1 - 0.45 * sm((y - 3) / 6.0)
    )  # cushions, higher away from the steps
    if not fine:
        return h
    u = np.maximum(2, np.round(0.25 / p)) * p
    q = h + 0.055 * (N3(x, y) - 0.5) + 0.10 * (N2(x + 5, y - 3) - 0.5)
    z = np.floor(q / u + 0.5) * u + np.where(N2(x + 13, y + 6) > 0.72, p, 0.0)
    return np.where(d < 0.43 + 0.16 * (N3(x - 6, y + 2) - 0.5), np.round((h - 0.05) / p) * p, z)


def vox(name, Q, c, N, m="kgr", n=32):  # squares with one colour each and soft normals
    o = quads(name, Q, np.repeat(np.stack([(c + 0.5) / n, np.full(len(c), 0.5)], 1)[:, None], 4, 1), MAT[m])
    N = np.repeat(N[:, None], 4, 1).reshape(-1, 3)
    N = N / np.linalg.norm(N, axis=1, keepdims=True)
    o.data.polygons.foreach_set("use_smooth", np.ones(len(o.data.polygons), bool))
    o.data.normals_split_custom_set(N.tolist())
    return o


def moss(name, y0, y1, p, seed):  # one strip of the hill: tops, and walls pixel by pixel where the moss drops
    nx, ny = int(round(2 * XW / p)), max(1, int(round((y1 - y0) / p)))
    q = (y1 - y0) / ny
    r = RN(seed)
    xe = -XW + np.arange(-1, nx + 1) * p
    ye = y0 + np.arange(-1, ny + 1) * q
    X, Y = np.meshgrid(xe + p / 2, ye + q / 2)
    Yc = np.clip(Y, y0 + 1e-4, y1 - 1e-4)
    H = T(X, Yc)
    H[0] = T(X[0], Y[0]) if y0 > -7.9 else H[0]
    H[-1] = T(X[-1], Y[-1])
    B = T(X, Y, False)
    gy_, gx_ = np.gradient(B, q, p)
    I = (slice(1, -1), slice(1, -1))
    h = H[I]
    x, y = X[I], Y[I]
    on = np.abs(x) < (99 if WIDE else 0.2923 * (y + 10.15) + 1.6)
    dn = np.maximum.reduce([h - H[:-2, 1:-1], h - H[1:-1, :-2], h - H[1:-1, 2:]])
    up = np.maximum.reduce([H[2:, 1:-1] - h, H[1:-1, :-2] - h, H[1:-1, 2:] - h, H[:-2, 1:-1] - h])
    w = np.abs(x - path(y))
    t = (
        2.45
        + 1.5 * (N4(x, y) - 0.5)
        + 1.0 * (N6(x, y) - 0.5)
        + 0.7 * (N3(x + 7, y + 3) - 0.5)
        + 1.05 * (dn > p * 1.5)
        - 1.3 * (up > p * 1.5)
        + r.normal(0, 0.08, h.shape)
    )
    t = np.clip(np.round(t), 0, 5).astype(int)
    fam = np.where(N7(x - 8, y + 5) + 0.14 * (N3(x, y + 8) - 0.5) > 0.52, 6, 0)
    c = t + fam
    st = (N2(x + 11, y - 5) > 0.74) & (N3(x - 3, y) > 0.40) & (y > -2.6) | (w < 0.44) & (N3(x + 2, y + 9) > 0.62)
    c = np.where(
        st,
        24
        + np.clip(np.round(1.2 + 0.8 * (dn > p * 1.5) - 1.0 * (up > p * 1.5) + r.normal(0, 0.5, h.shape)), 0, 3).astype(
            int
        ),
        c,
    )
    c = np.where(
        (r.random(h.shape) < 0.004 + 0.012 * (N2(x - 9, y + 4) > 0.60) * (y < 6)), 30 + (r.random(h.shape) < 0.4), c
    )
    j, i = np.nonzero(on)
    x0, x1, y0_, y1_, z = xe[i + 1], xe[i + 1] + p, ye[j + 1], ye[j + 1] + q, h[j, i]
    V = [np.stack([np.stack(a, -1) for a in ((x0, y0_, z), (x1, y0_, z), (x1, y1_, z), (x0, y1_, z))], 1)]
    C = [c[j, i]]
    NN = [np.stack([-gx_[I][j, i] * 0.8, -gy_[I][j, i] * 0.8, np.ones(len(j))], -1)]
    for dj, di in ((-1, 0), (0, -1), (0, 1)):
        nb = H[1 + dj : 1 + dj + ny, 1 + di : 1 + di + nx]
        cnt_ = np.round((h - nb) / p + 0.3 * (dj != 0) * ((np.arange(ny) == 0)[:, None])).astype(int)
        j, i = np.nonzero(on & (cnt_ > 0))
        if not len(j):
            continue
        cc = np.minimum(cnt_[j, i], 14)
        k = np.arange(cc.sum()) - np.repeat(np.cumsum(cc) - cc, cc)
        a = np.repeat(np.arange(len(j)), cc)
        jj, ii = j[a], i[a]
        z = h[jj, ii] - k * p
        X0, X1, Y0, Y1 = xe[ii + 1], xe[ii + 1] + p, ye[jj + 1], ye[jj + 1] + q
        if dj:
            A, B_ = (X0, Y0), (X1, Y0)
        elif di < 0:
            A, B_ = (X0, Y1), (X0, Y0)
        else:
            A, B_ = (X1, Y0), (X1, Y1)
        V.append(np.stack([np.stack(v, -1) for v in ((*A, z - p), (*B_, z - p), (*B_, z), (*A, z))], 1))
        fr = 1 + (r.random(h.shape) < 0.45)[jj, ii] + (r.random(h.shape) < 0.18)[jj, ii]
        f = fam[jj, ii]
        tt = np.where(
            st[jj, ii],
            24 + np.clip(1 - (k > 0) + (r.random(len(k)) < 0.3), 0, 3),
            np.where(
                k == 0,
                f + np.clip(t[jj, ii] - 1, 1, 4),
                np.where(
                    k < fr,
                    f + 1 + (r.random(len(k)) < 0.35),
                    np.where((k >= 3) & (r.random(len(k)) < 0.5), 28, f + (r.random(len(k)) < 0.25)),
                ),
            ),
        )
        C.append(tt)
        NN.append(np.tile([[di * 1.0, dj * 1.0, 0.38]], (len(k), 1)))
    vox("g_" + name, np.concatenate(V), np.concatenate(C).astype(int), np.concatenate(NN))


BU = []


def bush(name, x, y, s, seed, fam=12, z=None, tall=1.0):  # a round bush out of small bunches of leaves, as little cubes
    r = RN(seed)
    p = chunk.pix(y, float(T(x, y, False)) + 0.4)
    z = float(T(x, y)) - 0.04 if z is None else z
    g = np.arange(-int(1.15 * s / p) - 1, int(1.15 * s / p) + 2) * p
    gz = np.arange(0, int(1.6 * s * tall / p) + 3) * p + p / 2
    G = np.stack(np.meshgrid(g, g * 1.0, gz, indexing="ij"), -1)
    D = np.full(G.shape[:3], 9.0)
    W = np.zeros(G.shape[:3], int)
    K = int(r.integers(9, 14))
    br = []
    NM = np.zeros(G.shape)
    for b in range(K):
        a, e = r.uniform(0, 6.283), r.uniform(0, 1) ** 0.6
        c = np.array(
            [
                math.cos(a) * e * 0.68 * s,
                math.sin(a) * e * 0.50 * s,
                (0.30 + 0.66 * (1 - e * e) * r.uniform(0.7, 1.05)) * s * tall,
            ]
        )
        q = r.uniform(0.28, 0.42) * s * np.array([1.1, 1.0, 0.92])
        d = (((G - c) / q) ** 2).sum(-1) ** 0.5
        m = d < D
        D = np.where(m, d, D)
        W = np.where(m, b, W)
        NM = np.where(m[..., None], (G - c) / q, NM)
        br.append(r.normal(0, 0.5))
    n = fn3(D.shape, 1.7, r)
    O = D + 0.42 * (n - 0.5) < 1.0
    far = p > 0.075
    O &= ~((D > 0.74) & (r.random(D.shape) < (0.0 if far else 0.09)))
    Op = np.pad(O, 1)
    h_ = G[..., 2] / (1.35 * s * tall)
    L = (
        0.55
        + 2.3 * h_
        + 1.25 * NM[..., 2]
        + np.array(br)[W] * 0.7
        + (0.45 if far else 0.9) * (n - 0.5)
        - (0.2 if far else 1.2) * np.clip(0.78 - D, 0, 0.4) * 2.5
        + r.normal(0, 0.05 if far else 0.12, D.shape)
        - 0.35 * far
    )
    ci = fam + np.clip(np.round(L), 0, 5).astype(int)
    V = []
    C = []
    NN = []
    for ax, sg in ((2, 1), (1, -1), (0, -1), (0, 1)):
        sl = [slice(1, -1)] * 3
        sl[ax] = slice(2, None) if sg > 0 else slice(0, -2)
        a, b, c = np.nonzero(O & ~Op[tuple(sl)])
        P = G[a, b, c]
        o = np.zeros(3)
        o[ax] = sg * p / 2
        u = np.zeros(3)
        v = np.zeros(3)
        u[1 if ax == 0 else 0] = p / 2
        v[1 if ax == 2 else 2] = p / 2
        Q = P[:, None] + o + np.stack([-u - v, u - v, u + v, -u + v])[None]
        V.append(Q)
        C.append(ci[a, b, c])
        nn = np.tile([[0, 0, 0.55]], (len(a), 1)) + NM[a, b, c] * 0.8 + o / p * 0.9
        NN.append(nn)
    V = np.concatenate(V) + np.array([x, y, z])
    return vox("bush_" + name, V, np.concatenate(C), np.concatenate(NN))


# ---- figures
def ell(p, c, r):
    return (((p - np.array(c, float)) / np.array(r, float)) ** 2).sum(-1) < 1


def cap(p, a, b, r):
    a, b = np.array(a, float), np.array(b, float)
    d = b - a
    t = np.clip(((p - a) @ d) / (d @ d), 0, 1)
    return ((p - a - t[..., None] * d) ** 2).sum(-1) < r * r


FIGS = []


def figure(name, x, y, s, yaw, seed, head=True, pose=0, tail=False, z=None, tilt=0.0, green=0.0):
    r = RN(seed)
    p = chunk.pix(y, T(x, y, False) + 0.5)
    p = p * (0.80 if p > 1 / 16 + 1e-6 else 1)
    q = p / s  # size of one little cube, in the figure's own measure
    ex = 1.0 if tail else 0.62
    gx = np.arange(-int(ex / q) - 1, int(ex / q) + 2) * q
    gy = np.arange(-0.60, 0.62 + (0.5 if tail else 0), q)
    gz = np.arange(-0.40, 1.42, q) + q / 2
    G = np.stack(np.meshgrid(gx, gy, gz, indexing="ij"), -1)
    hx_, hy_ = round(r.uniform(-0.04, 0.04) / q) * q, r.uniform(-0.05, 0.01)
    O = (
        (((G[..., 0] / 0.46) ** 2 + ((G[..., 1] + 0.06) / 0.37) ** 2 < 0.86) & (G[..., 2] < 0.12))
        | ell(G, (0, -0.05, 0.13), (0.47, 0.37, 0.19))
        | ell(G, (-0.29, -0.20, 0.12), (0.21, 0.21, 0.15))
        | ell(G, (0.29, -0.20, 0.12), (0.21, 0.21, 0.15))
        | ell(G, (0, 0.07, 0.38), (0.25, 0.21, 0.30))
        | ell(G, (0, 0.06, 0.56), (0.30, 0.17, 0.13))
    )
    el = {
        0: ((-0.33, -0.07, 0.32), (-0.07, -0.27, 0.27), (0.33, -0.07, 0.32), (0.07, -0.27, 0.27)),
        1: ((-0.35, -0.10, 0.30), (-0.27, -0.28, 0.24), (0.35, -0.10, 0.30), (0.27, -0.28, 0.24)),
        2: ((-0.30, -0.18, 0.30), (-0.13, -0.22, 0.70), (0.33, -0.07, 0.32), (0.07, -0.27, 0.27)),
        3: ((-0.26, -0.16, 0.42), (-0.03, -0.29, 0.50), (0.26, -0.16, 0.42), (0.03, -0.29, 0.50)),
    }[pose]
    for sg, a, b in ((-1, el[0], el[1]), (1, el[2], el[3])):
        O |= cap(G, (sg * 0.29, 0.04, 0.54), a, 0.095) | cap(G, a, b, 0.082)
    O |= cap(G, (0, 0.05, 0.60), (hx_ * 0.5, 0.03, 0.76), 0.11 if head else 0.10) & (
        (G[..., 2] < 0.75 + 0.05 * np.sin(G[..., 0] * 30 + seed)) | head
    )
    if head:
        hc = (hx_, hy_, 0.90)
        O |= (
            ell(G, hc, (0.238, 0.225, 0.232))
            | ell(G, (hx_ - 0.225, hy_ + 0.02, 0.86), (0.045, 0.06, 0.075))
            | ell(G, (hx_ + 0.225, hy_ + 0.02, 0.86), (0.045, 0.06, 0.075))
        )
    if tail:  # her head: fox ears, one of them chipped, and nothing where the face was
        O |= (
            cap(G, (0, 0.05, 0.60), (0, 0.02, 0.80), 0.12)
            | ell(G, (0, -0.02, 0.93), (0.27, 0.235, 0.21))
            | ell(G, (0, -0.09, 0.82), (0.17, 0.20, 0.15))
        )
        z_ = G[..., 2]
        for sg, top in ((-1, 1.40), (1, 1.25)):
            w_ = np.clip((1.36 - z_) / 0.36, 0, 1) * 0.15 + 0.012
            O |= (
                (np.abs(G[..., 0] - sg * (0.155 + 0.12 * (z_ - 1.0))) < w_)
                & (np.abs(G[..., 1] + 0.01) < 0.085)
                & (z_ > 0.93)
                & (z_ < min(top, 1.36))
            )
    if tail:  # what is left of a fox: a big tail beside the back
        pts = [
            (0.20, 0.26, 0.10),
            (0.50, 0.30, 0.14),
            (0.74, 0.30, 0.34),
            (0.80, 0.28, 0.62),
            (0.70, 0.26, 0.86),
            (0.62, 0.26, 1.0),
        ]
        rad = [0.12, 0.19, 0.24, 0.235, 0.17, 0.09]
        for a, b, r0, r1 in zip(pts, pts[1:], rad, rad[1:]):
            for t_ in np.linspace(0, 1, 6):
                O |= ell(G, np.array(a) * (1 - t_) + np.array(b) * t_, (r0 * (1 - t_) + r1 * t_,) * 3)
    bite = (r.random(3) - 0.5) * np.array([0.7, 0.4, 0.5]) + np.array([0, 0.0, 0.6])
    r.random() < 0.3 and not tail and O.__iand__(
        ~ell(G, bite + np.sign(bite[0]) * np.array([0.30, 0, 0]), (0.11, 0.12, 0.12))
    )
    f = O.astype(np.float32)

    for ax in range(3):
        f = np.apply_along_axis(lambda v: np.convolve(np.pad(v, 3), K_, "same")[3:-3], ax, f)
    g = -np.stack(np.gradient(f), -1)
    g /= np.linalg.norm(g, axis=-1, keepdims=True) + 1e-6
    F = np.pad(O, 1)
    ca, sa = math.cos(yaw), math.sin(yaw)
    zz = (T(x, y, False) - 0.04) if z is None else z
    V = []
    U = []
    NN = []
    FIGS.append((x, y, s, zz))
    nz = r.random(O.shape)
    big = fn3(O.shape, 3.2, r)
    eye = gz[np.argmin(np.abs(gz - 0.905))]
    r0 = r.random()
    for ax in range(3):
        for sg in (-1, 1):
            if ax == 2 and sg < 0:
                continue
            sh = [slice(1, -1)] * 3
            sh[ax] = slice(2, None) if sg > 0 else slice(0, -2)
            i, j, k = np.nonzero(O & ~F[tuple(sh)])
            if not len(i):
                continue
            C = np.stack([gx[i], gy[j], gz[k]], 1)
            n = np.zeros((len(i), 3))
            n[:, ax] = sg
            m = 0.78 * g[i, j, k] + 0.22 * n
            m /= np.linalg.norm(m, axis=1, keepdims=True)
            b, d = [(1, 2), (2, 0), (0, 1)][ax]
            Q = []
            for u, v in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                w = C.copy()
                w[:, ax] += sg * q / 2
                w[:, b] += u * q / 2
                w[:, d] += v * q / 2
                Q.append(w)
            Q = Q if sg > 0 else Q[::-1]
            Q = np.stack(Q, 1)
            mo = (
                m[:, 2] * 0.50
                + big[i, j, k] * 1.10
                + (nz[i, j, k] - 0.5) * 0.26
                + green
                + 0.34 * (0.42 - C[:, 2])
                + 0.30 * (C[:, 2] < 0.10)
                - (0.30 if head or tail else 0.0) * (C[:, 2] > 0.70)
            )
            L = m[:, 2] * 0.6 - m[:, 1] * 0.25 + m[:, 0] * 0.15
            c = np.where(
                mo > 0.86,
                np.clip(np.round(10.1 + 1.6 * L + (nz[i, j, k] - 0.5) * 1.7), 8, 13),
                np.clip(np.round(2.0 + 1.5 * L + (nz[i, j, k] - 0.5) * 1.3), 0, 5),
            ).astype(int)
            if head:  # closed eyes, nose, a little smile: only what is seen from the front
                di = np.round((C[:, 0] - hx_) / q).astype(int)
                kz = np.round((C[:, 2] - eye) / q).astype(int)
                fr = (n[:, 1] < -0.5) & (C[:, 2] > 0.70)
                hd = C[:, 2] > 0.70
                c = np.where(hd & (c < 6), np.clip(c + 1, 1, 5), c)
                fine = 0.238 / q > 3.3
                for j_, k_, col in FACE[0 if fine else 1] + (MOUTH[int(r0 * 4)] if fine else []):
                    c = np.where(fr & (di == j_) & (kz == k_), col, c)
            if not head and not tail:
                c = np.where((C[:, 2] > 0.70) & (np.abs(C[:, 0]) < 0.14) & (n[:, 2] > 0.5), 4, c)
            if tail:
                hd = C[:, 2] > 0.70
                c = np.where(hd & (C[:, 0] < 0.4) & (c < 6), np.clip(c + 1, 2, 5), c)
                c = np.where(
                    hd
                    & (C[:, 0] < 0.4)
                    & (C[:, 2] > 1.05)
                    & (C[:, 2] < 1.17)
                    & (np.abs(np.abs(C[:, 0]) - 0.17) < q * 0.6)
                    & (n[:, 1] < -0.5),
                    1,
                    c,
                )
            if tail:
                c = np.where((C[:, 0] > 0.4) & (C[:, 2] > 0.88), 4 + (nz[i, j, k] > 0.6), c)
            W = Q * s
            W = np.stack([W[..., 0] * ca - W[..., 1] * sa + x, W[..., 0] * sa + W[..., 1] * ca + y, W[..., 2] + zz], -1)
            V.append(W)
            U.append(np.repeat(np.stack([(c + 0.5) / 16, np.full(len(c), 0.5)], 1)[:, None], 4, 1))
            NN.append(
                np.repeat(
                    np.stack([m[:, 0] * ca - m[:, 1] * sa, m[:, 0] * sa + m[:, 1] * ca, m[:, 2]], 1)[:, None], 4, 1
                )
            )
    o = quads("fig_" + name, np.concatenate(V), np.concatenate(U), MAT["kpal"])
    N = np.concatenate(NN).reshape(-1, 3)
    o.data.polygons.foreach_set("use_smooth", np.ones(len(o.data.polygons), bool))
    o.data.normals_split_custom_set([tuple(v) for v in N])
    return zz


GONE = (5,)  # the headless one right behind her statue
K_ = np.array([1, 3, 5, 3, 1], float)
K_ /= K_.sum()
FACE = (
    [
        (-3, 0, 6),
        (-2, 0, 6),
        (2, 0, 6),
        (3, 0, 6),
        (0, -1, 5),
        (0, -2, 5),
        (-3, 1, 4),
        (-2, 1, 5),
        (2, 1, 5),
        (3, 1, 4),
    ],
    [(-1, 0, 1), (1, 0, 1), (0, -1, 5)],
)
MOUTH = (
    [(-1, -3, 0), (0, -3, 0), (1, -3, 0), (-2, -2, 1), (2, -2, 1)],
    [(-1, -3, 0), (0, -3, 0), (1, -3, 0)],
    [(-1, -3, 1), (0, -3, 1), (1, -3, 1), (-2, -2, 2), (2, -2, 2)],
    [(0, -3, 6), (-1, -3, 1), (1, -3, 1)],
)


def fn3(sh, c, r):  # soft blotches in space
    n = [int(s / c) + 3 for s in sh]
    a = r.random(n)
    for ax, s in enumerate(sh):
        t = np.linspace(0, n[ax] - 2.001, s)
        i = t.astype(int)
        f = t - i
        f = f * f * (3 - 2 * f)
        e = [1, 1, 1]
        e[ax] = s
        f = f.reshape(e)
        a = np.take(a, i, ax) * (1 - f) + np.take(a, i + 1, ax) * f
    return a


def kitsune():
    gx, gy = np.meshgrid(np.linspace(-26, 26, 417), np.linspace(-8, 30, 305))
    file = RENDER + "ground_%d.npz" % os.getpid()
    np.savez(file, T=T(gx, gy, False).astype(np.float32))
    os.replace(file, RENDER + "ground.npz")  # for the fog
    mat("kpal", "k_pal", rough=0.95, spec=0.05)
    mat("kgr", "k_pal2", rough=0.95, spec=0.05)
    mat("kstone", "h_dstone", tint=(1.0, 1.14, 0.92), emit=0.01)
    EA["kstone"] = 0.10
    EB["kstone"] = 0.0
    mat("kbark", "h_barkm", tint=(0.40, 0.66, 0.52))
    q = RN(77)
    for k, (a, b, p) in enumerate(STR):
        moss("%d" % k, a, b, p, 50 + k)
    # worn steps up the hill, half under the moss
    mb = Boxes("way")
    for i in range(26):
        y = -5.6 + i * 0.74
        x = float(path(y)) + q.uniform(-0.05, 0.05)
        w = q.uniform(0.62, 0.86)
        if i in (9, 15, 20):
            continue
        mb.box(
            (x, y, float(T(x, y, False)) + (0.0 if y < 0.3 else 0.05)),
            (w, q.uniform(0.40, 0.50), 0.16),
            "kstone",
            (q.uniform(-0.03, 0.03), q.uniform(-0.05, 0.05), q.uniform(-0.16, 0.16)),
        )
        if q.random() < 0.5 and y < 8:
            mb.box(
                (x + q.choice((-1, 1)) * (w * 0.5 + 0.16), y + q.uniform(-0.1, 0.1), float(T(x, y, False)) - 0.03),
                (0.22, 0.26, 0.16),
                "kstone",
                (0, 0, q.uniform(-0.4, 0.4)),
            )
    mb.build()
    # the figures: a few by hand near her, the rest over the hill with some distance between them
    S = [
        (1.48, -0.15, 1.0, -0.22, 12, True, 0),
        (-1.62, -0.15, 0.90, 0.40, 11, True, 0),
        (1.75, 2.5, 0.98, -0.25, 16, True, 1),
        (1.17, -3.25, 0.84, -0.42, 18, True, 0),
        (-1.32, -3.5, 0.80, 0.50, 21, False, 1),
        (1.05, 1.25, 0.84, -0.30, 24, True, 3),
        (2.55, 0.95, 0.95, -0.35, 25, False, 0),
    ]
    for i, (x, y, s, a, sd, h, po) in enumerate(S):
        figure("n%d" % i, x, y, s, a, sd, h, po, green=0.05)
    figure("own", -1.48, 1.75, 1.22, 0.14, 31, False, 0, tail=True, green=-0.03)
    S.append((-1.5, 1.9, 1.6, 0, 0, 0, 0))
    S.append((-0.7, 2.6, 1.6, 0, 0, 0, 0))
    S.append((-2.6, 2.6, 1.0, 0, 0, 0, 0))
    D = [(s[0], s[1]) for s in S]
    n = 0
    for t in range(9000):
        y = 1.6 + 16.0 * q.random() ** 0.80
        x = q.uniform(-min(XP - 1, 0.36 * (y + 10.15) + 1), min(XP - 1, 0.36 * (y + 10.15) + 1))
        mind = 1.06 + 0.020 * y
        if y < 5.4 and -0.185 < x / (y + 10.15) < -0.028:
            continue  # nobody right behind her own statue
        if abs(x - path(y)) < 0.70 or min(math.hypot(x - a, (y - b) * 0.8) for a, b in D) < mind:
            continue
        D.append((x, y))
        a_ = (
            x,
            y,
            q.uniform(0.80, 0.98),
            q.normal(0, 0.42) - x * 0.05,
            200 + n,
            q.random() > 0.20,
            int(q.choice(4, p=[0.42, 0.28, 0.16, 0.14])),
        )
        k_ = dict(tilt=q.uniform(-1, 1), green=q.uniform(-0.10, 0.16))
        if n in GONE:
            FIGS.append(
                (x, y, a_[2], float(T(x, y, False)) - 0.04)
            )  # nobody sits there any more, everything else stays where it was
        else:
            figure("f%d" % n, *a_, **k_)
        n += 1
        if n >= 130:
            break
    for i, (x, y, s_) in enumerate(((-2.3, 16.6, 1.30), (-0.75, 18.0, 1.35), (1.75, 17.2, 1.35), (3.1, 15.4, 1.2))):
        figure("t%d" % i, x, y, s_, q.normal(0, 0.3), 900 + i, i != 2, i % 3, green=-0.1)
    print("figures", n + len(S))
    # what grows between them. Nothing may cover a face, her statue, the steps or her
    FZ = lambda x, y: float(T(x, y)) - 0.02
    HD = [(x, y, 0.16 * s_, z_) for x, y, s_, z_ in FIGS]
    CZ_ = 3.4 + Z.GZ["kitsune"] - 0.12

    def ok(x, y, w_, h_, gap=0.0):
        if abs(x - path(y)) < 0.50 + w_ * 0.8 + gap:
            return False
        z = float(T(x, y, False))
        d = y + 10.15
        if y < -1.3 and abs(x / d - 0.0) < (0.85 + w_) / 8.65 and (z + h_ - CZ_) / d > (0.10 - CZ_) / 8.65:
            return False  # her
        for a, b, r_, fz in HD:
            if math.hypot(x - a, y - b) < w_ * 0.8 + 0.22:
                return False
            if b < y and h_ < 0.45 and abs(x / d - a / (b + 10.15)) * d < r_ * 3.2 + w_ and y - b < 3.0:
                return False  # nothing small peeking out from behind a figure
            if (
                b > y
                and abs(x / d - a / (b + 10.15)) * d < w_ + r_ * 1.3
                and (z + h_ - CZ_) / d > (fz + 0.24 - CZ_) / (b + 10.15)
            ):
                return False
        return True

    w = RN(61)
    nb = 0
    BP = []
    near = lambda x, y: min(math.hypot(x - a, y - 0.25 - b) for a, b, _, _ in HD)
    for t in range(6000):
        y = -5.2 + 14.5 * w.random() ** 0.9
        x = w.uniform(-1, 1) * min(XP - 1, 0.2106 * (y + 10.15) + 0.7)
        s_ = w.uniform(0.20, 0.46) * (1 + 0.02 * max(y, 0))
        if not ok(x, y, s_ * 0.95, s_ * 1.35) or any(
            math.hypot(x - a, (y - b) * 0.8) < (s_ + c) * 0.72 for a, b, c in BP
        ):
            continue
        if y < 8 and near(x, y) > 1.1 and w.random() < 0.75:
            continue  # they lean on the figures, the moss between stays open
        BP.append((x, y, s_))
        bush("%d" % nb, x, y, s_, 700 + nb, 18 if w.random() < 0.38 else 12, tall=w.uniform(0.8, 1.1))
        nb += 1
        if nb >= 54:
            break
    for i, (x, y, s_, f) in enumerate(
        (
            (-2.35, -2.9, 0.52, 12),
            (2.25, -2.3, 0.46, 18),
            (-2.75, 1.1, 0.62, 12),
            (2.75, 2.0, 0.58, 12),
            (0.72, 2.55, 0.30, 18),
            (-0.72, 3.1, 0.30, 12),
            (-1.5, -4.4, 0.34, 18),
            (-1.95, -1.5, 0.36, 12),
            (1.95, 0.35, 0.36, 18),
            (-0.95, 0.55, 0.22, 18),
            (1.0, -0.45, 0.22, 12),
        )[:11]
    ):
        if ok(x, y, s_ * 0.9, s_ * 1.1):
            BP.append((x, y, s_))
            bush("h%d" % i, x, y, s_, 790 + i, f)
            nb += 1
    w = RN(161)
    m_ = 0  # more at the sides, which only wider pictures show
    for t in range(4000):
        y = -5.2 + 14.5 * w.random() ** 0.9
        d_ = y + 10.15
        x = w.uniform(0.2106 * d_ + 0.75, 0.2923 * d_ + 0.9) * w.choice((-1, 1))
        s_ = w.uniform(0.22, 0.48) * (1 + 0.02 * max(y, 0))
        if not ok(x, y, s_ * 0.95, s_ * 1.35) or any(
            math.hypot(x - a, (y - b) * 0.8) < (s_ + c) * 0.72 for a, b, c in BP
        ):
            continue
        BP.append((x, y, s_))
        bush("s%d" % m_, x, y, s_, 860 + m_, 18 if w.random() < 0.38 else 12, tall=w.uniform(0.8, 1.1))
        m_ += 1
        if m_ >= 20:
            break
    nb += m_
    cnt = 0
    for names, k, sd, (ya, yb), h_, sc in (
        (("k_blade0", "k_blade1", "k_blade2", "k_tuft0", "k_tuft1", "k_tuft2"), 84, 7, (-5.2, 8.0), 0.45, (0.6, 0.95)),
        (("k_fern3", "k_fern4", "k_fern0", "k_fern1", "k_fern2"), 24, 6, (-4.8, 6.0), 0.65, (0.6, 0.9)),
        (("k_sprout",), 14, 8, (-5, 2.0), 0.2, (0.8, 1.0)),
        (("k_flow0", "k_flow1"), 9, 9, (-4.2, -0.2), 0.2, (0.8, 0.9)),
        (("k_shr0", "k_shr1"), 5, 10, (-4.0, -0.4), 0.2, (0.8, 0.9)),
    ):
        w = RN(sd)
        g = 0
        for i in range(k * 8):
            y = ya + (yb - ya) * w.random() ** 0.85
            x = w.uniform(-1, 1) * min(XP - 1, 0.2106 * (y + 10.15) + 0.5)
            gr = float(N7(x * 1.0 + 3, y - 4))
            n = names[int(w.integers(len(names)))]
            h2 = kit.img(n).size[1] / 16 * sc[1]
            hw = kit.img(n).size[0] / 32
            if gr < (0.50 if h_ > 0.3 else 0.44) and w.random() < 0.92:
                continue  # in groups
            if y < -2.3 and 0.5 < x < 2.0 and h_ > 0.3:
                continue  # the ledge in front stays open
            if not ok(x, y, hw * 0.7, h2, -0.12) or any(math.hypot(x - a, y - b) < c * 0.8 for a, b, c in BP):
                continue
            if h_ > 0.3 and float(T(x, y + 0.10)) - float(T(x, y)) < 0.12 and w.random() < 0.55:
                continue  # mostly at the foot of a ledge
            fl, sc_ = w.random() < 0.5, w.uniform(*sc)
            g += 1
            cnt += 1
            if y < 3.4 or n[:6] not in ("k_blad", "k_tuft"):
                spr(
                    n, x, y, FZ(x, y), flip=fl, scale=sc_, trans=0.4, emit=1.0
                )  # far away, grass is only a few big squares
            if g >= k:
                break
    w = RN(162)
    m_ = 0
    for i in range(2500):
        y = -5.2 + 12.0 * w.random() ** 0.85
        d_ = y + 10.15
        x = w.uniform(0.2106 * d_ + 0.5, 0.2923 * d_ + 0.6) * w.choice((-1, 1))
        n = ("k_blade0", "k_blade1", "k_tuft0", "k_tuft2", "k_fern3", "k_fern4")[int(w.integers(6))]
        sc = w.uniform(0.6, 0.92)
        if not ok(x, y, kit.img(n).size[0] / 32 * 0.7, kit.img(n).size[1] / 16 * sc, -0.12) or any(
            math.hypot(x - a, y - b) < c * 0.8 for a, b, c in BP
        ):
            continue
        fl = w.random() < 0.5
        m_ += 1
        if y < 3.4 or "fern" in n:
            spr(n, x, y, FZ(x, y), flip=fl, scale=sc, trans=0.4, emit=1.0)
        if m_ >= 34:
            break
    print("bushes", nb, "plants", cnt + m_)
    for n in (
        "k_tuft0",
        "k_tuft1",
        "k_tuft2",
        "k_fern0",
        "k_fern1",
        "k_fern2",
        "k_fern3",
        "k_fern4",
        "k_blade0",
        "k_blade1",
        "k_blade2",
        "k_sprout",
        "k_flow0",
        "k_flow1",
        "k_shr0",
        "k_shr1",
    ):
        EA["sp_" + n] = 0.30
        EB["sp_" + n] = 0.0
    # old trees on the top and at the sides
    TREES = [
        (-4.3, 17.6, 0.50, 0.03),
        (-2.55, 19.2, 0.26, -0.05),
        (-0.95, 20.2, 0.15, 0.06),
        (1.35, 21.0, 0.13, -0.05),
        (3.0, 18.6, 0.30, -0.05),
        (4.8, 17.2, 0.55, -0.06),
        (-6.2, 14.6, 0.62, 0.05),
        (6.3, 13.6, 0.66, -0.07),
        (-3.75, 9.4, 0.44, 0.05),
        (4.75, 8.6, 0.50, -0.08),
        (-1.7, 22.8, 0.16, 0.03),
        (3.9, 22.0, 0.24, 0.02),
        (-3.6, 22.4, 0.26, -0.02),
        (5.6, 20.5, 0.5, 0.0),
        (-5.6, 20.8, 0.5, 0.02),
    ]
    for i, (x, y, r, l) in enumerate(TREES):
        trunk(
            "tr%d" % i,
            x,
            y,
            r,
            13.0,
            130 + i,
            "kbark",
            lean=(l, q.uniform(-0.02, 0.01)),
            z=float(T(x, y, False)) - 0.25,
        )
    for i in range(7):
        x = q.uniform(-XP - 6, XP + 6)
        y = q.uniform(23, 34)
        trunk(
            "tf%d" % i,
            x,
            y,
            q.uniform(0.12, 0.28),
            15.0,
            180 + i,
            "kbark",
            sides=7,
            lean=(q.uniform(-0.06, 0.06), 0),
            z=4.6,
        )
    mb = Boxes("br")
    for a, b, w in (
        ((-3.3, 9.3, 7.0), (-1.5, 8.7, 8.4), 0.20),
        ((-1.55, 8.7, 8.35), (-0.3, 8.4, 8.9), 0.13),
        ((-3.25, 9.3, 6.2), (-2.1, 9.0, 6.7), 0.12),
        ((4.1, 8.5, 6.6), (2.6, 8.1, 8.1), 0.22),
        ((2.65, 8.1, 8.05), (1.4, 7.9, 8.5), 0.13),
        ((4.2, 8.5, 5.6), (3.2, 8.3, 6.1), 0.12),
    ):
        mb.beam(a, b, w, w, "kbark")
    mb.build()
    put = lambda n, x, y, z, sc, f: (
        spr(n, x, y, z, flip=f, scale=sc, trans=0.5, emit=1.0),
        EA.__setitem__("sp_" + n, 0.40 if n.endswith("_m") else 1.0),
        EB.__setitem__("sp_" + n, 0.0),
    )
    w = RN(23)
    for n, x, y, z, sc in (
        ("d", -2.3, 8.2, 7.3, 1.1),
        ("e", -1.2, 8.3, 8.0, 0.95),
        ("d", -0.2, 8.0, 8.6, 0.9),
        ("d", 2.9, 7.8, 7.4, 1.1),
        ("e", 1.9, 7.7, 8.1, 0.9),
        ("d", 0.9, 7.6, 8.7, 0.9),
        ("e", -3.3, 8.6, 6.1, 0.8),
        ("e", 3.9, 8.0, 5.9, 0.8),
        ("l", -1.75, 8.1, 7.2, 0.5),
        ("l", 2.35, 7.6, 7.5, 0.5),
        ("d", -3.6, 7.9, 8.3, 1.3),
        ("d", 4.1, 7.5, 8.4, 1.3),
    ):
        put("h_cr_" + n, x, y, z - 1.3, sc, w.random() < 0.5)
    for i in range(74):  # crowns behind, a gap of light in the middle
        y = w.uniform(13.5, 25)
        x = w.uniform(-0.30 * (y + 8), 0.30 * (y + 8))
        z = w.uniform(6.6, 14.0) if w.random() < 0.8 else 4.6 + w.uniform(0, 1.2)
        mid = abs(x - 0.45) < 2.2 + 0.075 * y and z < 11.5
        if mid and w.random() < 0.72:
            continue
        put(
            "h_cr_" + ("m" if mid and w.random() < 0.5 else "del"[int(w.choice(3, p=[0.36, 0.42, 0.22]))]),
            x,
            y,
            max(z, 7.2) if mid else z,
            w.uniform(0.6, 0.9) if mid else w.uniform(1.0, 1.5),
            w.random() < 0.5,
        )
    for k, (fx, f) in enumerate(
        (
            (0.03, 0.262),
            (0.10, 0.25),
            (0.16, 0.258),
            (0.215, 0.245),
            (0.245, 0.215),
            (0.26, 0.19),
            (0.32, 0.187),
            (0.375, 0.165),
            (0.42, 0.142),
            (0.48, 0.125),
            (0.56, 0.115),
            (0.62, 0.135),
            (0.665, 0.155),
            (0.73, 0.176),
            (0.79, 0.185),
            (0.82, 0.215),
            (0.86, 0.25),
            (0.92, 0.262),
            (0.97, 0.27),
        )
    ):  # small bunches that make the edge of the leaves uneven
        y = 8.3 - 0.05 * k % 0.3
        put(
            "h_cr_" + "edeled"[k % 6],
            (fx - 0.5) * 2 * 3.87 + w.uniform(-0.1, 0.1),
            y,
            3.4 + 18.4 * ((0.5 - f) * 0.9123 - 0.1354) - 0.25 + w.uniform(-0.15, 0.10),
            w.uniform(0.24, 0.36),
            k % 2 > 0,
        )
    for i in range(11):  # pale leaves far away, where the light comes through
        y = w.uniform(26, 34)
        x = w.uniform(-0.34 * (y + 8), 0.34 * (y + 8))
        z = w.uniform(7.0, 17.0)
        put("h_cr_m", x, y, z, w.uniform(1.0, 1.7), w.random() < 0.5)
    for i in range(22):  # undergrowth along the top
        y = w.uniform(16.5, 20)
        x = w.uniform(-0.30 * (y + 9), 0.30 * (y + 9))
        put(
            "h_sh_%s%d" % ("de"[int(w.random() < 0.4)], int(w.integers(2))),
            x,
            y,
            float(T(x, y, False)) - 0.15,
            w.uniform(0.9, 1.5),
            w.random() < 0.5,
        )
    if WIDE:
        wide(ok, near, BP, HD, D, FZ, put)
    backdrop("k_sky", y=46, x=62 if WIDE else 30, z0=-8, z1=30, e=0.34)
    AMB.update(col=(0.24, 0.52, 0.48), a=0.26, b=0.0)
    if True:  # the crowns are dark, the stones a bit paler than the moss
        for n in list(EA):
            if n.startswith("sp_h_"):
                EA[n] *= 0.42
        EA["kstone"] *= 0.8
        LA.append(
            lambda: only(
                aim,
                "AREA",
                (-6, 5.5, 9.5),
                (0.6, 4.5, 1.6),
                900.0,
                (0.60, 0.88, 0.86),
                size=2.5,
            )
        )
        LA.append(lambda: aim("AREA", (-3, 9, 13), (0.3, 8, 2.0), 760.0, (0.46, 0.92, 0.66), size=6.0))
        LA.append(
            lambda: only(
                aim,
                "AREA",
                (-4, -6, 9),
                (0.5, 7, 2.0),
                430.0,
                (0.60, 0.88, 0.84),
                size=3.0,
            )
        )  # light on the figures alone: the moss stays dark
    LA.append(lambda: aim("AREA", (-5, -7, 9), (0, 1, 1), 250.0, (0.66, 0.86, 0.78), size=5.0))
    LA.append(
        lambda: aim("SPOT", (0, -7.5, 4.8), (0, -1.5, 0.4), 120.0, (0.82, 0.9, 0.9), spot_size=0.4, spot_blend=0.8)
    )
    # leaves high above, never seen: they break the sun into patches
    c_ = 0.25
    nx, ny = 150, 170
    X0, Y0 = -14.0, -12.0
    gx_, gy_ = np.meshgrid(X0 + np.arange(nx) * c_, Y0 + np.arange(ny) * c_)
    m_ = (
        fnoise(nx, ny, nx * c_ / 2.0, ny * c_ / 2.0, 41, 2) * 0.75
        + fnoise(nx, ny, nx * c_ / 0.7, ny * c_ / 0.7, 42, 1) * 0.25
    ) > 0.50 + 0.07 * np.exp(-(((gx_ - 7.0) / 3.2) ** 2) - ((gy_ - 13.5) / 4.0) ** 2) - (
        (0.30 * np.clip((gy_ + 0.6) / 4.2, 0, 1) - 0.10 * np.exp(-(((gy_ + 3.0) / 1.6) ** 2)))
    )
    m_ = m_ | (WIDE & (np.hypot(gx_ + 3.5, gy_ - 5.4) < 1.7))
    j, i = np.nonzero(m_)
    mat("leafroof", tint=(0.02, 0.04, 0.02))
    x_ = X0 + i * c_
    y_ = Y0 + j * c_
    o = quads(
        "roof",
        np.stack(
            [
                np.stack([x_ + a * c_, y_ + b_ * c_, np.full(len(x_), 13.0)], -1)
                for a, b_ in ((0, 0), (1, 0), (1, 1), (0, 1))
            ],
            1,
        ),
        np.zeros((len(x_), 4, 2)),
        MAT["leafroof"],
    )
    o.visible_camera = False
    o.visible_diffuse = False
    LB.append(lambda: aim("SUN", (9.5, -1.2, 10.0), (0, 0, 0), 5.0, (1.0, 0.92, 0.66), angle=0.012))
    LB.append(
        lambda: aim(
            "SPOT",
            (5.2, -2.6, 8.0),
            (0.10, -1.6, 0.15),
            2600.0,
            (1.0, 0.93, 0.70),
            spot_size=math.radians(20),
            spot_blend=0.40,
            shadow_soft_size=0.03,
        )
    )
    LB.append(
        lambda: aim(
            "SPOT",
            (4.2, -1.6, 9.0),
            (-1.35, 1.95, 1.2),
            1000.0,
            (1.0, 0.93, 0.68),
            spot_size=math.radians(18),
            spot_blend=0.45,
            shadow_soft_size=0.04,
        )
    )
    LB.append(
        lambda: aim(
            "SPOT",
            (8.0, 10.5, 11.8),
            (0.2, 15.6, 4.9),
            520.0,
            (1.0, 0.95, 0.66),
            spot_size=math.radians(46),
            spot_blend=0.6,
            shadow_soft_size=0.05,
        )
    )
    LA.append(
        lambda: aim(
            "SPOT",
            (-1.6, -5.4, 2.6),
            (1.45, -0.3, 0.9),
            70.0,
            (0.92, 1.0, 0.86),
            spot_size=math.radians(24),
            spot_blend=0.8,
            shadow_soft_size=0.4,
        )
    )
    LB.append(lambda: aim("AREA", (0.5, 21, 11), (0, 8, 3), 420.0, (0.80, 1.0, 0.80), size=6.0))


def wide(ok, near, BP, HD, D, FZ, put):  # what only the wide picture shows, on both sides of the upright one
    w = RN(501)
    in_ = lambda y, k=0.36, c=1.0: min(8.0, k * (y + 10.15) + c)
    out = lambda y: min(24.5, 0.86 * (y + 10.15) + 0.8)
    n = 0
    for t in range(9000):  # figures, fewer and fewer to the sides
        y = -2.2 + 18.0 * w.random() ** 0.85
        a, b = in_(y), out(y)
        x = (a + (b - a) * w.random() ** 1.35) * w.choice((-1, 1))
        mind = 1.25 + 0.022 * y + 0.05 * max(0, abs(x) - a)
        if min(math.hypot(x - c, (y - d) * 0.8) for c, d in D) < mind:
            continue
        D.append((x, y))
        figure(
            "w%d" % n,
            x,
            y,
            w.uniform(0.80, 1.0),
            w.normal(0, 0.40) - x * 0.04,
            1200 + n,
            w.random() > 0.22,
            int(w.choice(4, p=[0.42, 0.28, 0.16, 0.14])),
            tilt=w.uniform(-1, 1),
            green=w.uniform(-0.08, 0.18),
        )
        HD.append((*FIGS[-1][:2], 0.16 * FIGS[-1][2], FIGS[-1][3]))
        n += 1
        if n >= 95:
            break
    nb = 0
    for t in range(9000):
        y = -5.4 + 17.0 * w.random() ** 0.85
        a, b = 0.2923 * (y + 10.15) + 0.5, out(y)
        x = w.uniform(a, b) * w.choice((-1, 1))
        s_ = w.uniform(0.24, 0.62) * (1 + 0.02 * max(y, 0))
        if not ok(x, y, s_ * 0.95, s_ * 1.35) or any(
            math.hypot(x - c, (y - d) * 0.8) < (s_ + e) * 0.70 for c, d, e in BP
        ):
            continue
        if near(x, y) > 1.2 and w.random() < 0.45:
            continue
        BP.append((x, y, s_))
        bush("w%d" % nb, x, y, s_, 1500 + nb, 18 if w.random() < 0.38 else 12, tall=w.uniform(0.8, 1.15))
        nb += 1
        if nb >= 105:
            break
    m_ = 0
    for i in range(9000):
        y = -5.4 + 13.0 * w.random() ** 0.85
        x = w.uniform(0.2923 * (y + 10.15) + 0.4, out(y)) * w.choice((-1, 1))
        nm = ("k_blade0", "k_blade1", "k_tuft0", "k_tuft2", "k_fern3", "k_fern4", "k_fern0", "k_flow0")[
            int(w.choice(8, p=[0.16, 0.14, 0.14, 0.14, 0.13, 0.13, 0.10, 0.06]))
        ]
        sc = w.uniform(0.6, 0.95)
        if float(N7(x + 3, y - 4)) < 0.46 and w.random() < 0.8:
            continue
        if not ok(x, y, kit.img(nm).size[0] / 32 * 0.7, kit.img(nm).size[1] / 16 * sc, -0.12) or any(
            math.hypot(x - a, y - b) < c * 0.8 for a, b, c in BP
        ):
            continue
        fl = w.random() < 0.5
        m_ += 1
        if y < 3.4 or "fern" in nm:
            spr(nm, x, y, FZ(x, y), flip=fl, scale=sc, trans=0.4, emit=1.0)
        if m_ >= 150:
            break
    print("wide: figures", n, "bushes", nb, "plants", m_)
    tr = []
    for i in range(400):  # trees around the clearing
        y = w.uniform(6.0, 24.0)
        a = 0.33 * (y + 10.15) + 1.2
        x = w.uniform(a, min(25.0, 0.86 * (y + 10.15) + 1.5)) * w.choice((-1, 1))
        rr = w.uniform(0.22, 0.62)
        if (
            any(math.hypot(x - c, (y - d) * 0.7) < 2.3 for c, d in tr)
            or min(math.hypot(x - c, y - d) for c, d in D) < rr + 0.35
        ):
            continue
        tr.append((x, y))
        trunk(
            "wt%d" % i,
            x,
            y,
            rr,
            13.0,
            1300 + i,
            "kbark",
            lean=(w.uniform(-0.07, 0.07), w.uniform(-0.02, 0.01)),
            z=float(T(x, y, False)) - 0.25,
        )
        if len(tr) >= 30:
            break
    for i in range(22):
        x = w.uniform(9, 32) * w.choice((-1, 1))
        y = w.uniform(24, 34)
        trunk(
            "wf%d" % i,
            x,
            y,
            w.uniform(0.14, 0.32),
            15.0,
            1400 + i,
            "kbark",
            sides=7,
            lean=(w.uniform(-0.06, 0.06), 0),
            z=4.6,
        )
    for i in range(150):  # crowns: high next to the middle, lower to the sides
        y = w.uniform(9.0, 25)
        a = 0.28 * (y + 8)
        x = w.uniform(a, 0.90 * (y + 9)) * w.choice((-1, 1))
        lo = 6.4 - 1.6 * min(1, (abs(x) - a) / 8.0)
        z = w.uniform(lo, 14.0)
        put("h_cr_" + "del"[int(w.choice(3, p=[0.38, 0.44, 0.18]))], x, y, z, w.uniform(1.0, 1.6), w.random() < 0.5)
    for i in range(46):
        y = w.uniform(15.0, 21)
        x = w.uniform(0.30 * (y + 9), 0.88 * (y + 9)) * w.choice((-1, 1))
        put(
            "h_sh_%s%d" % ("de"[int(w.random() < 0.4)], int(w.integers(2))),
            x,
            y,
            float(T(x, y, False)) - 0.15,
            w.uniform(1.0, 1.7),
            w.random() < 0.5,
        )
    for i in range(18):
        y = w.uniform(26, 34)
        x = w.uniform(0.34 * (y + 8), 0.80 * (y + 8)) * w.choice((-1, 1))
        put("h_cr_m", x, y, w.uniform(5.0, 15.0), w.uniform(1.1, 1.9), w.random() < 0.5)


def only(f, *a, **k):  # a light that touches the figures behind her and nothing else
    old = set(bpy.data.objects)
    f(*a, **k)
    c = bpy.data.collections.get("figs") or bpy.data.collections.new("figs")
    for o in bpy.data.objects:
        if o.name.startswith("fig_") and o.name[4:6] != "n0" and o.name[4:6] != "n3" and o.name not in c.objects:
            c.objects.link(o)
    for o in set(bpy.data.objects) - old:
        o.light_linking.receiver_collection = c


Z.ALL["kitsune"] = kitsune
Z.GZ["kitsune"] = round(float(T(0, -1.5, False)), 3) + 0.0
