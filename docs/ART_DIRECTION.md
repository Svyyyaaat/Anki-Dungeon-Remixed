# Art direction

How the characters and splash arts of Cram Dungeon should look, and how to get there. Everything in
here comes from drawing the Oni, the Kitsune and the eight moving splash arts: what worked, and what
had to be redone.

For how spritesheets work in general, see [working-with-sprites.md](working-with-sprites.md).

## The short version

1. **It has to read at game size.** On a phone, a hero is about as big as a fingernail. If it only looks
   good zoomed in, it isn't done.
2. **Few, big, clear shapes.** Cute and stylish comes from the silhouette and two or three main colors,
   not from detail.
3. **Everything belongs to its place.** Light, shadow, color and pixel size have to agree. Nothing may look
   pasted on top.
4. **Every picture says something about the hero**, with one simple idea.
5. **Calm.** Slow movement, dark enough backgrounds, no flashes, no glitter.
6. **No false advertising.** Only show what the hero really has in the game.
7. **It has to run on any phone**, even an old one.

## Character sprites

![Examples of what to avoid, and how it was fixed](art/sprites.png)

`kitsune.png` and `oni.png` are the reference for new characters.

### Body and clothes
- Start with one pose in the signature armor. Only draw the other frames once that one is right.
- Build the outfit from one or two big shapes. Many colors in tiny blocks turn into noise.
- Give each hero their own silhouette and their own pair of main colors. The Kitsune is orange and white
  with a tail; the Oni is white and crimson over black, with horns and short spiky hair.
- Tie it together by repeating one color. The Oni's crimson is in her horns, the tips of her hair and her
  hakama.
- No weapon or other prop on the sprite unless it's really needed.

### Face
- Eyes sit exactly under the brows, in the same columns.
- Big eyes in two tones of one strong color. They are the first thing people look at.
- No mouth, there isn't enough room for one.
- Leave skin between the eyes. If the fringe or the brows fill that gap, it looks like a monobrow.
- Brows are a soft, dark color of the hair (plum for the Oni), not black bars.

### Horns, ears, hair
- Pairs have the same size.
- Turned to the side: both lean the same way, along with the hair. Facing the player: straight, and mirrored.
- Set them into the hair with a wide base, and leave some hair between them. At the very edge of the head
  they look stuck on.
- They need a slight curve and get thinner towards the tip. Straight and blunt looks like a candle.

### Tails (and anything else that is added to a monster)
- It grows out of one spot at the back. Not out of a claw, and not out of the front.
- It lines up with the middle of the monster's body.
- Two or three tails stay close together and overlap. Look at the ones of the Kitsune herself.
- It's made of what the monster is made of: bones for the skeleton, segments for the crab, slime for the
  slime. It still has to look like a tail, not like a blob.
- Not longer or bigger than the body needs. Keep it upright, a horizontal one only works on the spider.
- Only use colors that the monster already has, and no very bright tip.
- If the monster has a tail of its own, remove all of it. Single pixels are easily forgotten.

### Animation
- Idle: they stand still, and now and then look back over their shoulder.
- What is attached (hair, horns, tails) moves with the head or body in every frame.

### Items and icons
- An item has a dark edge in its own color, and around that a line of black at 40% (`#00000066`), like all
  the game's items.
- Round things need an outline that is really round. The Oni's ball only looked like a ball once it was
  smaller, 8 pixels wide.
- What state an item is in has to be clear from just looking at it. A tired tail lies flat, has duller colors
  and a sleep bubble. A thrown ball is grey.
- Skill icons are built like the game's own: a background in one color, one big symbol, and a small second
  one in the bottom right corner. Icons that belong together share the background.

### Files
| What | Where | Size |
|---|---|---|
| Hero sheet | `sprites/<hero>.png` | 256x128, frames of 12x15. One row per armor, from none to signature (7) |
| What sticks out of the frame | `sprites/oni_hair.png`, `sprites/kitsune_tails.png` | cells of 40x26, the hero's frame is at 20, 7 |
| Picture for the ending | `sprites/<hero>_avatar.png` | 24x32 |
| Tails on monsters | `sprites/fox/` | explained in `FoxSkin.java` |
| Items, icons, buffs | `custom/` | 16x16 for items and skills |

(all in `core/src/main/assets/`)

Frames of a hero sheet: 0-1 idle, 2-7 run, 8-12 death (the same skull for everyone), 13-15 attack, 16-17 use
something, 18 fly, 19-20 read. The small portrait in the game only shows the 12x15 frame, so whatever sticks out
is cut off there.

## Splash arts

![The eight splash arts](art/places.jpg)

The hero's own game sprite, big and crisp, in a small 3D place made of pixels. The style to look at is
"HD-2D", as in Octopath Traveler: pixel art, but with real light, depth and a bit of blur. `HeroScene.java` draws
them.

### The idea
- One place, one feeling, one thing that belongs to the hero. It should be clear within a second.
- The original six heroes stand in the places of their old splash arts. Look at those first.
- The Oni is a cursed child: a cold winter night, an old house, warm light she isn't part of. The Kitsune is a
  forgotten village god: her shrine is overgrown and full of moss.
- Don't pile up clichés. One old house says more than a gate, lanterns, a huge moon and cherry blossoms together.
- No butterflies, sparkles or sunshine just to make it pretty.

