# things far away made of bigger pixels, halfway between the size of the place's own pixels and of the hero's.
# Import this before "from places import *"
import contextlib, math, os
import numpy as np, kit, house, places as Z, tex_leaves
from PIL import Image
from paths import TEX

P0 = 1 / 16.0  # a pixel close to the camera
PITCH = math.radians(7.71)
dist = lambda y, z=1.0: (y + 10.15) * math.cos(PITCH) - (z - 3.4) * math.sin(PITCH)
sq = lambda y, z=1.0: 0.0107 * 0.9123 * max(2.0, dist(y, z))  # how big a pixel of the hero would be there
want = lambda y, z=1.0: 0.5 * P0 + 0.5 * sq(y, z)


@contextlib.contextmanager
def at(p):  # everything built inside has pixels of this size
    modules = (kit, house, Z)
    old = [m.TPU for m in modules]
    for m in modules:
        m.TPU = 1 / p
    try:
        yield
    finally:
        for m, v in zip(modules, old):
            m.TPU = v


def pix(y, z=1.0, own=P0):
    p = want(y, z)
    return p if p > own * 1.3 else own


def strips(y0, y1, own=P0):  # the ground in strips, further away with bigger cells
    out = []
    y = y0
    while y < y1 - 1e-6:
        p = pix(y, 0.0, own)
        e = y
        while e < y1 and (pix(e, 0.0, own) < p * 1.3):
            e += 0.25
        e = min(e, y1)
        p = pix((y + e) / 2, 0.0, own) if p > own else p
        out.append((y, e, p))
        y = e
    return out


# ---- plants: drawn again with fewer pixels
def squash(n, png, W, H):  # the most typical colour of the pixels that a new one covers
    a = np.asarray(Image.open(TEX + png + ".png").convert("RGBA")).astype(int)
    h, w = a.shape[:2]
    o = np.zeros((H, W, 4), np.uint8)
    for j in range(H):
        for i in range(W):
            b = a[
                int(j * h / H) : max(int(j * h / H) + 1, int((j + 1) * h / H)),
                int(i * w / W) : max(int(i * w / W) + 1, int((i + 1) * w / W)),
            ].reshape(-1, 4)
            k = b[b[:, 3] > 127]
            if len(k) >= 0.38 * len(b):
                m = np.median(k[:, :3], 0)
                o[j, i] = k[np.argmin(np.abs(k[:, :3] - m).sum(1))]
                o[j, i, 3] = 255
    Image.fromarray(o).save(TEX + n + ".png")


NEW = {}  # new picture -> the one it was made from
FACTORS = [1.0, 1.35, 1.6, 1.9, 2.25, 2.7, 3.2, 3.8, 4.5]


def smaller(png, f):
    w, h = kit.img(png).size
    W, H = max(3, round(w / f)), max(3, round(h / f))
    n = "c_%s_%d" % (png, W)
    if n in NEW:
        return n, w / W
    t = "%s_t%d" % (n, os.getpid())  # two renders at once never see half a file
    K = W / w
    if png.startswith("h_cr_"):
        c = png[-1]
        tex_leaves.leafy(t, W, H, ord(c) + 9, tex_leaves.RAMP[c], False, K=K)
    elif png.startswith("h_sh_"):
        c = png[5]
        tex_leaves.leafy(t, W, H, ord(c) + 5 * int(png[-1]), tex_leaves.RAMP[c], K=K)
    else:
        squash(t, png, W, H)
    os.replace(TEX + t + ".png", TEX + n + ".png")
    NEW[n] = png
    return n, w / W


_spr, _trunk = Z.spr, Z.trunk


def spr(png, x, y, z, flip=False, scale=1.0, trans=0.3, emit=0.0, **k):
    if png not in Z.SZ:
        Z.SZ[png] = tuple(kit.img(png).size)
    f = want(y, z + Z.SZ[png][1] * scale * P0 / 2) / (scale * P0)
    if f < 1.3 or y < 0.2:
        return _spr(png, x, y, z, flip=flip, scale=scale, trans=trans, emit=emit, **k)
    f = max(1.0, f * (0.88 if png.startswith("h_cr") else 1.0))
    n, s = smaller(png, min(FACTORS, key=lambda v: abs(math.log(v / f))))
    return _spr(n, x, y, z, flip=flip, scale=scale * s, trans=trans, emit=emit, **k)


def trunk(name, x, y, *a, **k):
    with at(pix(y, 2.0)):
        return _trunk(name, x, y, *a, **k)


def done():  # the new pictures shine like the ones they replace
    for D in (Z.EA, Z.EB):
        for n, o in NEW.items():
            if "sp_" + o in D:
                D["sp_" + n] = D["sp_" + o]


Z.spr, Z.trunk = spr, trunk
