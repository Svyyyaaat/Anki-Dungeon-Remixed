# render.py HERO tall|wide PART PASS HEIGHT SAMPLES [THREADS]: one pass of a place, as numbers for every point of the picture.
# PART   place: everything
#        still: without what moves in the game (it still lights and shades the place). moving: only that, as far as it is built of boxes
#        fire: the Mage with his fire (it isn't in the other pictures, the game draws it)
# PASS   small, large: which pixel of which thing is seen, in the size of the light and in the one of the finished picture
#        cold: only the light from the sky, warm: only from fires and the sun. Both small
#        moon: only the light on the ground where nobody stands (entrance.py). Small too
# writes render/HERO_SHAPE_PART_PASS.npz (.json: where things are in the picture)
import json, math, os, sys, time
import job
from paths import RENDER

started = time.time()
HERO, SHAPE, PART, PASS = sys.argv[1:5]
HEIGHT, SAMPLES = int(sys.argv[5]), int(sys.argv[6])
THREADS = int(sys.argv[7]) if len(sys.argv) > 7 else 2
NAME = RENDER + "_".join((HERO, SHAPE, PART, PASS))
job.HERO, job.WIDE, job.FIRE = HERO, SHAPE == "wide", PART == "fire"
job.MOVING = {"still": "hidden", "moving": "only"}.get(PART, "all")

if HERO == "kitsune":
    import chunk  # before the places
import numpy as np
import kit, places as Z
from places import *

if HERO == "kitsune":
    import hill

    hill.kitsune()
    chunk.done()
elif HERO == "mage":
    import library

    library.build()
elif HERO == "entrance":
    import entrance

    entrance.entrance()
else:
    Z.ALL[HERO]()
    if job.WIDE and HERO != "oni":
        import sides

        sides.SIDES[HERO]()

# ---- camera, the same for everybody
X, Y, GROUND = 0.0, -1.5, Z.GZ[HERO]  # where the hero stands
FEET, MIDDLE = (0.07, 0.5) if HERO == "oni" else (GROUND, GROUND + 0.38)
FOV, PITCH = math.radians(49.04), math.radians(7.71)
cam = bpy.data.cameras.new("cam")
camera = bpy.data.objects.new("cam", cam)
camera.location = (0, -10.15, 3.4 if HERO == "oni" else 3.4 + GROUND - 0.12)
camera.rotation_euler = (math.pi / 2 - PITCH, 0, 0)
COL.objects.link(camera)
S.camera = camera
cam.sensor_fit = "VERTICAL"
cam.angle_y = FOV
cam.clip_end = 200 if HERO == "oni" else 300

# ---- the hero: invisible, the game draws them. Only their shadow is in the picture
picture = {"oni": ("her", 16, 17, 0), "kitsune": ("hero_kitsune", 30, 24, -3 / 16)}.get(
    HERO, ("hero_" + HERO, 12, 15, 0)
)
if HERO != "entrance":  # nobody is there
    hero = kit.sprite("hero", picture[0], X, Y, GROUND + picture[3], picture[1], picture[2], trans=0.35)
    hero.visible_camera = False
import items

if HERO in items.BUILD:
    items.BUILD[HERO](X, Y, GROUND)

# ---- light
cold = PASS not in ("warm", "moon")
world = bpy.data.worlds.new("w")
S.world = world
world.use_nodes = True
sky = world.node_tree.nodes["Background"]
sky.inputs[0].default_value = (*AMB["col"], 1)
sky.inputs[1].default_value = AMB["a"] if cold else AMB["b"]
for light in LA if cold else entrance.MOON if PASS == "moon" else LB:
    light()
shine = EA if cold else {} if PASS == "moon" else EB
for name, m in MAT.items():
    strength = m.node_tree.nodes["Principled BSDF"].inputs["Emission Strength"]
    if name in EA or name in EB:
        strength.default_value = shine.get(name, 0.0)
    elif name == "sky2" and not cold:
        strength.default_value = 0.0
if "glass" in MAT:
    MAT["glass"].node_tree.nodes["gl"].inputs["Strength"].default_value = shine.get("glass", 0.0)

# ---- one ray per point of the picture, so that no point mixes two surfaces
S.render.engine = "CYCLES"
c = S.cycles
c.device = "CPU"
c.samples = SAMPLES
c.use_adaptive_sampling = False
c.use_denoising = PASS in ("cold", "warm", "moon")
c.denoiser = "OPENIMAGEDENOISE"
c.max_bounces, c.diffuse_bounces, c.glossy_bounces, c.sample_clamp_indirect = 5, 3, 2, 3
c.caustics_reflective = c.caustics_refractive = False
c.pixel_filter_type = "BOX"
c.filter_width = 0.01
r = S.render
r.resolution_x, r.resolution_y, r.resolution_percentage = round(HEIGHT * 16 / 9 / 4) * 4, HEIGHT, 100
r.threads_mode, r.threads = "FIXED", THREADS
if SHAPE == "tall":
    left = 0.31978021978 if HERO == "oni" else 0.319780
    r.use_border = r.use_crop_to_border = True
    r.border_min_x, r.border_max_x, r.border_min_y, r.border_max_y = left, 1 - left, 0, 1