### Composition
- The hero is in the center, at the **same spot and size** in every picture, so that one can turn into the next.
- Upright on a phone comes first. Only the middle of the wide picture is visible there.
- Leave it calm and a bit darker around the hero. They must be the first thing you see.
- Frame them: trees, walls or bushes at the sides, something far away in the middle.
- Nothing may stand behind something important and make it unreadable.
- The ground is never flat. Use steps, stones, snow drifts, roots.
- Nature should be dense: bushes in layers and clumps, with some variation. Not a few single plants on an empty
  floor.

### Light
- Every place needs a real source of light. Without one it looks plain.
- Best is cold against warm: moonlight and a lit window, a dark sewer and a torch.
- The light has to touch the hero: a bright edge on the side it comes from, darker on the other.
- The hero's shadow starts right at their feet and falls the same way as all others.
- Shadows and soft light on the ground are what makes it look 3D. If a carpet has no shadow on it, it looks flat.
- Not too bright. On average, the finished upright pictures have a brightness of 47 to 99 (of 255).

### Colors
- Few color families per place: blue and orange for the Oni, greens for the Kitsune, purple and gold for the
  Duelist.
- Keep plants of the same kind in the same palette.
- The finished picture is reduced to about 44 to 64 colors, before the blur and the glow.

### Pixels
- **Everything is made of pixels**, also snow, stone and wood. No smooth surfaces, no realistic textures, nothing that
  looks like a normal 3D model.
- One pixel size for the whole place: 16 to a unit, as big as one tile of the game. A hero's pixel is about 1.4 of
  those. In the Mage's library they are a bit bigger.
- Far things look smaller and a bit blurry, and that's good. It makes the hero stand out. But things right next to
  each other must not have different pixel sizes.
- Light and shadow always cover whole pixels.
- The hero is drawn in whole screen pixels and has a dark outline (`#150e23`).

### The hero's thing
- It's a real 3D object that lies or stands in the scene, made of blocks. A flat picture of an item looks wrong.
- It's smaller than you would think, and lies there naturally. A bow doesn't stand upright by itself.
- Straight edges and steps rather than round or bent shapes.
- It looks like the item in the game. If that changes, change it here too.

### Movement
- Slow. The hero looks to the other side about every five seconds, faster looks nervous.
- The camera sways very slowly, so that you can feel the depth.
- Small things make it alive: plants in the wind, floating books, a flickering light, breath in the cold, things in
  the air.
- Fire is part of the scene. It lights up what's around it, gets the same blur and glow, and stays on its torch when
  the camera moves.
- What appears or hides does it as a whole. A rat's eyes can't be there before the rat.
- The Kitsune turns into a monster every 3 to 5 seconds, for less than a second, and keeps her tail.
- No flashes and no jumps: the still that is shown while loading has the same brightness, and the hero the same size.

### Files
One folder per hero in `core/src/main/assets/splashes/`. `tall` is for upright screens, `wide` for the others.

| File | What | Size |
|---|---|---|
| `tall.jpg`, `wide.jpg` | the place without the hero and without what moves | 1312x2048, 2048x1152 |
| `*_depth.png` | how far away everything is, for the camera | 21x33, 37x21 |
| `*_glow.png`, `*_beam.png` | light that flickers, beams of light (only if there are any) | 164x256, 256x144 |
| `*_parts.png`, `*_parts.bin` | what moves by itself, and where it is | |
| `*_flames.png`, `*_flames.bin` | torches and candles (only if there are any) | |
| `hero.png` | the hero from each side, and below that the light on them | |
| `air.png` | snow, embers, leaves, dust | 256x128 |
| `tall_plain.jpg`, `plain.jpg` | the still while loading, and for phones that can't show more | 513x800, 800x450 |

- Feet are at 76% of the height, in the center. One pixel of the hero is 1.07% of the height.
- All sizes of a new hero go into `Place` in `HeroScene.java`.
- A folder has 1.3 to 5 MB. Try not to go above that.
- No videos or GIFs: they are bigger, blurrier and don't run better.
- If a phone manages less than 25 frames per second, all but the snow, leaves and so on stops. The picture has to look good
  like that too.

## How to work on it

- **Sketch first.** Show three to five versions next to each other, each with a clear difference, and say which one you
  would take. Nothing goes into the game before one is picked.
- **Show it big and at game size**, on real floor tiles or as a phone screenshot.
- When there's feedback, change what it's about and leave the rest alone. If something is called "broken", look for
  the cause (wrong direction, wrong size, no shadow) before drawing it again.
- If a style can't be reached, say so. The old painted splash arts couldn't be matched, and the pixel places turned out
  better than an imitation.

## Before it goes in

- [ ] Can you tell who it is at game size, within a second?
- [ ] Do the eyes, brows and horns line up, in every frame?
- [ ] Any forgotten single pixels?
- [ ] Does the light touch the hero, and does the shadow start at the feet?
- [ ] Does anything look pasted on, flat, or like it has another pixel size?
- [ ] Is everything in the picture really part of the hero's game?
- [ ] Upright and wide?
- [ ] No flash or jump when it opens, or when you switch between heroes?
- [ ] Looked at in the running game, not only as a picture?
