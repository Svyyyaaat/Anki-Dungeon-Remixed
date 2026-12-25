# Art direction

How new characters, monsters, items and splash arts should look so that they fit into Cram Dungeon.
For how spritesheets work, see [working-with-sprites.md](working-with-sprites.md).

## What everything has in common

- **It works at game size.** On a phone a hero is about as big as a fingernail. Judge it at that size,
  not zoomed in.
- **Simple and clear beats detailed.** Few big shapes, few colors.
- **It fits what is already there.** Look at the game's own art for the same kind of thing before you
  start, and put yours next to it when you're done.
- **It belongs to its surroundings.** Light, colors, proportions and pixel size agree. Nothing looks
  pasted on.
- **It's honest.** Show what the player really gets, and show it the same way everywhere.

## Sprites

![All eight heroes in their last armor](art/heroes.png)

**Characters**
- Cute and stylish at the same time: big head, simple clothes, one or two strong colors.
- Find one thing that makes the outline recognizable, even as a black shape.
- Pick a combination of main colors that no other hero has, and use each of them in more than one place.
- There are 12x15 pixels. Give them to what makes the character who they are, and leave out what has no
  room.
- The face comes first, and in the face the eyes. Keep them clearly apart from hair and skin.
- Everything on the head follows the direction it's looking. When it turns, redraw it for that view.

**Parts that are added to a body** (tails, wings, hats, weapons...)
- They start where they would really grow or be held, and move with that spot in every frame.
- They take the proportions, colors and material from the body they are on. The same part looks different
  on a different body.
- They don't cover or compete with what makes the body recognizable.

**Items, icons and states**
- Recognizable by shape alone at 16x16. If it isn't, make it simpler or change the size.
- Use the outline, shading and layout of the game's own items and icons.
- If something changes how it can be used (empty, active, tired, cursed), the player sees that on the
  picture itself, without reading.

**Animation**
- Small and calm. A few good frames are enough.
- Check every frame, not only the first one. Jumping or forgotten pixels show up there.

## Splash arts

![The eight splash arts](art/places.jpg)

The hero's own game sprite stands in a small 3D place made of pixels. The style is "HD-2D", as in
Octopath Traveler: pixel art with real light, depth and a bit of blur.

**Idea**
- Start with one sentence about who they are, like "a cursed child" or "a village god everyone forgot".
  Place, weather and light come from that sentence.
- One strong idea is enough. More symbols of the same theme make it a cliché, not clearer.
- Mood over prettiness. Effects like sparkles need a reason to be there.

**Composition**
- The hero is what you see first: in the center, with calmer and darker things around them.
- Same spot and size as in all the other splash arts, so that one can turn into the next.
- Something close, something in the middle, something far away. The ground has height too.
- Phones are upright, and see only the middle of the wide version. Plan for both.
- Everything could really stand, lie or float where it is.

**Light and color**
- There's a clear source of light, best with a second, weaker one of the opposite temperature (cold and
  warm).
- It falls on everything the same way: the hero gets a lit and a dark side, and shadows start where things
  touch the ground.
- If something looks flat, it's usually missing shadows, not detail.
- A few color families per place, and about as dark as the other splash arts.

**Pixels**
- Everything is made of visible pixels, also nature, light and shadow. No smooth or realistic surfaces.
- Things next to each other have the same pixel size. Things far away may be smaller and blurry, that adds
  depth.
- Prefer straight edges and steps over round and bent shapes.
- Objects are real 3D things in the scene, not pictures of them.

**Movement**
- Slow and small: a look to the side, plants in the wind, things in the air, a swaying camera, a flickering
  light.
- What moves stays part of the scene, with the same light, blur and colors.
- Nothing flashes, jumps or changes size, also not while loading or when switching heroes.
- It runs on old phones, and still looks good when everything stands still.

## How to work on it

1. Look at the existing art for the same kind of thing.
2. Sketch a few versions that are really different. Show them next to each other, big and at game size, and
   recommend one. Nothing goes into the game before one is picked.
3. On feedback, find the cause first. "Looks weird" can be the proportions, the direction, the light or the
   contrast. Then change that, and leave the rest alone.
4. Look at it in the running game before it's done: upright and wide, moving, next to the others.

## Technical reference

All paths are in `core/src/main/assets/`.

### Sprites

| What | Where | Size |
|---|---|---|
| Hero | `sprites/<hero>.png` | 256x128, frames of 12x15, one row for each of the 7 armors |
| Parts of a hero outside of the frame | own file, like `sprites/kitsune_tails.png` | cells of 40x26, with the hero's frame at 20, 7 |
| Hero in the ending | `sprites/<hero>_avatar.png` for our own heroes | 24x32 |
| Tails on monsters | `sprites/fox/` | explained in `FoxSkin.java` |
| Our items, icons and buffs | `custom/` | 16x16 for items and talents |

- Frames of a hero: 0-1 idle, 2-7 run, 8-12 death (the same for everyone), 13-15 attack, 16-17 use something,
  18 fly, 19-20 read.
- The small portrait only shows the 12x15 frame, without what sticks out.
- Items have a dark edge in their own color, and around it a line of black at 40% (`#00000066`).

### Splash arts

One folder per hero in `splashes/`, drawn by `HeroScene.java`. `tall` is for upright screens, `wide` for the
others.

| File | What | Size |
|---|---|---|
| `tall.jpg`, `wide.jpg` | the place, without the hero and what moves | 1312x2048, 2048x1152 |
| `*_depth.png` | how far away everything is | 21x33, 37x21 |
| `*_glow.png`, `*_beam.png` | flickering light, beams of light (optional) | 164x256, 256x144 |
| `*_parts.png`, `*_parts.bin` | what moves by itself, and where it is | |
| `*_flames.png`, `*_flames.bin` | torches and candles (optional) | |
| `hero.png` | the hero from each side, and the light on them | |
| `air.png` | what flies through the air | 256x128 |
| `tall_plain.jpg`, `plain.jpg` | the still while loading | 513x800, 800x450 |

- The feet are in the center, at about 76% of the height. One pixel of the hero is 1.07% of the height, and
  about 1.4 pixels of the place around them.
- The sizes of a new hero go into `Place` in `HeroScene.java`.
- The finished place is reduced to 44 to 64 colors, before blur and glow. The average brightness of the
  upright ones is between 47 and 99 of 255.
- A folder has 1.3 to 5 MB. No videos or GIFs, they are bigger and blurrier.
- Below 25 frames per second, everything stops except for what flies through the air.
