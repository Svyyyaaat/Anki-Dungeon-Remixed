# building blocks: boxes, tiled roofs, snow, pixel sprites as standing planes. every surface gets 16 texture pixels per unit
import bpy, math, numpy as np
from mathutils import Vector, Matrix, Euler
from paths import TEX

TPU = 16.0
bpy.ops.wm.read_factory_settings(use_empty=True)
S = bpy.context.scene
COL = S.collection
rng = np.random.default_rng(5)
IMG = {}
MAT = {}


def img(p):
    if p not in IMG:
        IMG[p] = bpy.data.images.load(TEX + p + ".png" if "/" not in p else p)
    return IMG[p]


def mat(name, tex=None, rough=0.9, spec=0.15, emit=0.0, emitcol=None, alpha=False, tint=None, trans=0.0, ext="REPEAT"):
    if name in MAT:
        return MAT[name]
    m = bpy.data.materials.new(name)
    m.use_nodes = True
    n = m.node_tree.nodes
    l = m.node_tree.links
    b = n["Principled BSDF"]
    b.inputs["Roughness"].default_value = rough
    b.inputs["Specular IOR Level"].default_value = spec
    if tex:
        t = n.new("ShaderNodeTexImage")
        t.image = img(tex)
        t.interpolation = "Closest"
        t.extension = ext
        c = t.outputs["Color"]
        if tint:
            x = n.new("ShaderNodeMix")
            x.data_type = "RGBA"
            x.blend_type = "MULTIPLY"
            x.inputs[0].default_value = 1
            l.new(c, x.inputs[6])
            x.inputs[7].default_value = (*tint, 1)
            c = x.outputs[2]
        l.new(c, b.inputs["Base Color"])
        if emit:
            if emitcol:
                y = n.new("ShaderNodeMix")
                y.data_type = "RGBA"
                y.blend_type = "MULTIPLY"
                y.inputs[0].default_value = 1
                l.new(c, y.inputs[6])
                y.inputs[7].default_value = (*emitcol, 1)
                l.new(y.outputs[2], b.inputs["Emission Color"])
            else:
                l.new(c, b.inputs["Emission Color"])
            b.inputs["Emission Strength"].default_value = emit
        if alpha:
            l.new(t.outputs["Alpha"], b.inputs["Alpha"])
        if trans:  # thin things (paper, grass, her): light from behind shines through
            tr = n.new("ShaderNodeBsdfTranslucent")
            l.new(c, tr.inputs["Color"])
            mx = n.new("ShaderNodeMixShader")
            mx.inputs[0].default_value = trans
            o = n["Material Output"]
            l.new(b.outputs[0], mx.inputs[1])
            l.new(tr.outputs[0], mx.inputs[2])
            if alpha:
                tp = n.new("ShaderNodeBsdfTransparent")
                m2 = n.new("ShaderNodeMixShader")
                l.new(t.outputs["Alpha"], m2.inputs[0])
                l.new(tp.outputs[0], m2.inputs[1])
                l.new(mx.outputs[0], m2.inputs[2])
                l.new(m2.outputs[0], o.inputs["Surface"])
            else:
                l.new(mx.outputs[0], o.inputs["Surface"])
    else:
        b.inputs["Base Color"].default_value = (*(tint or (0.5, 0.5, 0.5)), 1)
        if emit:
            b.inputs["Emission Color"].default_value = (*(emitcol or tint), 1)
            b.inputs["Emission Strength"].default_value = emit
    aov(m)
    MAT[name] = m
    return m


FID = [1]


