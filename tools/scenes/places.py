# the places of the other heroes. x right, y away from the camera, z up. the hero stands at (0,-1.5)
import os
import house
from house import *
from PIL import Image
from paths import TEX

RN = np.random.default_rng
for n, t, k in (
    ("hbarkm", "h_barkm", {}),
    ("mossy", "h_mossy", {}),
    ("rings", "h_rings", {}),
    ("rug", "h_rug", dict(rough=0.95, spec=0.0)),
    ("jet", None, dict(tint=(0.02, 0.018, 0.03))),
):
    mat(n, t, **k)
BK = ["#7a2a24", "#2c4f74", "#2f5a40", "#8a6428", "#4b3a78", "#a08a5c", "#6a2848", "#1f5a62", "#9a4a22", "#3a3f52"]
hxl = lambda c, m=1.0: tuple(((int(c[i : i + 2], 16) / 255) ** 2.2) * m for i in (1, 3, 5))
for i, c in enumerate(BK):
    mat("bk%d" % i, tint=hxl(c, 1.25))
    mat("bkd%d" % i, tint=hxl(c, 0.6))
mat("altcl", tint=hxl("#e8e0d4"))
mat("shroomy", tint=hxl("#d98a4a"))
mat("litter2", "h_litter2")
mat("brook", "h_brook", rough=0.10, spec=0.8, emit=1.0)
mat("bgold", tint=hxl("#d8a640"), rough=0.4, spec=0.5)
mat("bpage", tint=hxl("#e6d6b0"))
for n, t, k in (
    ("ice2", "h_ice", dict(rough=0.16, spec=0.6)),
    ("rock", "h_rock", {}),
    ("moss", "h_moss", {}),
    ("hfloor", "h_floor", dict(rough=0.45, spec=0.4)),
    ("books", "h_books", {}),
    ("dstone", "h_dstone", {}),
    ("block", "h_block", dict(rough=0.7, spec=0.3)),
    ("block2", "h_block2", dict(rough=0.7, spec=0.3)),
    ("wet", "h_wet", dict(rough=0.28, spec=0.6)),
    ("water", "h_water", dict(rough=0.06, spec=1.0)),
    ("hbark", "h_bark", {}),
    ("litter", "h_litter", {}),
    ("gravel", "h_gravel", {}),
    ("heath", "h_heath", {}),
    ("sand", "h_sand", {}),
    ("sand2", "h_sand2", {}),
    ("ctile", "h_ctile", dict(rough=0.22, spec=0.6)),
):
    mat(n, t, **k)
TR = []
TRK = [
    (0.62 * math.sin(i / 8 * 2.4) * (1 - i / 8) + (0.13 if i % 2 else -0.13), 1.7 - i / 8 * 2.9) for i in range(8)
] + [
    (0.13 + 0.1 * i * (1 if i % 2 else -1) * 0.0 + (0.13 if i % 2 else -0.13) - 0.13 + 0.05 * i, -1.95 - 0.36 * i)
    for i in range(6)
]
PTS = {}
LA = []
LB = []
EA = {}
EB = {}
AMB = dict(col=(0.1, 0.2, 0.6), a=0.2, b=0.0)
SKY = None


def grid(x0, x1, y0, y1):
    nx, ny = int((x1 - x0) * TPU), int((y1 - y0) * TPU)
    X, Y = np.meshgrid(x0 + np.arange(nx + 1) / TPU, y0 + np.arange(ny + 1) / TPU)
    c = lambda a: (a[:-1, :-1] + a[1:, 1:]) / 2
    return nx, ny, X, Y, c(X), c(Y)


def block(a, k):
    ny, nx = a.shape
    return np.repeat(np.repeat(a[::k, ::k], k, 0), k, 1)[:ny, :nx]


