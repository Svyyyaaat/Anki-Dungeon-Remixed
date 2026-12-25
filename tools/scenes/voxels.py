# the heroes' things as real objects: every square of their surface is one pixel, as big as the hero's
import math, os, numpy as np, kit
from PIL import Image
from paths import TEX
from kit import *

hexc = lambda h: tuple(int(h[i : i + 2], 16) for i in (0, 2, 4))
PAL = {}
SC = 1.0


class Thing:
    """collects squares: 4 corners and a colour. put() turns, moves and builds it"""

    def __init__(s, name, rough=0.55, spec=0.4, emit=0.0, metal=0.0):
        s.n = name
        s.q = []
        s.c = []
        s.k = dict(rough=rough, spec=spec)
        s.metal = metal
        s.emit = emit

    def quad(s, p, c):
        s.q.append([tuple(v) for v in p])
        s.c.append(c)

    def sweep(
        s, P, ring, col, cap=True
    ):  # P: points along it, in pixels. ring(k): closed line of points around P[k] as (side, front). col(k,i)
        P = [Vector(p) for p in P]
        R = []
        for k, p in enumerate(P):
            t = (P[min(k + 1, len(P) - 1)] - P[max(k - 1, 0)]).normalized()
            f = Vector((0, -1, 0))
            f = f - t * f.dot(t)
            f = f.normalized() if f.length > 0.05 else Vector((0, 0, 1))
            sd = t.cross(f)
            R.append([p + sd * a + f * b for a, b in ring(k)])
        n = len(R[0])
        for k in range(len(P) - 1):
            for i in range(n):
                c = col(k, i)
                if c:
                    s.quad((R[k][i], R[k][(i + 1) % n], R[k + 1][(i + 1) % n], R[k + 1][i]), c)
        if cap:
            for r, k in ((R[0][::-1], 0), (R[-1], len(P) - 2)):
                m = sum(r, Vector((0, 0, 0))) / n
                c = next((col(k, i) for i in range(n) if col(k, i)), None)
                if c:
                    [s.quad((r[i], r[(i + 1) % n], m, m), c) for i in range(n)]

    def ball(
        s, c, r, n, col, squash=1.0
    ):  # cube blown up to a ball, n squares per side of the cube. col(face,i,j,direction)
        c = Vector(c)
        for f in range(6):
            a = f // 2
            sg = 1 if f % 2 else -1
            b, d = [(1, 2), (2, 0), (0, 1)][a]

            def pt(i, j):
                v = [0, 0, 0]
                v[a] = sg
                v[b] = math.tan((2 * i / n - 1) * math.pi / 4)
                v[d] = math.tan((2 * j / n - 1) * math.pi / 4)
                return Vector(v).normalized()

            for i in range(n):
                for j in range(n):
                    q = [pt(i, j), pt(i + 1, j), pt(i + 1, j + 1), pt(i, j + 1)]
                    q = q if sg > 0 else q[::-1]
                    m = (q[0] + q[2]).normalized()
                    k = col(f, i, j, m)
                    if k:
                        s.quad([c + Vector((v.x, v.y, v.z * squash)) * r for v in q], k)

    def put(s, at, rot=(0, 0, 0), scale=1.0):  # rot: (lean back, lean right, turn) in degrees
        T_ = scale * SC / kit.TPU
        M = (
            Euler((0, math.radians(rot[1]), 0)).to_matrix()
            @ Euler((math.radians(-rot[0]), 0, 0)).to_matrix()
            @ Euler((0, 0, math.radians(rot[2]))).to_matrix()
        )
        at = Vector(at)
        cs = sorted(set(s.c))
        a = np.zeros((1, len(cs), 4), np.uint8)
        a[0] = [(*hexc(c), 255) for c in cs]
        p = TEX + "i3_%s_%d.png" % (s.n, os.getpid())
        Image.fromarray(a).save(p)
        m = mat("i3_" + s.n, p, emit=s.emit, **s.k)
        m.node_tree.nodes["Principled BSDF"].inputs["Metallic"].default_value = s.metal
        V = np.array([[tuple(at + M @ (Vector(v) * T_)) for v in q] for q in s.q])
        U = np.repeat(np.array([[(cs.index(c) + 0.5) / len(cs), 0.5] for c in s.c])[:, None], 4, 1)
        s.obj = quads("i3_" + s.n, V, U, m)
        s.M = M
        s.at = at
        s.T = T_
        return s

    def where(s, p):
        return tuple(s.at + s.M @ (Vector(p) * s.T))


def ngon(w, d, n=8, o=0.5):
    return lambda k: [
        (w * math.cos(2 * math.pi * (i + o) / n), d * math.sin(2 * math.pi * (i + o) / n)) for i in range(n)
    ]


def up(a, b, n=None, bend=lambda t: (0, 0)):  # points from height a to b, one per pixel
    n = n or max(1, round(abs(b - a)))
    return [(bend(i / n)[0], bend(i / n)[1], a + (b - a) * i / n) for i in range(n + 1)]


class Vox(Thing):
    """made of blocks, each one pixel of the hero: (x right, y away, z up) -> colour"""

    def __init__(s, name, **k):
        Thing.__init__(s, name, **k)
        s.b = {}

    def box(s, x0, x1, y0, y1, z0, z1, col):  # both ends belong to it. col: a colour or f(x,y,z)
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    c = col(x, y, z) if callable(col) else col
                    if c:
                        s.b[x, y, z] = c

    def rows(s, R_, x0, top, y0, y1, cols):  # a pixel picture, as thick as y0..y1
        for j, r in enumerate(R_):
            for i, c in enumerate(r):
                if c in cols:
                    s.box(x0 + i, x0 + i, y0, y1, top - j, top - j, cols[c])

    def step(s, f):  # moves whole rows: f(z) -> (x,y)
        s.b = {(x + f(z)[0], y + f(z)[1], z): c for (x, y, z), c in s.b.items()}

    def place(s, at, turn=0.0, hide=(), back=0.0):  # hide: blocks of other things at the same place
        for (x, y, z), c in s.b.items():
            for d in ((1, 0, 0), (-1, 0, 0), (0, 1, 0), (0, -1, 0), (0, 0, 1), (0, 0, -1)):
                n = (x + d[0], y + d[1], z + d[2])
                if n in s.b or any(n in h.b for h in hide):
                    continue
                a = [i for i in range(3) if d[i]][0]
                b, e = [(1, 2), (2, 0), (0, 1)][a]
                q = []
                for u, v in ((-0.5, -0.5), (0.5, -0.5), (0.5, 0.5), (-0.5, 0.5)):
                    k = [x, y, z + 0.5]
                    k[a] += d[a] * 0.5
                    k[b] += u
                    k[e] += v
                    q.append(k)
                s.quad(q if d[a] > 0 else q[::-1], c)
        return s.put(at, (back, 0, turn))