def aov(m):  # which face, which pixel on it: written into extra pictures
    n = m.node_tree.nodes
    l = m.node_tree.links
    a = n.new("ShaderNodeAttribute")
    a.attribute_name = "fid"
    o = n.new("ShaderNodeOutputAOV")
    o.aov_name = "fid"
    l.new(a.outputs["Fac"], o.inputs["Value"])
    a = n.new("ShaderNodeUVMap")
    a.uv_map = "L"
    o = n.new("ShaderNodeOutputAOV")
    o.aov_name = "loc"
    l.new(a.outputs["UV"], o.inputs["Color"])
    a = n.new("ShaderNodeAttribute")
    a.attribute_name = "dim"
    o = n.new("ShaderNodeOutputAOV")
    o.aov_name = "dim"
    l.new(a.outputs["Color"], o.inputs["Color"])


def tag(me, loc, dim):  # loc: pixel coordinates per corner, dim: (w,h,edge code) per face
    n = len(me.polygons)
    f = np.arange(FID[0], FID[0] + n, dtype=np.float32)
    FID[0] += n
    me.uv_layers.new(name="L").data.foreach_set("uv", np.asarray(loc, np.float32).ravel())
    me.attributes.new("fid", "FLOAT", "FACE").data.foreach_set("value", f)
    me.attributes.new("dim", "FLOAT_VECTOR", "FACE").data.foreach_set("vector", np.asarray(dim, np.float32).ravel())
    me.uv_layers["UV"].active_render = True
    me.uv_layers.active = me.uv_layers["UV"]


class MB:  # collects faces, then becomes one object
    def __init__(s, name):
        s.n = name
        s.v = []
        s.f = []
        s.uv = []
        s.mi = []
        s.m = []
        s.loc = []
        s.dim = []

    def idx(s, m):
        if m not in s.m:
            s.m.append(m)
        return s.m.index(m)

    def face(s, p, uv, m, loc=None, dim=(0, 0, 0)):
        i = len(s.v)
        s.v += [tuple(q) for q in p]
        s.f.append(tuple(range(i, i + len(p))))
        s.uv += uv
        s.mi.append(s.idx(m))
        if loc is None:
            tx = [n for n in MAT[m].node_tree.nodes if n.type == "TEX_IMAGE"]
            w, h = tx[0].image.size if tx else (64, 64)
            loc = [(u * w + 4096, v * h + 4096) for u, v in uv]
        s.loc += loc
        s.dim.append(dim)

    def box(s, c, size, m, rot=(0, 0, 0), grain=None, skip=(), whole=True):  # whole: made of whole pixels
        t = MAT[m]
        tx = [n for n in t.node_tree.nodes if n.type == "TEX_IMAGE"]
        tw, th = tx[0].image.size if tx else (64, 64)
        M = Euler(rot).to_matrix() if not isinstance(rot, Matrix) else rot
        c = Vector(c)
        size = [max(1, round(q * TPU)) / TPU for q in size] if whole else size
        h = [q / 2 for q in size]
        g = int(np.argmax(size)) if grain is None else grain
        for a in range(3):
            b, d = [(1, 2), (2, 0), (0, 1)][a]
            for sg in (-1, 1):
                if (a, sg) in skip:
                    continue
                U, V = (b, d) if b == g else (d, b) if d == g else (b, d)
                ou, ov = int(rng.integers(tw)), int(rng.integers(th))
                ps = []
                us = []
                ls = []
                for x, y in ((-1, -1), (1, -1), (1, 1), (-1, 1)):
                    q = [0, 0, 0]
                    q[a] = sg * h[a]
                    q[b] = x * h[b]
                    q[d] = y * h[d]
                    ps.append(c + M @ Vector(q))
                    us.append(((ou + (q[U] + h[U]) * TPU) / tw, (ov + (q[V] + h[V]) * TPU) / th))
                    ls.append(((q[U] + h[U]) * TPU, (q[V] + h[V]) * TPU))
                # edges: a light line on top or in front, a dark one below and at the sides
                eU = M @ Vector([1.0 if k == U else 0.0 for k in range(3)])
                eV = M @ Vector([1.0 if k == V else 0.0 for k in range(3)])
                nn = (M @ Vector([sg * 1.0 if k == a else 0.0 for k in range(3)])).z
                g_ = (lambda e: e.z) if abs(nn) < 0.7 else (lambda e: -e.y)
                code = 0
                for e, k0 in ((eU, 1), (eV, 9)):
                    t = g_(e)
                    lo, hi = (1, 2) if t > 0.5 else (2, 1) if t < -0.5 else (1, 1)
                    code += k0 * lo + k0 * 3 * hi
                if sg < 0:
                    ps.reverse()
                    us.reverse()
                    ls.reverse()
                s.face(ps, us, m, ls, (size[U] * TPU, size[V] * TPU, code))

    def beam(s, a, b, w, h, m, roll=0.0, over=0.0):  # box from a to b
        a, b = Vector(a), Vector(b)
        d = b - a
        L = d.length + over
        x = d.normalized()
        up = Vector((0, 0, 1)) if abs(x.z) < 0.95 else Vector((0, 1, 0))
        y = up.cross(x).normalized()
        z = x.cross(y)
        M = Matrix((x, y, z)).transposed()
        if roll:
            M = M @ Euler((roll, 0, 0)).to_matrix()
        s.box((a + b) / 2, (L, w, h), m, M, 0)

    def build(s, smooth=False):
        me = bpy.data.meshes.new(s.n)
        me.from_pydata(s.v, [], s.f)
        u = me.uv_layers.new(name="UV")
        u.data.foreach_set("uv", np.array(s.uv, np.float32).ravel())
        me.polygons.foreach_set("material_index", np.array(s.mi, np.int32))
        for m in s.m:
            me.materials.append(MAT[m])
        tag(me, s.loc, s.dim)
        me.update()
        o = bpy.data.objects.new(s.n, me)
        COL.objects.link(o)
        if smooth:
            me.shade_smooth()
        return o


