# light, colours and camera of every place. Colours are light (1. = full), lengths are heights of the picture if nothing else is said
DEFAULT = dict(
    exposure=1.5,
    warm=1.0,  # how strong the fires and the sun are next to the sky
    colours=90,  # in the whole picture
    blur=0.045,  # of what is nearer or further away than the hero
    furthest=40.0,  # everything behind this is blurred like this
    haze=(
        (0.2, 0.3, 0.5),
        0.3,
        3.0,
        26.0,
    ),  # colour, how much, where it starts behind the hero, over what distance it grows
    lamps=1.2,  # bright things stay strong in the blur
    glow=[],  # light in the air: place (a point of the place, or from the hero's feet), size, colour, from how far behind the hero
    glow_fade=4.0,  # over what distance it starts
    beams=[],  # of light: from the hero to the side, width, strength, slope, colour
    front=[],  # right in front of the camera: picture, place on a phone, size, turned round, blur, colour
    vignette=0.42,
    saturation=1.12,
    bloom=0.055,
    gain=1.10,
    moon=1.0,  # the light on the ground in the place without a hero
    flickers="beams",  # what gets brighter and darker in the game: the beams, or "warm": the fires, and which of the glows
    lit=(),
    # the hero: where the soft light comes from (y down), dark/middle/bright side, strong light from behind, light from the other side
    shadow=None,  # slope, length, strength
    reflection=0.0,
)
HEROES = dict(
    warrior=dict(
        exposure=0.44,
        warm=1.35,
        blur=0.020,
        furthest=22.0,
        haze=((0.20, 0.28, 0.46), 0.46, 9.0, 40.0),
        glow=[((0.20, -0.44), (0.26, 0.20), (0.20, 0.10, 0.045), 4.0)],
        front=[
            ("h_reed2", 0.03, 0.985, 1.35, 0, 0.0085, (0.10, 0.11, 0.13)),
            ("h_reed0", 0.99, 0.99, 1.4, 1, 0.0085, (0.10, 0.11, 0.13)),
            ("h_cat0", 0.93, 0.95, 1.5, 1, 0.008, (0.08, 0.09, 0.11)),
        ],
        vignette=0.46,
        saturation=1.28,
        flickers="warm",
        hero=dict(
            soft=(-0.6, -0.6, 0.5),
            band=[[0.62, 0.68, 0.84], [0.90, 0.95, 1.04], [1.10, 1.14, 1.18]],
            rim=(1.0, 0.62, 0.32),
            strong=0.95,
            cool=(0.45, 0.62, 0.85),
            cool_strong=0.6,
            side=1,
        ),
        shadow=(-1.0, 0.36, 0.75),
        ground=(162, 157, 167),
        air=[("snow", c) for c in ((0.85, 0.92, 1.0), (0.89, 0.84, 0.80), (0.95, 0.74, 0.55), (1.0, 0.66, 0.38))],
    ),
    mage=dict(
        exposure=1.05,
        blur=0.028,
        haze=((0.05, 0.015, 0.02), 0.25, 3.0, 12.0),
        glow=[
            ((0.0, -0.12), (0.20, 0.14), (0.16, 0.050, 0.008), 0.0),
            ((0.0, -0.36), (0.34, 0.26), (0.05, 0.014, 0.006), 2.0),
            ("orb", (0.050, 0.050), (0.08, 0.03, 0.006), 0.0),
        ],
        vignette=0.36,
        saturation=1.10,
        flickers="warm",
        lit=(0, 1, 2),
        hero=dict(
            soft=(0.0, -0.3, 0.9),
            band=[[0.72, 0.55, 0.58], [1.0, 0.88, 0.82], [1.2, 1.06, 0.94]],
            rim=(1.0, 0.50, 0.12),
            strong=1.15,
            cool=(1.0, 0.36, 0.08),
            cool_strong=1.0,
            side=0,
        ),
        shadow=(0.0, 0.40, 0.50),
        ground=(110, 17, 4),
        air=[("ember", c) for c in ((1.0, 0.62, 0.18), (1.0, 0.42, 0.08), (1.0, 0.85, 0.45), (1.0, 0.62, 0.18))],
    ),
    rogue=dict(
        warm=0.9,
        colours=44,
        haze=((0.16, 0.26, 0.36), 0.45, 4.0, 18.0),
        glow=[
            ("exit", (0.16, 0.12), (0.06, 0.11, 0.17), 6.0),
            ("torch", (0.07, 0.055), (0.24, 0.10, 0.025), 0.0),
            ("torch", (0.20, 0.16), (0.06, 0.022, 0.005), 0.0),
        ],
        beams=[(0.0, 0.150, 0.30, 0.05, (0.34, 0.52, 0.80))],
        flickers="warm",
        lit=(1, 2),
        hero=dict(
            soft=(-0.45, -0.75, 0.45),
            band=[[0.60, 0.66, 0.88], [0.92, 0.97, 1.10], [1.18, 1.22, 1.32]],
            rim=(1.0, 0.52, 0.18),
            strong=0.95,
            cool=(0.34, 0.56, 0.95),
            cool_strong=0.9,
            side=1,
        ),
        reflection=0.45,
        ground=(25, 26, 30),
        air=[("dust", c) for c in ((0.65, 0.82, 1.0), (0.8, 0.9, 1.0), (1.0, 0.72, 0.40), (0.65, 0.82, 1.0))],
    ),
    huntress=dict(
        exposure=1.12,
        blur=0.040,
        furthest=30.0,
        haze=((1.0, 0.52, 0.36), 0.42, 6.0, 26.0),
        glow=[((0.10, -0.40), (0.26, 0.20), (0.20, 0.09, 0.05), 5.0)],
        beams=[
            (0.0, 0.150, 0.40, -0.30, (1.0, 0.62, 0.38)),
            (-0.13, 0.05, 0.22, -0.30, (1.0, 0.56, 0.34)),
            (0.14, 0.04, 0.20, -0.30, (1.0, 0.56, 0.34)),
        ],
        front=[
            ("h_cr_r", -0.06, 0.0, 0.9, 0, 0.0035, (0.34, 0.28, 0.30)),
            ("h_cr_o", 1.06, -0.012, 0.9, 1, 0.0035, (0.34, 0.28, 0.30)),
            ("h_frn2", 0.04, 0.985, 2.2, 0, 0.0085, (0.16, 0.16, 0.16)),
            ("h_fern1", 0.98, 0.985, 1.6, 1, 0.0085, (0.12, 0.09, 0.08)),
        ],
        saturation=1.08,
        hero=dict(
            soft=(-0.3, -0.55, 0.7),
            band=[[0.66, 0.62, 0.80], [0.95, 0.92, 1.02], [1.12, 1.08, 1.12]],
            rim=(1.0, 0.62, 0.36),
            strong=0.6,
            cool=(0.30, 0.55, 0.80),
            cool_strong=0.7,
            side=1,
        ),
        shadow=(-0.58, 0.46, 0.80),
        ground=(113, 55, 18),
        air=[("leaf", c) for c in ((0.86, 0.40, 0.12), (0.93, 0.58, 0.20), (0.78, 0.24, 0.10))]
        + [("dust", (1.0, 0.80, 0.56))],
    ),
    duelist=dict(
        exposure=0.80,
        blur=0.034,
        furthest=26.0,
        haze=((0.50, 0.42, 0.62), 0.24, 8.0, 44.0),
        glow=[((0.24, -0.40), (0.30, 0.18), (0.16, 0.062, 0.035), 3.0)],
        beams=[(0.0, 0.14, 0.16, -0.42, (1.0, 0.55, 0.34))],
        front=[
            ("h_hx2", 0.03, 0.985, 1.7, 0, 0.0085, (0.34, 0.28, 0.38)),
            ("h_hx1", 0.99, 0.99, 1.9, 1, 0.0085, (0.34, 0.28, 0.38)),
        ],
        hero=dict(
            soft=(-0.4, -0.6, 0.6),
            band=[[0.95, 0.92, 1.15], [1.40, 1.34, 1.42], [1.75, 1.64, 1.66]],
            rim=(1.0, 0.58, 0.32),
            strong=1.1,
            cool=(0.45, 0.45, 0.90),
            cool_strong=0.7,
            side=1,
        ),
        shadow=(-0.78, 0.34, 0.55),
        ground=(128, 98, 106),
        air=[("petal", (0.72, 0.36, 0.84)), ("petal", (0.88, 0.58, 0.95))] + [("dust", (1.0, 0.80, 0.66))] * 2,
    ),
    cleric=dict(
        exposure=1.0,
        colours=44,
        blur=0.022,
        haze=((0.50, 0.24, 0.40), 0.18, 2.0, 12.0),
        glow=[
            ("sun", (0.16, 0.13), (0.14, 0.09, 0.04), 2.0),
            ("win", (0.24, 0.30), (0.05, 0.018, 0.035), 2.0),
            ("book", (0.06, 0.05), (0.12, 0.075, 0.02), 2.0),
        ],
        beams=[
            (0.0, 0.20, 0.18, 0.0, (1.0, 0.62, 0.48)),
            (-0.10, 0.05, 0.16, 0.10, (0.9, 0.35, 0.8)),
            (0.10, 0.05, 0.16, -0.10, (1.0, 0.6, 0.3)),
        ],
        hero=dict(
            soft=(-0.1, -0.6, 0.7),
            band=[[0.74, 0.60, 0.70], [1.0, 0.92, 0.96], [1.14, 1.08, 1.08]],
            rim=(1.0, 0.72, 0.50),
            strong=1.05,
            cool=(1.0, 0.5, 0.7),
            cool_strong=0.9,
            side=0,
        ),
        shadow=(0.0, 0.46, 0.55),
        ground=(143, 73, 69),
        air=[("dust", c) for c in ((1.0, 0.86, 0.64), (1.0, 0.66, 0.80), (1.0, 0.86, 0.64), (1.0, 0.92, 0.78))],
    ),
    oni=dict(
        blur=0.060,
        furthest=70.0,
        haze=((0.04, 0.12, 0.115 / 0.3), 0.30, 2.0, 26.0),
        lamps=1.6,
        glow=[
            ("door", (0.26, 0.17), (0.15, 0.052, 0.010), 0.0),
            ("door", (0.60, 0.40), (0.018, 0.009, 0.007), 0.0),
        ],
        glow_fade=5.0,
        beams=[  # part of the picture, the game doesn't draw them
            (0.0, 0.170, 1.0, 0.215, (1.0, 1.0, 1.0)),
            (-0.165, 0.045, 0.45, 0.215, (1.0, 1.0, 1.0)),
            (0.172, 0.026, 0.22, 0.215, (1.0, 1.0, 1.0)),
        ],
        front=[
            ("branch", 0.10, 0.035, 0.62, 0, 0.0045, (0.10, 0.17, 0.40)),
            ("grass3", 0.02, 0.985, 1.35, 0, 0.0085, (0.05, 0.075, 0.16)),
            ("grass1", 0.99, 0.99, 1.35, 1, 0.0085, (0.05, 0.075, 0.16)),
        ],
        bloom=0.045,
        flickers="warm",
        lit=(0, 1),
        hero=dict(
            soft=(-0.62, -0.62, 0.48),
            band=[[0.68, 0.70, 0.92], [0.92, 0.95, 1.06], [1.14, 1.17, 1.24]],
            rim=(1.0, 0.42, 0.12),
            strong=1.0,
            cool=(0.26, 0.44, 0.85),
            cool_strong=1.0,
            side=1,
        ),
        air=[("snow", (0.72 + 0.28 * k / 3, 0.85 - 0.20 * k / 3, 1.0 - 0.65 * k / 3)) for k in range(4)],
    ),
    kitsune=dict(
        exposure=1.32,
        colours=84,
        blur=0.034,
        furthest=28.0,
        haze=((0.10, 0.22, 0.13), 0.40, 8.0, 20.0),
        glow=[((0.02, -0.10), (0.20, 0.14), (0.060, 0.080, 0.036), 9.0)],
        beams=[
            (0.0, 0.15, 0.14, -0.30, (0.74, 1.0, 0.62)),
            (-0.135, 0.045, 0.10, -0.30, (0.74, 1.0, 0.62)),
            (0.15, 0.05, 0.07, -0.30, (0.74, 1.0, 0.62)),
        ],
        front=[
            ("k_fern1", 0.02, 0.975, 2.2, 0, 0.0085, (0.13, 0.16, 0.12)),
            ("k_fern0", 1.0, 0.985, 2.4, 1, 0.0085, (0.12, 0.15, 0.12)),
        ],
        vignette=0.44,
        saturation=1.0,
        hero=dict(
            soft=(-0.3, -0.6, 0.7),
            band=[[0.58, 0.66, 0.70], [0.84, 0.87, 0.86], [1.0, 1.0, 0.94]],
            rim=(1.0, 0.92, 0.60),
            strong=0.8,
            cool=(0.34, 0.66, 0.62),
            cool_strong=0.6,
            side=1,
        ),
        shadow=(-0.42, 0.40, 0.70),
        ground=(34, 30, 34),
        air=[("leaf", c) for c in ((0.40, 0.52, 0.17), (0.54, 0.60, 0.24), (0.60, 0.44, 0.18))]
        + [("dust", (0.86, 0.96, 0.68))],
    ),
)
HEROES["entrance"] = dict(  # nobody is there. Darker and with less colour than all the others, as the buttons matter more
    exposure=1.6,
    warm=0.8,
    moon=1.5,
    colours=60,
    blur=0.018,
    furthest=20.0,
    haze=((0.012, 0.018, 0.045), 0.25, 8.0, 20.0),
    glow=[
        ("torch0", (0.07, 0.055), (0.20, 0.083, 0.021), 0.0),
        ("torch1", (0.07, 0.055), (0.20, 0.083, 0.021), 0.0),
        ("torch0", (0.20, 0.16), (0.034, 0.0125, 0.003), 0.0),
        ("torch1", (0.20, 0.16), (0.034, 0.0125, 0.003), 0.0),
    ],
    vignette=0.50,
    saturation=0.92,
    flickers="warm",
    lit=(0, 1, 2, 3),
    air=[("dust", c) for c in ((0.65, 0.78, 1.0), (0.8, 0.88, 1.0), (0.65, 0.78, 1.0), (0.65, 0.78, 1.0))],
)
# banks of fog on the Kitsune's hill: how far back, how thick, how high above the moss, colour
FOG = [
    (-2.4, 0.10, 0.12, (0.22, 0.34, 0.18)),
    (-0.5, 0.20, 0.20, (0.17, 0.30, 0.16)),
    (1.0, 0.28, 0.28, (0.14, 0.27, 0.15)),
    (2.8, 0.36, 0.34, (0.12, 0.25, 0.145)),
    (4.8, 0.42, 0.40, (0.115, 0.24, 0.145)),
    (7.2, 0.46, 0.48, (0.12, 0.25, 0.15)),
    (10.0, 0.50, 0.6, (0.13, 0.27, 0.165)),
    (13.0, 0.54, 0.8, (0.15, 0.30, 0.185)),
    (16.5, 0.56, 1.1, (0.18, 0.34, 0.21)),
    (20.5, 0.56, 1.8, (0.22, 0.39, 0.25)),
]


def settings(hero):
    return dict(DEFAULT, **HEROES[hero])


# how big the renders are: height for the light, height for the edges of the squares, samples
def sizes(hero, shape, part):
    if part == "fire":
        return (768, 2048, 14) if shape == "tall" else (576, 1152, 10)
    if shape == "tall":
        return 1024, 4096, 18 if hero == "kitsune" else 20
    return (1152, 2304, 16) if hero == "oni" else (768, 2304, 14)
