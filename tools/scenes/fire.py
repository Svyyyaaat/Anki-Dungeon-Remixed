# fire.bin: the squares of the Mage's fire, which the game colours, and the parts of the picture that are in front of it
import json
import struct
import cv2
import numpy as np
from paths import OUT

NOISE = (np.random.default_rng(4).random((64, 8)) * 255).round()  # 64 along, 8 across, repeats


def make(place):  # the wide one. The upright picture is a part of it
    streams = json.load(open(place.file("still", "cold", ".json")))["fire"]
    z = np.load(place.file("still", "large"))["z"]
    H, W = z.shape
    streams = [s for s in streams if s["nl"] > 4]
    squares = []
    for n, s in enumerate(streams):
        p = np.array(s["p"])
        p = np.stack([p[..., 0] * W, (1 - p[..., 1]) * H, p[..., 2]], -1)
        for j in range(s["nw"]):
            for i in range(s["nl"]):
                q = np.array([p[j, i], p[j, i + 1], p[j + 1, i + 1], p[j + 1, i]])
                if q[:, 0].min() >= 0 and q[:, 0].max() <= W:
                    squares.append((n, i, j, q[:, :2], float(q[:, 2].mean())))
    far, near = np.zeros((H, W), np.float32), np.full((H, W), 1e9, np.float32)
    for *_, p, d in squares:
        x0, y0 = np.maximum(np.floor(p.min(0)).astype(int) - 1, 0)
        x1, y1 = np.minimum(np.ceil(p.max(0)).astype(int) + 2, (W, H))
        if x0 < x1 and y0 < y1:
            m = np.zeros((y1 - y0, x1 - x0), np.uint8)
            cv2.fillConvexPoly(m, np.round(p - [x0, y0]).astype(np.int32), 1)
            a, b = far[y0:y1, x0:x1], near[y0:y1, x0:x1]
            a[m > 0], b[m > 0] = np.maximum(a[m > 0], d), np.minimum(b[m > 0], d)
    front = (z < cv2.dilate(far, np.ones((29, 29))) - 0.02) & ~(near < z - 0.02)
    front = front[: H // 2 * 2, : W // 2 * 2].reshape(H // 2, 2, W // 2, 2).mean((1, 3)) >= 0.5
    front = cv2.morphologyEx(front.astype(np.uint8), cv2.MORPH_OPEN, np.ones((2, 2)))
    boxes, open_ = [], {}  # as rectangles
    for y in range(front.shape[0] + 1):
        runs = set()
        if y < front.shape[0] and front[y].any():
            e = np.flatnonzero(np.diff(np.r_[0, front[y], 0]))
            runs = set(zip(e[::2].tolist(), e[1::2].tolist()))
        for r in [k for k in open_ if k not in runs]:
            boxes.append((*r, open_.pop(r), y))
        for r in runs:
            open_.setdefault(r, y)
    number = lambda v: int(np.clip(round(v), -32768, 32767))
    squares.sort(key=lambda c: -c[4])
    o = struct.pack(">h", len(squares)) + NOISE.astype(np.uint8).tobytes() + struct.pack(">b", len(streams))
    for s in streams:
        o += struct.pack(">hbhh", s["nl"], s["nw"], number(s["tail"] * 1000), number(s["heat"] * 1000))
        for row in s["p"]:
            for x, y, d in row:
                how = number(x * 16 / 9 * 8192), number((1 - y) * 8192), number((1 / d - 1 / place.info["zf"]) * 1e5)
                o += struct.pack(">hhh", *how)
    for n, i, j, *_ in squares:
        o += struct.pack(">bhb", n, i, j)
    o += struct.pack(">h", len(boxes))
    for r in boxes:
        o += struct.pack(">hhhh", *(number(v * 8192 * 2 / H) for v in r))
    open(OUT + "mage/fire.bin", "wb").write(o)
    print("    fire: %d squares, %d parts in front of it" % (len(squares), len(boxes)))