def field(
    name, P, B, mask, m, smooth=True, uv=None
):  # sheet of square cells P (ny+1,nx+1,3) with walls down to B where it ends
    ny, nx = mask.shape
    vid = np.arange((ny + 1) * (nx + 1)).reshape(ny + 1, nx + 1)
    V = [P.reshape(-1, 3), B.reshape(-1, 3)]
    N = (ny + 1) * (nx + 1)
    F = []
    U = []
    j, i = np.nonzero(mask)
    q = np.stack([vid[j, i], vid[j, i + 1], vid[j + 1, i + 1], vid[j + 1, i]], 1)
    tw, th = [n for n in MAT[m].node_tree.nodes if n.type == "TEX_IMAGE"][0].image.size
    u0, v0 = (i + 0.5) / tw, (j + 0.5) / th
    F.append(q)
    U.append(np.repeat(np.stack([u0, v0], 1)[:, None], 4, 1))
    nt = len(q)
    pm = np.pad(mask, 1)
    for dj, di, (a, b) in (
        (0, -1, ((1, 0), (0, 0))),
        (0, 1, ((0, 1), (1, 1))),
        (-1, 0, ((0, 0), (0, 1))),
        (1, 0, ((1, 1), (1, 0))),
    ):
        e = mask & ~pm[1 + dj : 1 + dj + ny, 1 + di : 1 + di + nx]
        j, i = np.nonzero(e)
        if len(j):
            F.append(
                np.stack(
                    [
                        vid[j + b[0], i + b[1]],
                        vid[j + a[0], i + a[1]],
                        vid[j + a[0], i + a[1]] + N,
                        vid[j + b[0], i + b[1]] + N,
                    ],
                    1,
                )[:, ::-1]
            )
            U.append(np.repeat(np.stack([(i + 0.5) / tw, (j + 0.5) / th], 1)[:, None], 4, 1))
    F = np.concatenate(F)
    U = np.concatenate(U).reshape(-1, 2)
    V = np.concatenate(V)
    me = bpy.data.meshes.new(name)
    me.vertices.add(len(V))
    me.vertices.foreach_set("co", V.astype(np.float32).ravel())
    me.loops.add(F.size)
    me.loops.foreach_set("vertex_index", F.astype(np.int32).ravel())
    me.polygons.add(len(F))
    me.polygons.foreach_set("loop_start", np.arange(0, F.size, 4, dtype=np.int32))
    me.polygons.foreach_set("loop_total", np.full(len(F), 4, np.int32))
    me.uv_layers.new(name="UV").data.foreach_set("uv", U.astype(np.float32).ravel())
    me.materials.append(MAT[m])
    sm = np.zeros(len(F), bool)
    sm[:nt] = smooth[mask] if isinstance(smooth, np.ndarray) else smooth
    me.update(calc_edges=True)
    tag(me, np.tile([[0.5, 0.5]], (F.size, 1)), np.zeros((len(F), 3)))
    o = bpy.data.objects.new(name, me)
    COL.objects.link(o)
    return o


