#!/usr/bin/env python3
"""Packs the game's own pictures and a few real floors into data.js for the sketch.

    python3 pack.py [levels.json]

levels.json holds floors made by the game's level generator. Without it only the pictures
are packed again, and the floors already in data.js are kept.
"""
import base64, json, os, re, sys

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, '../../core/src/main/assets')
OUT = os.path.join(HERE, 'data.js')

FLOORS = [(2, 48514), (7, 8919), (13, 16838), (17, 48514), (22, 1000)]
PICTURES = (
    ['environment/tiles_%s.png' % r for r in ('sewers', 'prison', 'caves', 'city', 'halls')]
    + ['environment/water%d.png' % i for i in range(5)]
    + ['environment/terrain_features.png', 'sprites/items.png', 'sprites/oni.png', 'sprites/oni_hair.png']
    + ['sprites/%s.png' % m for m in (
        'rat', 'gnoll', 'crab', 'snake', 'swarm', 'skeleton', 'guard', 'thief', 'dm100', 'brute', 'spinner',
        'bat', 'shaman', 'warlock', 'monk', 'ghoul', 'elemental', 'succubus', 'eye')]
    + ['sprites/oni_avatar.png', 'interfaces/status_pane.png', 'interfaces/toolbar.png']
    + ['anki/frame.png', 'anki/button.png', 'anki/button_grey.png', 'fonts/pixel_font.ttf'])


def main():
    if len(sys.argv) > 1:
        wanted = {f: None for f in FLOORS}
        for l in json.load(open(sys.argv[1])):
            if (l['depth'], l['seed']) in wanted:
                wanted[(l['depth'], l['seed'])] = l
        levels = list(wanted.values())
    else:
        levels = json.loads(re.search(r'const LEVELS = (.*);\n', open(OUT).read()).group(1))
    art = {os.path.basename(p)[:-4]: ('data:font/ttf;base64,' if p.endswith('ttf') else 'data:image/png;base64,')
           + base64.b64encode(open(os.path.join(ASSETS, p), 'rb').read()).decode() for p in PICTURES}
    with open(OUT, 'w') as f:
        f.write('// Made by pack.py: pictures from the game, and floors from its level generator.\n')
        f.write('const LEVELS = %s;\n' % json.dumps(levels, separators=(',', ':')))
        f.write('const ART = {\n%s\n};\n' % ',\n'.join("  %s: '%s'" % kv for kv in art.items()))
    print(len(levels), 'floors,', len(art), 'pictures,', os.path.getsize(OUT) // 1024, 'KB')


main()
