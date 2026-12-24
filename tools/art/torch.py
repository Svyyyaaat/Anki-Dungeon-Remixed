"""Makes the torch of the dungeon light (com.cramdungeon.light): environment/torch.png has its flame in
24 pictures that repeat, with the holder below, and environment/torch_glow.png the glow around it.

    python3 tools/art/torch.py
"""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../core/src/main/assets/environment')
FRAMES, W, H = 24, 10, 11
# the hottest color first, as bright as light: see tone()
HEAT = np.array([[6, 5, 3], [5, 3.1, .75], [3.6, 1.3, .2], [1.6, .32, .08]])


def tone(c):
    """The same as in LitScript."""
    c = np.asarray(c, float) * 1.95
    c = c * (1 + c * .12) / (1 + c * .62)
    l = c @ [.3, .55, .15]
    s = np.clip(l / .55, 0, 1)
    s = s * s * (3 - 2 * s)
    c = (l + (c - l) * 1.16) * (np.array([.88, .98, 1.1]) * (1 - s) + np.array([1.05, 1, .95]) * s)
    return np.clip(np.maximum(c, 0) ** .88, 0, 1)


rng = np.random.default_rng(5)
grid = rng.random((64, 64))


def noise(x, y, period):
    """Smooth noise that repeats after `period` steps of y."""
    ix, iy = int(np.floor(x)), int(np.floor(y))
    fx, fy = x - ix, y - iy
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    g = lambda i, j: grid[(ix + i) % 64, (iy + j) % period]
    return (g(0, 0) * (1 - fx) + g(1, 0) * fx) * (1 - fy) + (g(0, 1) * (1 - fx) + g(1, 1) * fx) * fy


sheet = Image.new('RGBA', (256, 32))
colors = [tuple(int(round(v * 255)) for v in tone(h)) + (255,) for h in HEAT]
for f in range(FRAMES):
    t = f / FRAMES
    for row in range(H):
        for col in range(W):
            py, px = row + .5, col + .5
            y, x = py / H, (px - 5) / 5
            x += (noise(3.3, y * 2.6 - t * 5, 5) - .5) * y * 1.25
            s = np.clip((y + .14) / .34, 0, 1)
            w = (.8 + (.12 - .8) * y) * s * s * (3 - 2 * s)
            v = 1 - abs(x) / w - y * .42 + (noise(px * .5 + 11, py * .34 - t * 11, 11) - .5) * .95
            if v >= .04:
                sheet.putpixel((f * W + col, H - 1 - row), colors[0 if v > .86 else 1 if v > .52 else 2 if v > .24 else 3])

holder = ['.bfffb.', '.abbba.', '..dcc..', '..dce..', '.fbbba.', '..dce..', '..cce..', '...e...', '...a...']
inks = dict(a='#20242c', b='#3d4450', c='#6b4526', d='#8f6234', e='#4a2d18', f='#5d6675')
for y, line in enumerate(holder):
    for x, k in enumerate(line):
        if k in inks:
            sheet.putpixel((x, H + y), tuple(int(inks[k][i:i + 2], 16) for i in (1, 3, 5)) + (255,))
sheet.save(os.path.join(OUT, 'torch.png'), optimize=True)

glow = np.zeros((64, 64, 4), np.uint8) + 255
yy, xx = np.mgrid[0:64, 0:64] + .5
r = np.hypot(xx - 32, yy - 32) / 32
glow[..., 3] = np.clip(255 * (.55 * np.exp(-(r / .30) ** 2) + .45 * np.clip(1 - r, 0, 1) ** 2), 0, 255) * (r < 1)
Image.fromarray(glow).save(os.path.join(OUT, 'torch_glow.png'), optimize=True)