def fnoise(w, h, cx, cy, seed, o=3):  # smooth noise 0..1, not repeating
    r = np.random.default_rng(seed)
    out = np.zeros((h, w))
    t = 0
    for k in range(o):
        nx, ny = int(cx * 2**k) + 3, int(cy * 2**k) + 3
        g = r.random((ny, nx))
        x = np.linspace(0, nx - 2.001, w)
        y = np.linspace(0, ny - 2.001, h)
        a = x.astype(int)
        b = y.astype(int)
        fx = x - a
        fy = (y - b)[:, None]
        fx = fx * fx * (3 - 2 * fx)
        fy = fy * fy * (3 - 2 * fy)
        out += 0.5**k * (
            (g[np.ix_(b, a)] * (1 - fx) + g[np.ix_(b, a + 1)] * fx) * (1 - fy)
            + (g[np.ix_(b + 1, a)] * (1 - fx) + g[np.ix_(b + 1, a + 1)] * fx) * fy
        )
        t += 0.5**k
    return out / t


REC = []  # every flat plant or thing, because those can move in the game


def sprite(
    name, png, x, y, z, w, h, cam=None, trans=0.45, scale=1.0, flip=False, emit=0.0, lean=0.0
):  # pixel picture standing in the world, feet at (x,y,z), one face per pixel
    m = mat("sp_" + name, png, trans=trans, ext="CLIP", emit=emit, spec=0)
    I = np.empty(w * h * 4, np.float32)
    img(png).pixels.foreach_get(I)
    I = I.reshape(h, w, 4)
    I = I[:, ::-1] if flip else I
    j, i = np.nonzero(I[..., 3] > 0.5)
    q = scale / TPU
    X = np.stack([x + (i + d - w / 2) * q for d in (0, 1, 1, 0)], 1)
    K = np.stack([(j + d) * q for d in (0, 0, 1, 1)], 1)
    V = np.stack([X, y + K * math.sin(lean), z + K * math.cos(lean)], -1)
    u = (w - 1 - i if flip else i) + 0.5
    U = np.repeat(np.stack([u / w, (j + 0.5) / h], 1)[:, None], 4, 1)
    first = FID[0]
    o = quads(name, V, U, m)
    at = dict(name=name, png=png, x=float(x), y=float(y), z=float(z), w=w, h=h, scale=float(scale), flip=bool(flip))
    REC.append((dict(at, lean=float(lean), tpu=float(TPU), f0=int(first), n=int(FID[0] - first)), o))
    return o


def quads(name, V, U, m, dim=None):  # V (n,4,3), U (n,4,2)
    n = len(V)
    me = bpy.data.meshes.new(name)
    me.vertices.add(n * 4)
    me.vertices.foreach_set("co", V.astype(np.float32).ravel())
    me.loops.add(n * 4)
    me.loops.foreach_set("vertex_index", np.arange(n * 4, dtype=np.int32))
    me.polygons.add(n)
    me.polygons.foreach_set("loop_start", np.arange(0, n * 4, 4, dtype=np.int32))
    me.polygons.foreach_set("loop_total", np.full(n, 4, np.int32))
    me.uv_layers.new(name="UV").data.foreach_set("uv", U.astype(np.float32).ravel())
    me.materials.append(m)
    me.update(calc_edges=True)
    tag(me, np.full((n * 4, 2), 0.5), np.zeros((n, 3)) if dim is None else dim)
    o = bpy.data.objects.new(name, me)
    COL.objects.link(o)
    return o


