# Gameplay in the style of the splash arts (sketch)

A small playable page that shows how the dungeon could look with the lighting of the character
screens: a real 3D scene made of the game's own 16-pixel tiles, with upright sprites, and light and
shadow that always come in whole pixels. It is not part of the game and nothing in the game uses it.

Open `index.html` through any web server (`python3 -m http.server` in this folder).

- `level.js` turns a floor into textures as big as the map, a mesh, sprites and lamps.
- `shaders.js` and `view.js` light and draw it.
- `game.js` is walking, monsters, the card on attack and the interface.
- `data.js` is made by `pack.py`: the game's pictures and five floors from its level generator.

The torches, fire bowls and light from above are placed by a rule in `level.js`; the game's floors
don't have them. Cards, damage and monsters' behaviour are simplified.
