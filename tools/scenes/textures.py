# draws every texture and plant, pixel by pixel, into work/tex/
import os
from PIL import Image
import tex_house, tex_snow, tex_ground, tex_plants, tex_leaves, tex_hill
from paths import GAME, TEX

SPRITES = GAME + "sprites/"


def heroes():  # as they stand on the character screen, cut out of the game's own pictures. For their shadows
    for h in ("warrior", "mage", "rogue", "huntress", "duelist", "cleric"):
        Image.open(SPRITES + h + ".png").convert("RGBA").crop((0, 90, 12, 105)).save(TEX + "hero_%s.png" % h)
    o = Image.new("RGBA", (30, 24))
    o.alpha_composite(Image.open(SPRITES + "kitsune_tails.png").convert("RGBA").crop((11, 1, 40, 25)))
    o.alpha_composite(Image.open(SPRITES + "kitsune.png").convert("RGBA").crop((0, 90, 12, 105)), (9, 6))
    o.save(TEX + "hero_kitsune.png")


def make():
    for t in (tex_house, tex_snow, tex_ground, tex_plants, tex_leaves, tex_hill):  # in this order: some draw on others
        t.make()
    heroes()
    print(len(os.listdir(TEX)), "textures")


if __name__ == "__main__":
    make()