def ground2(name, x0, x1, y0, y1, z, Hf, mask, top, wall, down=0):
    nx, ny, X, Y, xc, yc = grid(x0, x1, y0, y1)
    P = np.stack([X, Y, np.full_like(X, z)], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    H = Hf(xc, yc, nx, ny)
    return steps(name, P, N, H.astype(int), mask(xc, yc, nx, ny), top, wall, down=down)


def slab(name, x0, x1, y0, y1, z, m, s=1.0):
    t = [n for n in MAT[m].node_tree.nodes if n.type == "TEX_IMAGE"][0].image.size
    mb = MB(name)
    u = lambda x, y: ((x - x0) * TPU / s / t[0], (y - y0) * TPU / s / t[1])
    mb.face([(x0, y0, z), (x1, y0, z), (x1, y1, z), (x0, y1, z)], [u(x0, y0), u(x1, y0), u(x1, y1), u(x0, y1)], m)
    return mb.build()


def boulder(name, x, y, rx, ry, h, seed, m="moss", z=0.0):
    nx, ny = int(rx * 2 * TPU), int(ry * 2 * TPU)
    X, Y = np.meshgrid(x - rx + np.arange(nx + 1) / TPU, y - ry + np.arange(ny + 1) / TPU)
    u = (np.arange(nx) + 0.5) / nx * 2 - 1
    v = (np.arange(ny) + 0.5) / ny * 2 - 1
    q = u[None] ** 2 + v[:, None] ** 2 + (fnoise(nx, ny, 3, 3, seed, 2) - 0.5) * 0.55
    mask = q < 1
    H = np.round(h * TPU * np.sqrt(np.clip(1 - q, 0, 1)) ** 0.8 / 2) * 2 + 1
    P = np.stack([X, Y, np.full_like(X, z)], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    return steps(name, P, N, H, mask, m, m, down=3, tex0=(seed * 11, seed * 5))


def trunk(name, x, y, r, h, seed, m="hbark", sides=9, flare=0.75, lean=(0, 0), z=-0.1):
    q = RN(seed)
    mb = MB(name)
    zs = np.concatenate([[0, 0.12, 0.28, 0.5, 0.85, 1.4], np.arange(2.2, h + 0.9, 0.9)])
    zs = np.append(zs[zs < h], h) if h < 2 else zs
    ph = q.uniform(0, 6.28)
    w = 2 * math.pi * r / sides
    ou = int(q.integers(64))
    root = q.uniform(0.5, 1.4, sides)

    def pt(i, k):
        i %= sides
        a = ph + 2 * math.pi * i / sides
        rr = r * (1 - 0.16 * zs[k] / h) * (1 + flare * root[i] * math.exp(-zs[k] / 0.42))
        return (x + lean[0] * zs[k] + rr * math.cos(a), y + lean[1] * zs[k] + rr * math.sin(a), z + zs[k])

    for i in range(sides):
        for k in range(len(zs) - 1):
            u0, u1 = (ou + i * w * TPU) / 64, (ou + (i + 1) * w * TPU) / 64
            v0, v1 = zs[k] * TPU / 128, zs[k + 1] * TPU / 128
            mb.face(
                [pt(i, k), pt(i + 1, k), pt(i + 1, k + 1), pt(i, k + 1)], [(u0, v0), (u1, v0), (u1, v1), (u0, v1)], m
            )
    return mb.build()


SZ = {}


def spr(png, x, y, z, flip=False, scale=1.0, trans=0.3, emit=0.0, **k):
    if png not in SZ:
        SZ[png] = tuple(img(png).size)
    return sprite(png, png, x, y, z, *SZ[png], flip=flip, scale=scale, trans=trans, emit=emit, **k)


def scatter(names, n, seed, fx, fy, fz, s=(0.8, 1.2), ok=None, trans=0.3):
    q = RN(seed)
    for i in range(n):
        x, y = q.uniform(*fx), q.uniform(*fy)
        if ok is None or ok(x, y, q):
            spr(
                names[int(q.integers(len(names)))],
                x,
                y,
                fz(x, y) if callable(fz) else fz,
                flip=q.random() < 0.5,
                scale=q.uniform(*s),
                trans=trans,
            )


def backdrop(png, y=62, x=70, z0=-6, z1=44, e=1.0):
    m = mat("sky2", png, emit=e, ext="EXTEND")
    [m.node_tree.links.remove(l) for l in list(m.node_tree.links) if l.to_socket.name == "Base Color"]
    m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0, 0, 0, 1)
    mb = MB("sky2")
    mb.face([(-x, y, z0), (x, y, z0), (x, y, z1), (-x, y, z1)], [(0, 0), (1, 0), (1, 1), (0, 1)], "sky2")
    mb.build()


def log(name, a, b, r, m="hbark", sides=10, seed=1, moss=True):  # fallen trunk from a to b
    q = RN(seed)
    mb = MB(name)
    a, b = Vector(a), Vector(b)
    d = b - a
    L = d.length
    x = d.normalized()
    y = Vector((0, 0, 1)).cross(x).normalized()
    z = x.cross(y)
    w = 2 * math.pi * r / sides
    n = max(2, int(L / 0.5))
    rr = q.uniform(0.9, 1.1, sides)
    pt = (
        lambda i, k: a
        + x * (L * k / n)
        + (y * math.cos(2 * math.pi * (i % sides) / sides) + z * math.sin(2 * math.pi * (i % sides) / sides))
        * r
        * rr[i % sides]
        * (1 - 0.12 * k / n)
    )
    for i in range(sides):
        for k in range(n):
            u0, u1 = i * w * TPU / 64, (i + 1) * w * TPU / 64
            v0, v1 = (50 + L * k / n * TPU) / 128, (50 + L * (k + 1) / n * TPU) / 128
            mb.face(
                [pt(i, k), pt(i + 1, k), pt(i + 1, k + 1), pt(i, k + 1)], [(u0, v0), (u1, v0), (u1, v1), (u0, v1)], m
            )
    for k in (0, n):
        c = a + x * (L * k / n)
        P = [pt(i, k) for i in range(sides)]
        P = P if k else P[::-1]
        mb.face(P, [(0.5 + (p - c).dot(y) / r * 0.42, 0.5 + (p - c).dot(z) / r * 0.42) for p in P], "rings")
    mb.build()
    if moss:
        M = Matrix.Identity(4)
        [[M[i].__setitem__(j, (x, y, z)[j][i]) for j in range(3)] for i in range(3)]
        c = a + z * (r * 0.80)
        [M[i].__setitem__(3, c[i]) for i in range(3)]
        msteps(name + "m", 0.1, L - 0.1, -r * 0.62, r * 0.62, seed, M, r)


def msteps(name, x0, x1, y0, y1, seed, M, r):  # moss lying over the round top of a trunk
    nx, ny = int((x1 - x0) * TPU), max(3, int((y1 - y0) * TPU))
    n = fnoise(nx, ny, max(2, nx / 14), 2, seed, 3)
    X, Y = np.meshgrid(x0 + np.arange(nx + 1) / TPU, y0 + np.arange(ny + 1) / TPU)
    Z = np.sqrt(np.maximum(0, (r * 1.02) ** 2 - Y**2)) - r * 0.80
    v = np.abs((np.arange(ny) + 0.5) / ny * 2 - 1)[:, None]
    mask = n + 0.25 - 0.5 * v**2 > 0.42
    P = np.stack([X, Y, Z], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    Q = np.array(M)
    P = P @ Q[:3, :3].T + Q[:3, 3]
    N = N @ Q[:3, :3].T
    steps(name, P, N, 1 + (n > 0.5).astype(int) + (n > 0.66), mask, "mossy", "mossy", down=1)


def shelf(
    mb, o, ax, L, z0, rows, q, h=1.02, dep=0.42, gap=0.06
):  # book shelf: o start point, ax direction along the shelf, books are real boxes
    ax = Vector(ax).normalized()
    nn = Vector((ax.y, -ax.x, 0))
    M = Matrix((ax, -nn, Vector((0, 0, 1)))).transposed()
    at = lambda u, v, z: Vector(o) + ax * u + nn * v + Vector((0, 0, z))
    mb.box(at(L / 2, -dep, z0 + rows * h / 2), (L, 0.06, rows * h), "jet", M, 0)
    for k in range(rows + 1):
        mb.box(at(L / 2, -dep / 2 + 0.03, z0 + k * h), (L, dep + 0.10, 0.10), "hfloor", M, 0)
    for u in np.arange(0, L + 0.1, L / max(1, round(L / 1.9))):
        mb.box(at(u, -dep / 2 + 0.06, z0 + rows * h / 2), (0.14, dep + 0.16, rows * h + 0.1), "hfloor", M, 2)
    for k in range(rows):
        u = 0.10
        while u < L - 0.2:
            if q.random() < gap:
                t = q.random()
                if t < 0.35:
                    mb.box(
                        at(u + 0.16, -0.2, z0 + k * h + 0.17),
                        (0.2, 0.2, 0.24),
                        ("bk1", "bk7", "bgold")[int(q.integers(3))],
                        M,
                    )
                    mb.box(at(u + 0.16, -0.2, z0 + k * h + 0.34), (0.09, 0.09, 0.14), "bpage", M)
                u += q.uniform(0.25, 0.45)
                continue
            if q.random() < 0.10:  # a few lying on their side
                zz = z0 + k * h + 0.05
                for _ in range(int(q.integers(2, 5))):
                    t = q.uniform(0.08, 0.13)
                    c = int(q.integers(len(BK)))
                    mb.box(at(u + 0.27, -0.2, zz + t / 2), (0.5, 0.34, t), "bk%d" % c, M)
                    zz += t + 0.005
                u += 0.56
                continue
            for _ in range(int(q.integers(1, 4))):  # some volumes of the same work
                pass
            c = int(q.integers(len(BK)))
            w = (0.125, 0.125, 0.1875, 0.1875, 0.25)[int(q.integers(5))]
            bh = q.uniform(0.56, 0.86)
            for _ in range(int(q.integers(1, 4)) if q.random() < 0.45 else 1):
                if u > L - 0.2:
                    break
                o_ = q.uniform(-0.05, 0.03)
                lean = q.uniform(0.08, 0.2) if q.random() < 0.08 else 0.0
                R_ = M @ Euler((0, lean, 0)).to_matrix()
                mb.box(
                    at(u + w / 2, -0.17 + o_, z0 + k * h + 0.05 + bh / 2),
                    (w - 0.012, 0.32, bh),
                    ("bk%d" if q.random() < 0.7 else "bkd%d") % c,
                    R_,
                    2,
                )
                if w > 0.13 or q.random() < 0.4:
                    mb.box(at(u + w / 2, -0.155 + o_, z0 + k * h + 0.05 + bh * 0.80), (w, 0.32, 0.0625), "bgold", R_, 0)
                    w > 0.18 and mb.box(
                        at(u + w / 2, -0.155 + o_, z0 + k * h + 0.05 + bh * 0.24), (w, 0.32, 0.0625), "bgold", R_, 0
                    )
                u += w


def pile(mb, x, y, z, n, q, s=1.0):
    for k in range(n):
        t = q.uniform(0.10, 0.17) * s
        c = int(q.integers(len(BK)))
        r = (0, 0, q.uniform(-0.45, 0.45))
        w, d = q.uniform(0.46, 0.62) * s, q.uniform(0.34, 0.42) * s
        p = (x + q.uniform(-0.05, 0.05), y + q.uniform(-0.04, 0.04))
        mb.box((*p, z + t / 2), (w, d, t), "bk%d" % c, r)
        mb.box((p[0], p[1] - 0.012, z + t / 2), (w * 0.92, d, t * 0.5), "bpage", r)
        z += t
    return z


def ribbon(
    name, C, w, L, seed, tail=0.35, heat=1.0
):  # a stream of fire along the curve C(t), as pixels, ragged at its edges
    m = mat("fire", "h_fire", emit=1.0)
    m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0, 0, 0, 1)
    [m.node_tree.links.remove(l) for l in list(m.node_tree.links) if l.to_socket.name == "Base Color"]
    nl = int(L * TPU)
    nw = int(w * TPU)
    ts = np.linspace(0, 1, nl + 1)
    P = np.array([C(t) for t in ts])
    T = np.gradient(P, axis=0)
    T /= np.linalg.norm(T, axis=1, keepdims=True) + 1e-9
    V = np.array([0, -1, 0.25])
    B = np.cross(T, V)
    B /= np.linalg.norm(B, axis=1, keepdims=True) + 1e-9
    n = fnoise(nl, nw, max(2, L * 0.9), 2.2, seed, 3)
    s = (np.arange(nw) + 0.5) / nw * 2 - 1
    tt = (ts[:-1] + ts[1:]) / 2
    env = np.minimum(1, tt / 0.12) ** 0.7 * np.minimum(1, (1 - tt) / tail) ** 0.8
    q = env[None] * (1.05 - 0.0 * tt) - np.abs(s)[:, None] * (0.75) + (n - 0.5) * 1.25
    j, i = np.nonzero(q > 0.18)
    c = np.clip((q[j, i] - 0.18) / 0.95 * heat, 0, 0.999)
    k = np.clip((c * 8.8).astype(int), 0, 7)
    off = (np.arange(nw + 1) - nw / 2) / TPU
    X = lambda a, b: P[b] + B[b] * off[a][:, None]
    Vv = np.stack([X(j, i), X(j, i + 1), X(j + 1, i + 1), X(j + 1, i)], 1)
    U = np.repeat(np.stack([(k + 0.5) / 8, np.full(len(k), 0.5)], 1)[:, None], 4, 1)
    return quads(name, Vv, U, m)


def arch(mb, y, hw, zs, dep, n, m, th=0.55, seed=1, pillar=True, d=0.5):  # stone arch across the tunnel
    q = RN(seed)
    for k in range(n):
        a = math.pi * (k + 0.5) / n
        r = hw + th / 2 - 0.0
        mb.box(
            (r * math.cos(a), y + q.uniform(-0.03, 0.03), zs + r * math.sin(a)),
            (math.pi * (hw + th) / n * 0.985, dep, th + q.uniform(-0.04, 0.05)),
            m if q.random() < 0.6 else "block2",
            (0, -(a - math.pi / 2), 0),
        )
    if pillar:
        for sg in (-1, 1):
            z = 0
            while z < zs - 0.05:
                h = min(zs - z, q.uniform(0.42, 0.66))
                mb.box(
                    (sg * (hw + th / 2), y + q.uniform(-0.03, 0.03), z + h / 2),
                    (th + q.uniform(-0.03, 0.05), dep, h - 0.03),
                    m if q.random() < 0.6 else "block2",
                )
                z += h


def wall(mb, sg, x, y0, y1, z0, z1, seed, ms=("block", "block2")):  # side wall out of blocks, x is its inner face
    q = RN(seed)
    z = z0
    r = 0
    while z < z1 - 0.05:
        h = min(z1 - z, 0.5)
        y = y0 - (r % 2) * 0.5
        while y < y1:
            l = q.uniform(0.8, 1.25)
            o = q.uniform(0, 0.06)
            mb.box(
                (sg * (x + 0.25 - o + 0.0), y + l / 2, z + h / 2),
                (0.5, l - 0.035, h - 0.035),
                ms[int(q.random() < 0.45)],
            )
            y += l
        z += h
        r += 1


flat = lambda h: (lambda x, y, nx, ny: np.full_like(x, h))
every = lambda x, y, nx, ny: np.ones_like(x, bool)


# ------------------------------------------------------------------ the places
def oni():
    mat("lamp", "paper", emit=4.5, emitcol=(1.0, 0.46, 0.14))
    house.roof()
    house.body()
    house.ground()
    house.extras()
    q = RN(4)
    sizes = [(22, 20), (28, 26), (18, 14), (34, 30)]
    for x, y, k, sc in (
        (-1.95, 3.55, 1, 0.8),
        (2.0, 3.4, 0, 0.85),
        (-2.7, 2.7, 3, 0.75),
        (2.75, 2.5, 1, 0.8),
        (-2.0, 1.2, 2, 0.8),
        (2.15, 0.9, 0, 0.7),
        (-3.4, 1.2, 3, 0.9),
        (3.3, 0.5, 0, 1.0),
        (-2.3, -0.9, 1, 0.65),
        (2.2, -1.6, 2, 0.8),
        (-4.6, 2.9, 1, 1.0),
        (4.4, 2.6, 3, 1.0),
        (-5.6, 0.2, 1, 1.0),
        (5.7, -0.6, 1, 1.0),
        (-7.4, 1.8, 3, 1.0),
        (7.2, 1.6, 0, 1.0),
        (-8.6, -1, 1, 1.0),
        (8.8, 0.4, 3, 1.0),
    ):
        sprite("grass%d" % k, "grass%d" % k, x, y, 0.16, *sizes[k], flip=q.random() < 0.5, scale=sc)
    for n, w, h, x, y, sc in (
        ("tree0", 150, 190, -7.6, 12.5, 1.0),
        ("tree1", 130, 170, 8.6, 11.5, 1.05),
        ("tree2", 110, 150, -11.5, 8.5, 1.1),
        ("tree0", 150, 190, 13.2, 9, 1.0),
        ("tree1", 130, 170, -3.4, 17, 1.05),
        ("tree2", 110, 150, 4.6, 18, 1.2),
    ):
        sprite(n, n, x, y, 0, w, h, scale=sc, flip=x > 0, trans=0.0)
    for i in range(26):
        k = i % 3
        x = -30 + i * 2.45 + q.normal(0, 0.7)
        sprite(
            "fir%d" % k,
            "fir%d" % k,
            x,
            22 + q.uniform(0, 9),
            -0.6,
            *[(72, 140), (60, 118), (84, 164)][k],
            scale=q.uniform(0.85, 1.35),
            trans=0.0
        )
    # sky: a few flat bands
    W, H = 480, 200
    v = (np.arange(H)[:, None] / H + 0.05 * (fnoise(W, H, 9, 4, 3) - 0.5) * 4).clip(0, 0.999)
    bands = np.array([[9, 14, 26], [11, 17, 30], [14, 21, 35], [18, 26, 41], [23, 32, 48], [28, 39, 55], [34, 46, 62]])
    f = TEX + "sky_%d.png" % os.getpid()
    Image.fromarray(bands[(v * 7).astype(int)].astype(np.uint8)).save(f)
    os.replace(f, TEX + "sky.png")
    m = mat("sky", "sky", emit=1.0, ext="EXTEND")
    m.node_tree.nodes["Principled BSDF"].inputs["Base Color"].default_value = (0, 0, 0, 1)
    [m.node_tree.links.remove(l) for l in list(m.node_tree.links) if l.to_socket.name == "Base Color"]
    mb = MB("sky")
    mb.face([(-60, 48, -4), (60, 48, -4), (60, 48, 34), (-60, 48, 34)], [(0, 0), (1, 0), (1, 1), (0, 1)], "sky")
    mb.build()
    PTS["door"] = (0, 5.6, 1.5)
    # moonlight, and the fire inside the house
    AMB.update(col=(0.10, 0.22, 0.66), a=0.16, b=0.0)
    EA["sky"] = 1.0
    for k, f in (("paper", 0.40), ("lamp", 1.0), ("eye", 1.0), ("ember", 1.0), ("coal", 1.0)):
        EB[k] = MAT[k].node_tree.nodes["Principled BSDF"].inputs["Emission Strength"].default_value * f
    LA.append(lambda: aim("SUN", (-6, -3, 8), (0, 1, 0), 0.24, (0.46, 0.66, 1.0), angle=0.01))
    LA.append(
        lambda: aim(
            "SPOT",
            (-4.2, 2.6, 7.6),
            (0.1, -1.6, 0.30),
            1500.0,
            (0.62, 0.80, 1.0),
            spot_size=math.radians(19),
            spot_blend=0.22,
            shadow_soft_size=0.03,
        )
    )
    LA.append(lambda: aim("AREA", (-5.0, -3.0, 9.5), (0, 6, 5.2), 70.0, (0.50, 0.68, 1.0), size=2.0))
    LA.append(
        lambda: aim(
            "SPOT",
            (-3.2, -1.0, 10.5),
            (0, 5.8, 7.35),
            170.0,
            (0.62, 0.76, 1.0),
            spot_size=0.30,
            spot_blend=0.8,
            shadow_soft_size=0.3,
        )
    )
    LA.append(lambda: aim("AREA", (-2.6, 0.4, 3.0), (-0.6, 5.6, 1.7), 30.0, (0.60, 0.74, 1.0), size=1.6))
    fire = (1.0, 0.47, 0.15)
    LB.append(
        lambda: aim(
            "SPOT",
            (0.05, 8.6, 2.6),
            (0, -1.5, 0),
            1700.0,
            (1.0, 0.50, 0.18),
            spot_size=math.radians(56),
            spot_blend=0.5,
            shadow_soft_size=0.05,
        )
    )
    for p, e, r in (
        ((-0.42, 8.2, 1.5), 210.0, 0.12),
        ((1.5, 7.3, 2.4), 230.0, 0.3),
        ((-5.3, 7.3, 1.6), 190.0, 0.3),
        ((0.75, 8.5, 4.3), 130.0, 0.3),
        ((-2.3, 7.6, 3.9), 40.0, 0.2),
    ):
        LB.append(lambda p=p, e=e, r=r: point(p, e, fire, r))


def warrior():
    def shore(x, nx):
        return 2.3 + 0.9 * (fnoise(nx, 1, 7, 1, 3, 3)[0] - 0.5) * 2 + 0.10 * np.abs(x)

    def H(x, y, nx, ny):
        b = block(fnoise(nx, ny, 12, 8, 5, 2) * 0.6 + fnoise(nx, ny, 50, 34, 6, 1) * 0.4, 3)
        d = np.abs(x + 0.05 * y) - 1.15
        k = d + (b - 0.5) * 1.8
        h = 3 + 2 * (k > 0.1) + 3 * (k > 0.8) + 3 * (k > 1.9) + 3 * (k > 3.2)
        e = shore(x[0], nx)[None] - y
        h = np.where(e < 0.9, np.minimum(h, 3 + (e > 0.35) * 1), h)
        f = fnoise(nx, ny, 46, 30, 8, 1)
        pr = (((x - 0.16 * np.sign(np.sin(y * 5))) / 0.13) ** 2 + ((np.mod(y * 1.6, 1) - 0.5) / 0.33) ** 2 < 1) & (
            y < -2.3
        )
        tr = np.zeros_like(pr)
        [np.logical_or(tr, ((x - a) / 0.085) ** 2 + ((y - b_) / 0.12) ** 2 < 1, out=tr) for a, b_ in TRK]
        return np.where(tr, 1, np.where(pr, 2, h + (f > 0.8)))

    ground2(
        "bank", -13, 13, -8, 4.2, 0.0, H, lambda x, y, nx, ny: y < shore(x[0], nx)[None], "snow", "snowside", down=2
    )
    slab("ice", -40, 40, 1.2, 20, 0.04, "ice2")
    ground2(
        "drift",
        -14,
        14,
        3.6,
        19,
        0.05,
        lambda x, y, nx, ny: 1 + (fnoise(nx, ny, 9, 16, 12, 3) > 0.62).astype(int),
        lambda x, y, nx, ny: fnoise(nx, ny, 9, 16, 12, 3) + 0.10 * (y > 15) > 0.555,
        "snow",
        "snowside",
    )
    for i, (x, y, s) in enumerate(((-1.6, 4.4, 0.5), (2.4, 5.6, 0.7), (-3.6, 7.5, 0.8), (1.1, 9.4, 0.5))):
        snowcap("floe%d" % i, x - s, x + s, y - s * 0.5, y + s * 0.5, 0.05, 0.12, 30 + i, 0.1)
    ground2(
        "far",
        -30,
        30,
        18.4,
        26,
        0.0,
        lambda x, y, nx, ny: 4 + np.round(14 * fnoise(nx, ny, 16, 3, 14, 3) * np.clip((y - 18.4) / 3, 0, 1)),
        lambda x, y, nx, ny: y > 19 + 1.0 * (fnoise(nx, ny, 20, 1, 15, 2) - 0.5) * 2,
        "snow",
        "snowside",
        down=4,
    )
    q = RN(4)
    for i in range(70):
        spr(
            "h_firb%d" % (i % 2),
            -26 + i * 0.76 + q.normal(0, 0.25),
            q.uniform(27, 30),
            q.uniform(0.2, 1.2),
            flip=q.random() < 0.5,
            scale=q.uniform(0.86, 1.25),
            trans=0.0,
        )
    for i in range(44):
        x = -21 + i * 0.98 + q.normal(0, 0.3)
        spr(
            "h_fir%d" % int(q.integers(4)),
            x,
            q.uniform(22.5, 25.5),
            0.5,
            flip=q.random() < 0.5,
            scale=q.uniform(0.66, 0.95) * (1 + 0.16 * min(1, abs(x - 0.8) / 5)),
            trans=0.0,
        )
    for i in range(26):
        x = -14 + i * 1.12 + q.normal(0, 0.3)
        (abs(x - 0.6) > 1.2) and spr(
            "h_fir%d" % int(q.integers(4)),
            x,
            q.uniform(19.4, 21.4),
            0.45,
            flip=q.random() < 0.5,
            scale=q.uniform(0.44, 0.80) * (1 + 0.35 * min(1, abs(x - 0.6) / 5)),
            trans=0.0,
        )
    for n, x, y, sc, f in (
        ("h_fir2", -4.5, 11.2, 0.92, 0),
        ("h_fir0", 4.9, 10.4, 0.98, 1),
        ("h_fir3", -3.3, 12.6, 0.72, 1),
        ("h_fir3", 3.6, 12.4, 0.80, 0),
        ("h_fir1", -6.2, 9.5, 1.0, 0),
        ("h_fir1", 6.8, 9.2, 1.0, 1),
    ):
        ground2(
            "is%d" % int(x * 10),
            x - 1.3,
            x + 1.3,
            y - 0.8,
            y + 0.8,
            0.03,
            lambda X, Y, nx, ny, x=x, y=y: 1
            + np.round(5 * np.clip(1 - ((X - x) / 1.2) ** 2 - ((Y - y) / 0.7) ** 2, 0, 1)),
            lambda X, Y, nx, ny, x=x, y=y: ((X - x) / 1.2) ** 2
            + ((Y - y) / 0.7) ** 2
            + (fnoise(nx, ny, 5, 4, 7, 2) - 0.5) * 0.6
            < 0.95,
            "snow",
            "snowside",
        )
        spr(n, x, y, 0.32, flip=bool(f), scale=sc, trans=0.0)
    spr("h_mtw1", -4, 40, -1.5, scale=4.2, trans=0.0)
    spr("h_mtw0", 3, 56, -2.5, scale=5.4, trans=0.0)
    slab("plain", -60, 60, 26, 58, 0.6, "snow", 2.0)
    for n, x, y, f, s in (
        ("h_reed0", -2.25, 1.0, 0, 1.0),
        ("h_reed2", 2.45, 0.7, 1, 1.0),
        ("h_reed1", -1.45, 2.2, 1, 0.9),
        ("h_reed1", 1.55, 2.0, 0, 0.9),
        ("h_reed2", -3.3, 0.2, 0, 1.1),
        ("h_reed0", 3.5, -0.2, 1, 1.0),
        ("h_cat0", -2.7, 1.5, 0, 1.0),
        ("h_cat1", 2.9, 1.5, 0, 1.0),
        ("h_cat0", 2.1, 1.9, 1, 0.9),
        ("h_reed1", -1.9, -1.6, 0, 0.7),
        ("h_reed2", -5, 1.4, 1, 1.1),
        ("h_reed2", 5.2, 1.0, 0, 1.1),
        ("h_cat0", -4.6, 1.7, 1, 1.0),
        ("h_reed0", -6.8, -0.4, 1, 1.1),
        ("h_reed0", 7, 0.2, 0, 1.1),
        ("h_cat1", 4.6, 1.9, 1, 1.0),
        ("h_reed2", -8.5, 1.2, 0, 1.0),
        ("h_reed2", 9, 1, 1, 1.0),
    ):
        spr(n, x, y, 0.14, flip=bool(f), scale=s)
    for i, (x, y, r, h) in enumerate(
        (
            (-1.75, -0.55, 0.36, 0.34),
            (-1.35, -0.95, 0.2, 0.18),
            (1.75, -2.75, 0.42, 0.36),
            (2.25, -1.3, 0.5, 0.46),
            (-1.6, -3.35, 0.26, 0.20),
            (1.3, 1.5, 0.3, 0.26),
        )
    ):
        boulder("bw%d" % i, x, y, r, r * 0.75, h, 3 + i, "rock", 0.10)
        snowcap("bws%d" % i, x - r * 0.62, x + r * 0.62, y - r * 0.30, y + r * 0.5, 0.08 + h * 0.98, 0.10, 41 + i, 0.22)
    log("log", (1.05, -3.55, 0.22), (2.6, -3.0, 0.30), 0.16, "bark", 8, 4, False)
    snowcap("logs", 1.25, 2.35, -3.38, -3.16, 0.38, 0.08, 77, 0.2)
    backdrop("h_skyw")
    AMB.update(col=(0.30, 0.50, 1.0), a=0.34, b=0.0)
    LB.append(lambda: aim("SUN", (8.0, -4.0, 2.4), (0, 0, 0), 1.2, (1.0, 0.60, 0.38), angle=0.02))
    LA.append(lambda: aim("SUN", (-5, -4, 8), (0, 2, 0), 0.62, (0.72, 0.84, 1.0), angle=0.03))
    LB.append(lambda: aim("SUN", (6.0, 4.0, 4.2), (0, 0, 0), 4.2, (1.0, 0.64, 0.36), angle=0.012))
    LB.append(
        lambda: aim(
            "SPOT",
            (5.5, 3.5, 4.4),
            (0.1, -1.5, 0.4),
            1100.0,
            (1.0, 0.74, 0.46),
            spot_size=math.radians(26),
            spot_blend=0.5,
            shadow_soft_size=0.04,
        )
    )


def rogue():
    HW, ZS = 2.15, 2.7
    mb = MB("tun")
    for i, y in enumerate((-4.6, 0.9, 5.6, 10.4)):
        arch(mb, y, HW - 0.28, ZS, 0.75, 13, "block", 0.62, 10 + i)
    for sg in (-1, 1):
        wall(mb, sg, HW, -7.5, 14, 0, ZS, 20 + sg)
    q = RN(9)
    nr = 11
    for k in range(nr):  # the vault
        a = math.pi * (k + 0.5) / nr
        y = -7.5 - (k % 2) * 0.5
        while y < 14:
            l = q.uniform(0.85, 1.25)
            if not (k in (4, 5, 6) and 7.2 < y < 9.6):
                mb.box(
                    (math.cos(a) * (HW + 0.25), y + l / 2, ZS + math.sin(a) * (HW + 0.25)),
                    (math.pi * (HW + 0.0) / nr * 0.99, l - 0.035, 0.5 + q.uniform(-0.05, 0.05)),
                    ("block", "block2")[int(q.random() < 0.5)],
                    (0, -(a - math.pi / 2), 0),
                )
            y += l
    for i in range(9):
        mb.box((-1.8 + i * 0.45, 14.2, 2.6), (0.11, 0.11, 4.8), "char")
    [mb.box((0, 14.18, zz), (2 * HW + 0.6, 0.10, 0.12), "char") for zz in (1.5, 3.2)]
    mb.build()
    mb = MB("floor")
    y = -7.5
    while y < 14:
        l = q.uniform(0.7, 1.0)
        x = -HW - q.uniform(0, 0.8)
        while x < HW:
            w = q.uniform(0.7, 1.3)
            (abs(x + w / 2) > 0.0) and mb.box(
                (x + w / 2, y + l / 2, -0.13 + q.uniform(-0.035, 0.045)),
                (w - 0.03, l - 0.03, 0.3),
                "wet",
                (q.uniform(-0.012, 0.012), q.uniform(-0.012, 0.012), 0),
            )
            x += w
        y += l
    mb.build()
    slab("water", -3, 3, -9, 16, 0.045, "water")
    mb = MB("rub")
    [
        mb.box((x, y, z), (a, b, c), ("block", "block2")[i % 2], (rx, ry, rz))
        for i, (x, y, z, a, b, c, rx, ry, rz) in enumerate(
            (
                (-1.55, 0.1, 0.14, 0.62, 0.5, 0.36, 0.2, 0.25, 0.4),
                (-1.02, 1.55, 0.24, 0.80, 0.5, 0.52, 0.02, -0.05, 0.10),
                (1.5, 3.4, 0.16, 0.7, 0.5, 0.42, 0.3, 0.2, -0.4),
                (1.1, 4.4, 0.1, 0.4, 0.4, 0.3, 0, 0.3, 0.6),
                (-1.6, 3.8, 0.3, 0.8, 0.6, 0.7, 0.1, 0.2, 0.2),
                (-1.72, -2.4, 0.12, 0.5, 0.6, 0.34, 0.2, 0.5, 0.1),
            )
        )
    ]
    mb.box((1.86, 0.9 - 0.55, 1.72), (0.10, 0.16, 0.62), "char")
    mb.beam((1.86, 0.33, 1.62), (1.62, 0.18, 2.0), 0.08, 0.08, "char")
    mb.beam((1.62, 0.18, 1.72), (1.56, 0.10, 2.28), 0.13, 0.13, "beam")
    mb.build()
    ribbon(
        "flame", lambda t: np.array([1.55 - 0.06 * math.sin(t * 4), 0.06, 2.26 + 0.62 * t]), 0.36, 0.66, 7, 0.9, 1.25
    )
    PTS["torch"] = (1.5, 0.02, 2.5)
    PTS["exit"] = (0, 13.0, 3.2)
    mat("glare", tint=(0.5, 0.74, 1.0), emit=1.0)
    mb = MB("gl")
    mb.face([(-4, 15.2, -1), (4, 15.2, -1), (4, 15.2, 7), (-4, 15.2, 7)], [(0, 0), (1, 0), (1, 1), (0, 1)], "glare")
    mb.build()
    spr("h_rat", -0.93, 2.0, -0.06, trans=0.0, scale=1.1, emit=1.0)
    spr("h_rateye", -0.93, 1.985, -0.06, trans=0.0, scale=1.1, emit=1.0)
    EA["sp_h_rateye"] = 0.34
    EB["sp_h_rateye"] = 0.0
    EA["sp_h_rat"] = 0.10
    EB["sp_h_rat"] = 0.0
    LA.append(
        lambda: aim("SPOT", (-2.0, 0.2, 2.4), (-0.95, 1.8, 0.6), 90.0, (0.62, 0.8, 1.0), spot_size=0.6, spot_blend=0.6)
    )
    AMB.update(col=(0.20, 0.32, 0.62), a=0.10, b=0.0)
    LA.append(
        lambda: aim(
            "SPOT",
            (-0.6, 9.6, 7.4),
            (0.1, 2.2, 0),
            4200.0,
            (0.60, 0.80, 1.0),
            spot_size=math.radians(44),
            spot_blend=0.35,
            shadow_soft_size=0.06,
        )
    )
    LA.append(lambda: aim("AREA", (0, 13.6, 3.4), (0, -1.5, 0.6), 420.0, (0.55, 0.76, 1.0), size=2.4))
    LA.append(
        lambda: aim(
            "SPOT",
            (-1.1, 3.4, 4.6),
            (0.0, -1.6, 0.3),
            620.0,
            (0.60, 0.80, 1.0),
            spot_size=math.radians(24),
            spot_blend=0.4,
            shadow_soft_size=0.04,
        )
    )
    LA.append(lambda: aim("AREA", (0, -8.0, 3.6), (0, 2, 1), 46.0, (0.45, 0.60, 1.0), size=2.0))
    EA["glare"] = 0.62
    EB["glare"] = 0.0
    LB.append(lambda: point((1.42, -0.02, 2.45), 150.0, (1.0, 0.50, 0.16), 0.10))
    LB.append(
        lambda: aim(
            "SPOT",
            (1.5, 0.1, 2.6),
            (0, -1.6, 0.3),
            330.0,
            (1.0, 0.56, 0.2),
            spot_size=1.0,
            spot_blend=0.6,
            shadow_soft_size=0.04,
        )
    )
    EB["fire"] = 5.0
    EA["fire"] = 1.0


NEARP = 0.075  # leaves close to us: pixels as big as those of the bushes next to her


def nearleaf(n, sc):  # the same bunch or vine at the same size, drawn with bigger pixels
    import nearleaf as N

    return N.make(n, sc * P0_ / NEARP)


P0_ = 1 / 16.0


def huntress():
    bx = lambda y: -1.18 + 0.30 * np.sin(y * 0.75 + 1.0) + 0.085 * np.clip(y, 0, 14)  # a little brook on the left
    bw = lambda y: 0.36 + 0.10 * np.sin(y * 1.7)

    def H(x, y, nx, ny):
        b = block(fnoise(nx, ny, 12, 10, 5, 2) * 0.6 + fnoise(nx, ny, 50, 40, 6, 1) * 0.4, 2)
        k = np.abs(x + 0.1) - 1.9 + (b - 0.5) * 2.4
        e = np.abs(x - bx(y)) - bw(y)
        h = 2 + (k > 0.2) + 2 * (k > 1.2) + 2 * (k > 2.6) + (fnoise(nx, ny, 60, 44, 8, 1) > 0.78)
        return np.where(e < 0.16, np.minimum(h, 1), h)

    br = lambda x, y, nx, ny: np.abs(x - bx(y)) - bw(y) + (fnoise(nx, ny, 60, 50, 9, 1) - 0.5) * 0.16 > 0
    ground2("gr", -14, 14, -8, 12, 0.0, H, br, "litter2", "litter", down=4)
    slab("gr2", -60, 60, 12, 60, 0.12, "litter2")
    slab("brook", -4, 4, -8, 12.2, -0.06, "brook")
    q = RN(5)
    T = [
        (-2.55, 2.6, 0.62),
        (2.6, 3.9, 0.74),
        (-1.55, 8.4, 0.42),
        (1.75, 10.2, 0.52),
        (-3.9, 8.6, 0.8),
        (4.4, 8.2, 0.6),
        (0.95, 15.5, 0.55),
        (-2.1, 14.0, 0.6),
        (3.1, 14.5, 0.62),
        (-4.9, 4.2, 0.7),
        (6.0, 4.6, 0.8),
        (-7.6, 3.4, 0.9),
        (8.6, 3.0, 0.9),
        (-6.5, 11.0, 0.8),
        (7.2, 12.0, 0.8),
    ]
    for i, (x, y, r) in enumerate(T):
        trunk("tr%d" % i, x, y, r, 15.0, 30 + i, "hbarkm", lean=(q.uniform(-0.015, 0.015), q.uniform(-0.01, 0.01)))
    for i in range(44):
        x = q.uniform(-20, 20)
        trunk("tf%d" % i, x, q.uniform(19, 40), q.uniform(0.45, 0.85), 19.0, 80 + i, sides=7)
    mb = MB("br")
    [
        mb.beam(a, b, w, w, "hbark")
        for a, b, w in (
            ((-2.4, 2.4, 4.6), (-1.4, 2.1, 5.2), 0.15),
            ((-1.42, 2.1, 5.18), (-0.7, 1.9, 6.2), 0.10),
            ((-1.6, 2.15, 5.05), (-1.0, 2.0, 5.0), 0.06),
            ((2.4, 3.6, 5.2), (1.5, 3.2, 5.9), 0.17),
            ((1.52, 3.2, 5.88), (1.0, 3.0, 7.0), 0.10),
            ((1.7, 3.25, 5.75), (1.0, 3.0, 5.7), 0.06),
            ((-1.5, 8.3, 6.4), (-0.4, 8.0, 7.4), 0.14),
            ((1.7, 10.0, 6.6), (0.6, 9.8, 7.8), 0.16),
        )
    ]
    mb.build()
    lf = ["h_cr_o", "h_cr_o", "h_cr_r"]  # leaves on the branches and a roof of them above
    for n, x, y, z, sc in (
        (0, -1.0, 1.95, 5.6, 0.8),
        (1, -1.9, 2.0, 5.1, 0.7),
        (1, 1.25, 3.0, 6.2, 0.8),
        (0, 1.9, 3.2, 5.9, 0.8),
        (2, -2.3, 1.7, 6.3, 0.9),
        (2, 2.5, 2.9, 6.7, 0.9),
        (2, -0.7, 7.9, 7.2, 1.0),
        (0, 0.7, 9.7, 7.5, 1.1),
        (1, 1.0, 3.0, 5.35, 0.45),
        (1, -0.95, 1.95, 4.7, 0.4),
        (2, 3.4, 8.0, 7.4, 1.2),
        (2, -3.2, 8.2, 7.6, 1.2),
        (0, -1.5, 8.2, 6.0, 0.8),
        (0, 1.9, 9.8, 6.1, 0.9),
        (1, 0.1, 14.0, 8.2, 1.2),
        (2, -2.0, 13.6, 8.6, 1.3),
        (2, 2.6, 14.0, 8.8, 1.3),
    ):
        n_, sc = nearleaf(lf[n], sc) if y < 4.5 else (lf[n], sc)
        spr(n_, x, y, z, flip=int(x * 10) % 2 > 0, scale=NEARP * 16 if y < 4.5 else sc, trans=0.55, emit=1.0)
        EA["sp_" + n_] = 0.16
        EB["sp_" + n_] = 0.0
    log("fallen", (-3.3, 4.3, 0.22), (2.35, 4.9, 1.45), 0.34, "hbarkm", 11, 3)
    log("l2", (-3.0, -0.2, 0.16), (-1.75, 0.55, 0.2), 0.20, "hbarkm", 9, 5)
    boulder("hold", 2.0, 5.0, 0.7, 0.5, 1.1, 17, "moss")
    mb = MB("ri")
    for x, y, z, w in (
        (-1.98, 2.35, 1.3, 0.42),
        (-2.08, 2.2, 1.75, 0.34),
        (-1.95, 2.3, 2.2, 0.26),
        (1.98, 3.45, 1.5, 0.44),
        (1.94, 3.4, 2.0, 0.34),
        (2.05, 3.35, 2.45, 0.26),
    ):
        mb.box((x, y, z), (w, 0.34, 0.075), "shroomy")
        mb.box((x, y, z - 0.06), (w * 0.7, 0.26, 0.06), "bpage")
    mb.build()
    CO = lambda y: "rgoy"[
        int(
            q.choice(
                4,
                p=[0.52, 0.26, 0.22, 0.0] if y < 2 else [0.34, 0.14, 0.40, 0.12] if y < 9 else [0.12, 0.04, 0.46, 0.38],
            )
        )
    ]
    put = lambda n, x, y, z, sc, f: (
        spr(n, x, y, z, flip=f, scale=sc, trans=0.45, emit=1.0),
        EA.__setitem__("sp_" + n, 0.09),
        EB.__setitem__("sp_" + n, 0.0),
    )
    q = RN(21)
    for i in range(210):  # bushes in all colours along both sides, thicker further away
        y = q.uniform(-3.6, 12.5)
        sg = (-1) ** i
        x = (0.35 if sg > 0 else -0.2) + sg * (1.35 + 0.05 * max(0, y) + abs(q.normal(0, 1.25)))
        if abs(x - bx(y)) < 0.62 or (y < 0.2 and abs(x) < 1.55):
            continue
        put(
            "h_sh_%s%d" % (CO(y), int(q.random() < 0.45)),
            x,
            y,
            0.08,
            q.uniform(0.74, 0.90) * (1 + 0.02 * max(0, y)),
            q.random() < 0.5,
        )
    for i in range(150):  # tree crowns behind each other, a gap of light in the middle
        y = q.uniform(8.5, 24)
        x = q.uniform(-0.55 * y - 1, 0.55 * y + 1)
        z = q.uniform(0.3, 11.5)
        if abs(x - 0.2) < 0.55 + 0.035 * y and 1.2 < z < 6.8 + 0.12 * y:
            continue
        put("h_cr_%s" % CO(y), x, y, z, q.uniform(0.85, 1.05), q.random() < 0.5)
    for n, x, y, z, sc in (
        (0, -1.25, 2.05, 3.1, 0.85),
        (1, -0.98, 1.95, 3.4, 0.75),
        (2, 1.45, 3.1, 4.0, 0.8),
        (0, 1.72, 3.2, 3.7, 0.8),
        (1, 0.62, 3.0, 4.6, 0.7),
        (2, -1.75, 2.1, 3.0, 0.8),
    ):
        spr(nearleaf("h_vine%d" % n, sc)[0], x, y, z, scale=NEARP * 16, trans=0.4)
    for i in range(16):
        y = q.uniform(-1.6, 6)
        x = (
            float(bx(y)) + q.choice((-1, 1)) * q.uniform(0.48, 0.8)
            if i % 2
            else q.choice((-1, 1)) * q.uniform(1.25, 1.8) + 0.2
        )
        if abs(x - bx(y)) > 0.45:
            put("h_flw", x, y, 0.12, q.uniform(0.7, 0.95), False)
    for x, y in ((-1.5, 2.2), (-0.62, 3.9), (-1.3, -0.65), (-1.05, 1.0), (-0.85, -2.9)):
        boulder("st%d" % int(x * 100), x, y, 0.26, 0.2, 0.16, int(abs(x * 50)), "moss", -0.08)
    ok = lambda x, y, q: abs(x - 0.35) > 1.35 + 0.10 * max(0, y) and abs(x - bx(y)) > 0.62
    scatter(["h_bush0", "h_bush1", "h_bush2"], 40, 6, (-12, 12), (4.6, 13), 0.12, (0.9, 1.35), ok)
    scatter(
        ["h_frn0", "h_frn1", "h_frn2"],
        90,
        8,
        (-9, 9),
        (-4, 11),
        0.12,
        (0.8, 1.25),
        lambda x, y, q: abs(x - 0.25) > 1.0 + 0.05 * max(0, y) and abs(x - bx(y)) > 0.5,
        0.5,
    )
    scatter(
        ["h_fern0", "h_fern1"],
        26,
        18,
        (-9, 9),
        (-4, 6),
        0.12,
        (0.7, 1.0),
        lambda x, y, q: abs(x) > 1.5 and abs(x - bx(y)) > 0.5,
    )
    scatter(["h_bush0", "h_bush2"], 60, 9, (-24, 24), (13, 26), 0.1, (1.2, 2.0))
    boulder("bo1", 2.2, 0.4, 0.8, 0.55, 0.6, 4, "moss")
    boulder("bo4", 4.6, 1.5, 1.2, 0.8, 0.8, 7, "rock")
    boulder("bo5", -4.6, 1.0, 0.9, 0.6, 0.5, 8, "rock")
    q = RN(12)
    for x, y in ((-1.72, -1.2), (-1.62, -1.0), (1.05, -3.0), (1.5, -2.5), (1.62, -2.35), (-0.30, 2.2), (1.35, 1.3)):
        spr("h_shroom" if q.random() < 0.45 else "h_shroom1", x, y, 0.16, emit=1.0, trans=0.0, scale=0.8)
    backdrop("h_skyh", e=1.25)
    AMB.update(col=(0.85, 0.40, 0.42), a=0.40, b=0.0)
    LA.append(lambda: aim("AREA", (-4, -7, 8), (0, 1, 1), 620.0, (0.86, 0.62, 0.62), size=5.0))
    LA.append(
        lambda: aim("SPOT", (0, -7.5, 4.5), (0, -1.5, 0.4), 150.0, (0.7, 0.72, 1.0), spot_size=0.4, spot_blend=0.8)
    )
    LB.append(lambda: aim("SUN", (5.5, 10, 9.5), (0, 0, 0), 6.0, (1.0, 0.62, 0.36), angle=0.012))
    LB.append(
        lambda: aim(
            "SPOT",
            (2.6, 2.2, 6.4),
            (-0.05, -1.9, 0.1),
            5200.0,
            (1.0, 0.74, 0.48),
            spot_size=math.radians(27),
            spot_blend=0.30,
            shadow_soft_size=0.02,
        )
    )
    LB.append(lambda: aim("AREA", (0, 13, 7), (0, 4, 2), 900.0, (1.0, 0.62, 0.42), size=5.0))
    EA["sp_h_shroom"] = EA["sp_h_shroom1"] = 0.55
    EB["sp_h_shroom"] = EB["sp_h_shroom1"] = 0.0
    EA["brook"] = 0.42
    EB["brook"] = 0.0


def duelist():
    path = lambda y: 0.55 * np.sin(y * 0.42 + 0.62) * np.clip((y + 1.5) / 5, 0, 1.4)

    def H(x, y, nx, ny):
        b = block(fnoise(nx, ny, 12, 10, 5, 2) * 0.6 + fnoise(nx, ny, 50, 40, 6, 1) * 0.4, 2)
        d = np.abs(x - path(y)) - (1.02 - 0.03 * np.clip(y, 0, 9))
        s = np.clip(d, 0, 9)
        return np.round(
            2
            + (d > 0) * 2
            + TPU * (0.34 * s**1.15) * (0.65 + 0.7 * b)
            - TPU * 0.045 * np.clip(y - 2, 0, 20) * (1)
            + (fnoise(nx, ny, 60, 50, 8, 1) > 0.8)
        )

    def on(x, y, nx, ny):
        return np.abs(x - path(y)) < 1.02 - 0.03 * np.clip(y, 0, 9) + 0.20 * (fnoise(nx, ny, 40, 40, 9, 1) - 0.5)

    nx, ny, X, Y, xc, yc = grid(-12, 12, -8, 13)
    HH = H(xc, yc, nx, ny)
    P = np.stack([X, Y, np.full_like(X, 0.0)], -1)
    N = np.zeros_like(P)
    N[..., 2] = 1
    o = on(xc, yc, nx, ny)
    hp = np.round(2 - TPU * 0.045 * np.clip(yc - 2, 0, 20) + (fnoise(nx, ny, 70, 60, 11, 1) > 0.72))
    HH = np.where(o, hp, HH).astype(int)
    mn = HH.min() - 3
    P[..., 2] = mn / TPU
    steps("path2", P, N, HH - mn, o, "gravel", "gravel", down=0)
    steps("heath2", P, N, HH - mn, ~o, "heath", "heath", down=0)

    def z(x, y):
        i, j = int((x + 12) * TPU), int((y + 8) * TPU)
        return HH[min(ny - 1, max(0, j)), min(nx - 1, max(0, i))] / TPU

    off = lambda e: (lambda x, y, q: abs(x - path(y)) > 1.05 + e + q.uniform(0, 0.3))
    scatter(
        ["h_hx0", "h_hx1", "h_hx2"],
        430,
        6,
        (-11.5, 11.5),
        (-3.6, 12.5),
        lambda x, y: z(x, y) - 0.06,
        (0.62, 0.92),
        lambda x, y, q: off(0.40 + 0.055 * max(0, y))(x, y, q),
        0.55,
    )
    scatter(
        ["h_hx3", "h_hx1"],
        60,
        16,
        (-3.2, 3.2),
        (-4.2, 9),
        lambda x, y: z(x, y) - 0.05,
        (0.5, 0.75),
        lambda x, y, q: 0.12 < abs(x - path(y)) - 1.05 < 0.6,
        0.55,
    )
    scatter(
        ["h_gr0", "h_gr1", "h_gr2"],
        120,
        17,
        (-3.4, 3.4),
        (-5, 10),
        lambda x, y: z(x, y) - 0.03,
        (0.5, 0.85),
        lambda x, y, q: -0.12 < abs(x - path(y)) - 1.0 < 0.55,
        0.5,
    )
    scatter(["h_och0", "h_och1"], 60, 7, (-9, 9), (-3, 11), z, (0.75, 1.05), off(0.3), 0.5)
    for i, (x, y, r, h) in enumerate(
        (
            (-1.7, -0.5, 0.34, 0.30),
            (-2.5, 1.1, 0.7, 0.7),
            (1.95, -1.0, 0.42, 0.36),
            (2.2, 0.9, 0.45, 0.45),
            (1.5, 2.6, 0.35, 0.35),
            (-1.6, 3.2, 0.42, 0.45),
            (3.3, -0.4, 0.9, 0.8),
            (-3.8, -0.8, 0.8, 0.7),
            (2.9, 3.6, 0.6, 0.6),
            (-3.2, 4.4, 0.7, 0.7),
            (1.65, -3.2, 0.36, 0.28),
            (-1.65, -3.0, 0.32, 0.24),
        )
    ):
        boulder("bd%d" % i, x, y, r, r * 0.72, h, 60 + i, "moss" if i % 3 else "rock", z(x, y) - 0.12)
    slab("val", -60, 60, 13, 60, -1.6, "heath", 2.0)
    spr("h_mtd2", -2, 22, -2.4, scale=1.7, trans=0.0)
    spr("h_mtd1", 3, 36, -2.4, scale=3.1, trans=0.0)
    spr("h_mtd0", -2.6, 54, 1.2, scale=5.6, trans=0.0)
    for i, (k, x, y, s, zz) in enumerate(
        (
            (0, -5, 18, 2.0, -2.2),
            (1, 4, 20, 2.2, -2.6),
            (2, -1, 29, 3.0, -2.8),
            (1, -9, 31, 3.2, -2.4),
            (0, 9, 38, 3.6, -2.4),
            (2, -4, 46, 4.2, -2.2),
            (1, 9, 48, 4.2, -1.8),
        )
    ):
        spr("h_mist%d" % k, x, y, zz, flip=i % 2 > 0, scale=s, trans=0.5)
    backdrop("h_skyd")
    AMB.update(col=(0.60, 0.56, 0.95), a=0.62, b=0.0)
    LB.append(lambda: aim("SUN", (8.0, -5.0, 3.2), (0, 0, 0), 1.7, (1.0, 0.50, 0.28), angle=0.02))
    LA.append(lambda: aim("SUN", (-3, -6, 8), (0, 2, 0), 1.5, (0.78, 0.76, 1.0), angle=0.05))
    LB.append(lambda: aim("SUN", (5.0, 4.6, 6.4), (0, 0, 0), 4.4, (1.0, 0.56, 0.32), angle=0.012))
    LB.append(
        lambda: aim(
            "SPOT",
            (3.2, 1.8, 5.4),
            (0.1, -1.5, 0.3),
            900.0,
            (1.0, 0.66, 0.42),
            spot_size=math.radians(24),
            spot_blend=0.5,
            shadow_soft_size=0.04,
        )
    )


def cleric():
    slab("floor", -16, 16, -9, 2.6, 0.0, "ctile")
    mb = MB("st")
    for i in range(3):
        mb.box((0, 2.6 + i * 0.75 + 3.0, 0.14 + 0.28 * i), (24, 6.0, 0.28), "sand", (0, 0, 0), 0)
    WX = 2.55
    y = 8.4
    mb.box((0, y + 0.3, 1.2), (26, 0.6, 2.4), "sand2")
    [mb.box((sg * (WX + 6.2), y + 0.3, 6.0), (12.0, 0.6, 12.0), "sand2") for sg in (-1, 1)]
    mb.box((0, y - 0.05, 2.36), (6.6, 0.7, 0.24), "sand")
    mb.box((0, y - 0.02, 0.95), (6.4, 0.5, 0.14), "sand")
    for i in range(9):
        x = -2.8 + i * 0.7
        mb.box((x, y - 0.06, 1.6), (0.12, 0.24, 1.2), "sand")
        mb.beam((x, y - 0.06, 2.05), (x + 0.35, y - 0.06, 2.24), 0.10, 0.2, "sand")
        mb.beam((x + 0.7, y - 0.06, 2.05), (x + 0.35, y - 0.06, 2.24), 0.10, 0.2, "sand")
    for x in (-2.62, -0.92, 0.92, 2.62):
        mb.box((x, y - 0.02, 6.6), (0.26, 0.42, 8.6), "sand")
        mb.box((x, y - 0.18, 6.6), (0.10, 0.16, 8.6), "sand2")
    for c, w in ((-1.77, 0.85), (0, 0.92), (1.77, 0.85)):  # pointed tracery, bent like a gothic arch
        bz = 4.6 if c else 4.15
        A_ = [(1.0, 0.0), (0.93, 0.34), (0.76, 0.66), (0.46, 0.94), (0.0, 1.18)]
        for sg in (-1, 1):
            [
                mb.beam(
                    (c + sg * w * A_[k][0], y - 0.05, bz + A_[k][1]),
                    (c + sg * w * A_[k + 1][0], y - 0.05, bz + A_[k + 1][1]),
                    0.13,
                    0.26,
                    "sand",
                )
                for k in range(4)
            ]
        if c:
            a = np.linspace(0, 2 * math.pi, 13)
            [
                mb.beam(
                    (c + 0.42 * math.cos(a[k]), y - 0.05, 6.45 + 0.42 * math.sin(a[k])),
                    (c + 0.42 * math.cos(a[k + 1]), y - 0.05, 6.45 + 0.42 * math.sin(a[k + 1])),
                    0.11,
                    0.22,
                    "sand",
                )
                for k in range(12)
            ]
    mb.build()
    m = mat("glass", "h_glass", emit=1.0)
    mb = MB("glass")
    mb.face(
        [(-2.7, y + 0.05, 2.3), (2.7, y + 0.05, 2.3), (2.7, y + 0.05, 11.3), (-2.7, y + 0.05, 11.3)],
        [((72 - 43) / 144, 0.10), ((72 + 43) / 144, 0.10), ((72 + 43) / 144, 1.10), ((72 - 43) / 144, 1.10)],
        "glass",
    )
    mb.build()
    PTS["sun"] = (0, y, 7.5)
    PTS["win"] = (0, y, 5.5)
    n = m.node_tree.nodes
    l = m.node_tree.links
    tx = [q for q in n if q.type == "TEX_IMAGE"][0]
    tp = n.new("ShaderNodeBsdfTransparent")
    ga = n.new("ShaderNodeGamma")
    ga.inputs[1].default_value = 1.5
    l.new(tx.outputs["Color"], ga.inputs[0])
    l.new(ga.outputs[0], tp.inputs["Color"])
    em = n.new("ShaderNodeEmission")
    em.name = "gl"
    l.new(tx.outputs["Color"], em.inputs["Color"])
    ad = n.new("ShaderNodeAddShader")
    l.new(tp.outputs[0], ad.inputs[0])
    l.new(em.outputs[0], ad.inputs[1])
    l.new(ad.outputs[0], n["Material Output"].inputs["Surface"])
    for sg in (-1, 1):
        for x, yy, r in ((2.55, 5.3, 0.42), (2.42, 1.0, 0.40), (6.4, 4.6, 0.5), (6.6, 0.4, 0.56)):
            trunk("col%d%d%d" % (sg, int(x * 10), int(yy * 10)), sg * x, yy, r, 13.0, 40, "sand", 10, 0.0)
            mb = MB("cb")
            [
                mb.box((sg * x, yy, zz), (2 * r + e, 2 * r + e, h), "sand2")
                for zz, e, h in ((0.2, 0.5, 0.4), (0.5, 0.3, 0.22), (0.68, 0.14, 0.16))
            ]
            mb.build()
    mb = MB("alt")
    mb.box((0, 5.9, 1.02), (1.5, 0.62, 0.36), "sand2")
    mb.box((0, 5.9, 1.34), (1.1, 0.46, 0.36), "sand")
    mb.box((0, 5.9, 1.60), (1.5, 0.62, 0.16), "sand2")
    mb.box((0, 5.62, 1.40), (0.62, 0.06, 0.62), "altcl")
    [mb.box((0, 5.585, zz), (0.34, 0.04, 0.0625), "bgold") for zz in (1.14,)]
    mb.box((0, 5.585, 1.42), (0.0625, 0.04, 0.34), "bgold")
    mb.box((0, 5.582, 1.46), (0.22, 0.04, 0.0625), "bgold")
    mb.build()
    spr("h_open", 0, 5.6, 1.93, trans=0.0, emit=1.0, scale=1.3)
    EA["sp_h_open"] = 0.16
    EB["sp_h_open"] = 0.10
    PTS["book"] = (0, 5.6, 2.2)
    q = RN(6)
    mb = MB("can")
    m = mat("wax", tint=(0.92, 0.84, 0.70))
    PTS["can"] = []
    for x, yy, h in (
        (-1.75, 2.35, 0.42),
        (-1.95, 2.5, 0.6),
        (-1.55, 2.55, 0.3),
        (1.75, 2.4, 0.55),
        (1.95, 2.5, 0.36),
        (1.58, 2.6, 0.7),
        (-1.85, 3.15, 0.5),
        (1.9, 3.2, 0.44),
    ):
        zz = 0.0 if yy < 2.6 else 0.28
        mb.box((x, yy, zz + h / 2), (0.13, 0.13, h), "wax")
        PTS["can"].append((x, yy - 0.08, zz + h + 0.12))
        ribbon(
            "c%d" % int(x * 100 + yy * 10),
            (lambda a, b, c: lambda t: np.array([a, b - 0.04, c + 0.02 + 0.22 * t]))(x, yy, zz + h),
            0.15,
            0.24,
            int(q.integers(99)),
            0.95,
            1.5,
        )
    mb.build()
    AMB.update(col=(0.52, 0.38, 0.62), a=0.13, b=0.0)
    LA.append(lambda: aim("AREA", (0, -7.5, 6.5), (0, 2, 1.5), 80.0, (0.66, 0.50, 0.86), size=4.0))
    LA.append(lambda: aim("AREA", (-5.4, 2.4, 7), (-2.6, 4.8, 3.0), 70.0, (1.0, 0.72, 0.52), size=2.0))
    LB.append(
        lambda: aim(
            "SPOT",
            (-0.6, 7.7, 8.6),
            (0, -1.7, 0.1),
            1500.0,
            (1.0, 0.78, 0.58),
            spot_size=math.radians(24),
            spot_blend=0.4,
            shadow_soft_size=0.05,
        )
    )
    LB.append(lambda: aim("SUN", (0, 9.0, 7.5), (0, 0, 0), 11.0, (1.0, 0.86, 0.70), angle=0.006))
    LB.append(lambda: aim("AREA", (0, 8.1, 6.0), (0, -1.0, 0), 300.0, (1.0, 0.46, 0.62), size=4.0))
    LB.append(lambda: [point(p, 5.0, (1.0, 0.55, 0.22), 0.05) for p in PTS["can"]])
    LB.append(lambda: point((0, 5.75, 2.9), 7.0, (1.0, 0.80, 0.40), 0.12))
    EA["glass"] = 0.55
    EB["glass"] = 0.20
    EB["fire"] = 7.0
    EA["fire"] = 1.0


def point(p, e, c, r=0.12):
    l = bpy.data.lights.new("p", "POINT")
    l.energy = e
    l.color = c
    l.shadow_soft_size = r
    q = bpy.data.objects.new("p", l)
    q.location = p
    COL.objects.link(q)


def aim(kind, p, to, e, c, **k):
    l = bpy.data.lights.new("l", kind)
    l.energy = e
    l.color = c
    [setattr(l, a_, b_) for a_, b_ in k.items()]
    q = bpy.data.objects.new("l", l)
    q.location = p
    q.rotation_euler = (Vector(to) - Vector(p)).to_track_quat("-Z", "Y").to_euler()
    COL.objects.link(q)
    q.visible_glossy = False
    return q


mat("paper2", tint=(0.55, 0.46, 0.34))
GZ = dict(
    oni=0.055, warrior=0.18, mage=0.02, rogue=0.05, huntress=0.12, duelist=0.12, cleric=0.0, entrance=0.05
)  # height of the ground under the hero
ALL = dict(oni=oni, warrior=warrior, rogue=rogue, huntress=huntress, duelist=duelist, cleric=cleric)