def steps(
    name, P0, N0, H, mask, top="snow", wall="snowside", down=0, tex0=(0, 0)
):  # snow as whole pixels: P0,N0 corner points and normals (ny+1,nx+1,3), H height of each cell in pixels
    ny, nx = mask.shape
    H = np.where(mask, H, -1).astype(int)
    A = lambda j, i, h: P0[j, i] + N0[j, i] * (h / TPU)[:, None]
    tw, th = [n for n in MAT[top].node_tree.nodes if n.type == "TEX_IMAGE"][0].image.size
    ww, wh = [n for n in MAT[wall].node_tree.nodes if n.type == "TEX_IMAGE"][0].image.size
    j, i = np.nonzero(mask)
    h = H[j, i]
    V = np.stack([A(j, i, h), A(j, i + 1, h), A(j + 1, i + 1, h), A(j + 1, i, h)], 1)
    U = np.repeat(np.stack([(i + tex0[0] + 0.5) / tw, (j + tex0[1] + 0.5) / th], 1)[:, None], 4, 1)
    quads(name, V, U, MAT[top])
    Hp = np.pad(H, 1, constant_values=-1)
    VV = []
    UU = []
    for dj, di, (a, b), ax in (
        (0, -1, ((1, 0), (0, 0)), 1),
        (0, 1, ((0, 1), (1, 1)), 1),
        (-1, 0, ((0, 0), (0, 1)), 0),
        (1, 0, ((1, 1), (1, 0)), 0),
    ):
        nb = Hp[1 + dj : 1 + dj + ny, 1 + di : 1 + di + nx]
        j, i = np.nonzero(mask & (nb < H))
        if not len(j):
            continue
        h = H[j, i]
        lo = np.where(nb[j, i] < 0, -down, nb[j, i])
        cnt = np.maximum(h - lo, 1)
        r = np.repeat(np.arange(len(j)), cnt)
        k = np.arange(len(r)) - np.repeat(np.cumsum(cnt) - cnt, cnt)
        jj, ii, hh, cc = j[r], i[r], h[r], cnt[r]
        VV.append(
            np.stack(
                [
                    A(jj + a[0], ii + a[1], hh - k - 1),
                    A(jj + b[0], ii + b[1], hh - k - 1),
                    A(jj + b[0], ii + b[1], hh - k),
                    A(jj + a[0], ii + a[1], hh - k),
                ],
                1,
            )
        )
        u = (jj if ax else ii) + tex0[ax]
        v = np.where((k == cc - 1) & (cc > 2), wh - 1, np.minimum(k, wh - 2))
        UU.append(np.repeat(np.stack([(u + 0.5) / ww, 1 - (v + 0.5) / wh], 1)[:, None], 4, 1))
    if VV:
        quads(name + "_w", np.concatenate(VV), np.concatenate(UU), MAT[wall])


def voxels(
    mb, rows, o, depth, cols, px=1 / 16.0, ax=(1, 0, 0)
):  # little picture out of 1 pixel boxes, seen from the front. cols: letter -> (material, extra depth)
    for j, r in enumerate(rows):
        i = 0
        while i < len(r):
            c = r[i]
            k = i
            while k < len(r) and r[k] == c:
                k += 1
            if c in cols:
                m, e = cols[c]
                w = (k - i) * px
                d = depth + e
                mb.box(
                    (o[0] + (i + k - len(r)) / 2 * px, o[1] - d / 2, o[2] + (len(rows) - j - 0.5) * px), (w, d, px), m
                )
            i = k
