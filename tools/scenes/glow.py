# light that gets stronger and weaker in the game, small and soft: SHAPE_glow.png (fires) and SHAPE_beam.png (beams of light)
import cv2
import numpy as np
from PIL import Image
from light import grey, lin, shrink, soft, srgb
from paths import OUT


def save(place, light, low, high, name, least=4):  # without its faint edge, so that the game has less to draw
    q = shrink(light * place.vignette, place.W // 8, place.H // 8)
    k = np.clip((q.max(2, keepdims=True) - low) / (high - low), 0, 1)
    q = (q * k * k * (3 - 2 * k) * 255 + 0.5).astype(np.uint8)
    q[q.max(2) < least] = 0
    Image.fromarray(q).save(OUT + place.hero + "/" + place.shape + name, optimize=True)


def fires(place):
    s = place.s
    if place.hero in ("rogue", "entrance"):  # the game draws the torch's flame, so without the one of the place
        for warm in (s["warm"], 0.0):
            place.colours("place", warm)
        place.finished("still")
        return place.flicker["still"]
    look = lambda warm: place.look(
        *place.colours("place", warm and s["warm"]),
        fire=place.colours("fire", warm and s["warm"], own=True) if place.hero == "mage" else None,
        warm=warm,
        front=True,
    )
    return np.clip(look(1.0) - look(0.0), 0, 1)


def beams(place):
    """Only the light: as it looks on a smooth background and in its own colour, so that nothing of what is behind it stays in it when that moves"""
    H, W = place.H, place.W
    wide = lambda a, s: cv2.resize(soft(shrink(a, W // 8, H // 8), s * H / 8), (W, H))
    y, z = place.colours("place", place.s["warm"])
    smooth = srgb(np.clip(wide(lin(y), 0.045), 0, 1)).astype(np.float32)
    far = wide(np.minimum(z, 60), 0.045)
    b = place.beams()
    more = lambda y, z, front: grey(
        np.clip(place.look(y, z, beams=b * 1.15, front=front) - place.look(y, z, front=front), 0, 1)
    )
    real, free = more(y, z, True), more(smooth, far, False)
    seen = np.clip(wide(real, 0.03) / (wide(free, 0.03) + 0.004), 0, 1.1)
    c = srgb(b / (b.max(2, keepdims=True) + 1e-6))
    c = c / (grey(c)[..., None] + 1e-3)
    return np.clip((free * seen)[..., None] * c, 0, 1).astype(np.float32)


def make(place):
    if place.hero == "oni":
        save(place, fires(place), 0.26, 0.50, "_glow.png", 12)
        return  # her moonbeams are part of the picture
    if place.s["flickers"] == "warm":
        save(place, fires(place), 0.20, 0.46, "_glow.png")
    if place.s["beams"]:
        save(place, beams(place), 0.015, 0.06, "_beam.png")
