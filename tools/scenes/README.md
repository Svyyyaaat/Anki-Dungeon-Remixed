# The 3D places on the character screens

These scripts build the place behind every hero, and the one while nobody is selected, in Blender, light it, turn it into pixel art and write the files in
`core/src/main/assets/splashes/`.

You need Python 3.13, about 8 GB of memory and 5 GB of free disk space for each hero. Blender comes with the packages:

```
pip install -r requirements.txt
```

Then, for one hero (`warrior`, `mage`, `rogue`, `huntress`, `duelist`, `cleric`, `oni`, `kitsune`), or for `entrance`, the place without a hero:

```
python make.py oni --quick     # small and rough, a few minutes, into work/quick/out/oni/
python make.py oni             # the real thing, into work/out/oni/
python make.py oni --copy      # the same, and puts the files into the game
```

`tall` or `wide` after the name makes only that picture, `--no-render` skips the renders when only colours or light have
changed. The renders are kept in `work/render/`, or wherever `SCENES_WORK` points to.

| To change | Look in |
| --- | --- |
| the places | `house.py` (Oni), `library.py` (Mage), `hill.py` (Kitsune), `entrance.py` (nobody), `places.py` and `sides.py` (the others) |
| the hero's thing on the ground | `items.py` |
| textures and plants | `tex_*.py` |
| light, colours, fog, blur | `settings.py` |
| what moves | `parts.py`, `flames.py`, `fire.py` |
| the hero's own sprite | `sheets.py` |
| the writings on the walls | `WALL`, `PILLARS` and `LINTEL` in `entrance.py` |