S.view_settings.view_transform = "Raw"
image = r.image_settings
image.media_type = "MULTI_LAYER_IMAGE"
image.file_format = "OPEN_EXR_MULTILAYER"
image.color_depth = "32"
r.filepath = NAME + ".exr"
layer = S.view_layers[0]
layer.use_pass_z = True
for name, kind in (("fid", "VALUE"), ("loc", "COLOR"), ("dim", "COLOR")):
    a = layer.aovs.add()
    a.name, a.type = name, kind


# ---- what the later steps have to know
def numbers(o):  # the numbers of a thing's faces, and its corners
    f = np.empty(len(o.data.polygons), np.float32)
    o.data.attributes["fid"].data.foreach_get("value", f)
    v = np.empty(3 * len(o.data.vertices), np.float32)
    o.data.vertices.foreach_get("co", v)
    return dict(name=o.name, f0=int(f.min()), n=int(f.max() - f.min()) + 1), v.reshape(-1, 3)


STILL = ("hero", "h_mtw", "h_firb", "fir", "h_shroom", "k_shr")  # flat pictures that never move
MOVING = ("fly", "charm", "bush_", "i3_book")  # things built of boxes that do
meshes = [o for o in COL.objects if o.type == "MESH"]
plants = [(d, o) for d, o in kit.REC if not d["name"].startswith(STILL) and (HERO, d["name"]) != ("mage", "h_open")]
boxes, figures = [], []
for o in meshes:
    if o.name.startswith(MOVING):
        n, v = numbers(o)
        if v[:, 1].min() < 6.0:
            boxes.append((dict(n, lo=v.min(0).tolist(), hi=v.max(0).tolist()), o))
    if o.name.startswith("fig_"):
        n, v = numbers(o)
        figures.append(dict(n, y=float(v[:, 1].min() * 0.7 + v[:, 1].max() * 0.3)))
candle = lambda n: n.startswith("cw") or n[0] == "c" and n.split(".")[0][1:].lstrip("-").isdigit()
flames = [o for o in meshes if HERO in ("rogue", "entrance") and o.name.startswith("flame") or HERO == "cleric" and candle(o.name)]
moving = [o for _, o in boxes] + ([o for _, o in plants] if job.MOVING == "hidden" or HERO == "mage" else [])
if job.MOVING == "hidden":
    hidden = moving + flames
elif job.MOVING == "only":
    hidden = [o for o in meshes if o not in moving]
else:
    hidden = []
for o in hidden:
    o.visible_camera = False

from bpy_extras.object_utils import world_to_camera_view

bpy.context.view_layer.update()
at = lambda *p: list(world_to_camera_view(S, camera, Vector(p)))[:3]
view = Vector((0, math.cos(PITCH), -math.sin(PITCH)))
focus = (Vector((X, Y, MIDDLE)) - camera.location).dot(view)
info = dict(
    feet=at(X, Y, FEET),
    texel_h=1 / kit.TPU / (2 * focus * math.tan(FOV / 2)),
    zf=focus,
    pts={k: [at(*p) for p in v] if isinstance(v, list) else at(*v) for k, v in PTS.items()},
    plants=[d for d, _ in plants],
    boxes=[d for d, _ in boxes],
    figures=figures,
)
if HERO == "mage":
    info["fire"] = [dict(q, p=[[at(*v) for v in row] for row in q["p"]]) for q in library.STREAMS]
json.dump(info, open(NAME + ".json", "w"))
print("%d faces, built in %.0f s" % (sum(len(o.data.polygons) for o in meshes), time.time() - started), flush=True)

bpy.ops.render.render(write_still=True)
import OpenEXR

with OpenEXR.File(NAME + ".exr") as f:
    channels = {k: v.pixels for part in f.parts for k, v in part.channels.items()}
get = lambda n: [np.asarray(v) for k, v in channels.items() if n in k][0].astype(np.float32)
np.savez(
    NAME + ".npz",
    rgb=get("Combined")[..., :3],
    z=get("Depth"),
    fid=get("fid"),
    loc=get("loc")[..., :3],
    dim=get("dim")[..., :3],
)
os.remove(NAME + ".exr")
print("%s: %.0f s" % (os.path.basename(NAME), time.time() - started))
