"""Draws environment/lamps.png for the dungeon light (com.cramdungeon.light): the lantern of the prison and its
chain, the floating stone of the city in 8 pictures as it turns, and the mushrooms on the walls of the caves.

    python3 tools/art/lamps.py
"""
import os
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), '../../core/src/main/assets/environment/lamps.png')
INK = dict(
    a='15181f', b='2b313c', c='485262', d='76849a', e='a9b6c6',            # iron
    w='fff8d8', y='ffd97c', o='f2a23c', r='a85a20',                        # glass with fire behind it
    k='3a2416', g='8a5a26', h='c98f3e', i='f3cf78',                        # bronze
    p='f6ffff', q='bfeaf2', s='7fc0d6', t='4a86a8', u='2b5674',            # stone
    m='d8fff2', n='7ff0d2', v='35bfa8', x='1c7a78', z='b9b08e', j='6f6a55')  # mushrooms

LANTERN = '''
...cc....
..c..c...
...ab....
..bcdb...
.bccdeb..
bcccddeb.
aoyyyyoa.
aywwwwya.
aywwwwya.
aoyyyyoa.
.bcdccb..
..abba...'''
CHAIN = '''
.d.
c.b
c.b
.d.
.c.
.b.
.d.
c.b'''
SHAPE = [1, 3, 5, 7, 7, 7, 7, 5, 3, 1]
MUSHROOMS = ['''
................
.....nmmn.......
...nnmmmnnv.....
..vnnnnnnnvx....
...xvxvvxvx.....
.....zzj...nmn..
.....zj..nmmnnv.
..nmn.z.vnnnnnvx
.nmmnnv..xvxvx..
vnnnnnvx..zj....
.xvxvx....zj....
...zj...........''', '''
................
.........nmn....
.......nnmmnnv..
......vnnnnnnvx.
..nmn..xvxvvx...
.nmmnnv...zj....
vnnnnnvx..zj....
.xvxvx...nmmn...
...zj..vnmmnnvx.
...zj...xvxvxv..
..........zj....
................''']


def put(sheet, x, y, picture):
    for j, line in enumerate(picture.strip('\n').split('\n')):
        for i, k in enumerate(line):
            if k in INK:
                sheet.putpixel((x + i, y + j), tuple(int(INK[k][n:n + 2], 16) for n in (0, 2, 4)) + (255,))


sheet = Image.new('RGBA', (128, 32))
put(sheet, 0, 0, LANTERN)
put(sheet, 10, 0, CHAIN)
# a stone with four sides that turns around: where the edges between its sides are, and which one shines
for f in range(8):
    edge = f / 8
    rows = []
    for y, w in enumerate(SHAPE):
        line = ''
        for i in range(w):
            side = int((i + .5) / w * 2 + 1 - edge) if w > 1 else 1
            shade = 'sqt'[side] if y < 5 else 'tsu'[side]
            if y in (4, 5) and (i == 0 or i == w - 1 or (i + f) % 3 == 0):
                shade = 'ihg'[side]
            line += shade
        rows.append(('.' * ((7 - w) // 2) + line).ljust(7, '.'))
    bright = [(2, 2), (3, 2), (3, 3), (4, 3)][f // 2]
    row = rows[bright[1]]
    rows[bright[1]] = row[:bright[0]] + 'p' + row[bright[0] + 1:]
    put(sheet, 16 + f * 8, 0, '\n'.join(rows))
for n, picture in enumerate(MUSHROOMS):
    put(sheet, 80 + n * 16, 0, picture)
sheet.save(OUT, optimize=True)
