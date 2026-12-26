package com.cramdungeon.kitsune;

import com.badlogic.gdx.graphics.Pixmap;
import com.cramdungeon.Kitsune;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalWisp;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CrystalWispSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MirrorSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.Skin;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.Image;
import com.watabou.utils.RectF;
import com.watabou.utils.Reflection;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the Kitsune looks like as something else: that monster, with her tails sticking out.
 * <p>
 * sprites/fox has a picture for every monster, with only the tails: one block for each
 * number of tails, and in it a cell for each frame of the monster's sheet, at the same
 * place in the grid. The cells are wider and higher than the monster's, by the room the
 * tails need to the left of it and above. The tails are drawn with numbers instead of
 * colors (in the red channel, times 16), so that any monster can have the colors of any
 * other. Those are in colors.png, a line for each.
 */
final class FoxSkin {

    private static final String DIR = "sprites/fox/";
    private static final String COLORS = DIR + "colors.png";
    private static final String GODDESS = DIR + "goddess.png";

    /** Not a color: takes away what the monster has there, like a tail of its own. */
    private static final int NOTHING = 15;

    /** Where the top of the head is in each cell, for every file. */
    private static final Map<String, int[][]> HEADS = new HashMap<>();

    private FoxSkin() {
    }

    /** One monster, or for the Chimera the body of the first with the colors of the second. */
    static Skin of(List<Shape> shapes, int tails) {
        final Shape body = shapes.get(0);
        final Shape colors = shapes.get(shapes.size() - 1);
        return build(body.name(), body.mob, colors.ordinal(), tails);
    }

    static Skin of(BossFace.Face face) {
        return build(face.name(), face.mob, Shape.values().length + face.ordinal(), Kitsune.MAX_TAILS);
    }

    static Image icon(List<Shape> shapes, int tails) {
        return of(shapes, tails).icon();
    }

    private static Skin build(String name, Class<? extends Mob> mob, int colors, int tails) {
        //wisps come in three colors, her tail doesn't
        final CharSprite model = mob == CrystalWisp.class ? new CrystalWispSprite.Blue()
                : Reflection.newInstance(mob).sprite();
        final RectF frame = model.frame();
        final int width = Math.round(frame.width() * model.texture.width);
        final int height = Math.round(frame.height() * model.texture.height);
        final int cols = model.texture.width / width;
        final int rows = model.texture.height / height;
        final int count = Math.max(1, Math.min(tails, Kitsune.MAX_TAILS));

        final String file = DIR + name.toLowerCase(Locale.ENGLISH) + ".png";
        final String key = file + ":" + colors + ":" + count;
        final Pixmap drawn = TextureCache.contains(key) ? null : TextureCache.getBitmap(file);
        if (drawn != null) {
            final int cellWidth = drawn.getWidth() / cols;
            final int cellHeight = drawn.getHeight() / rows / Kitsune.MAX_TAILS;
            final Pixmap palette = TextureCache.getBitmap(COLORS);
            final Pixmap sheet = blank(cols * cellWidth, rows * cellHeight);
            final Pixmap source = model.texture.bitmap;
            final int left = cellWidth - width;
            final int top = cellHeight - height;
            for (int row = 0; row < rows; row++) {
                for (int col = 0; col < cols; col++) {
                    copy(source, col * width, row * height, width, height,
                            sheet, col * cellWidth + left, row * cellHeight + top);
                }
            }
            final int from = (count - 1) * rows * cellHeight;
            for (int y = 0; y < sheet.getHeight(); y++) {
                for (int x = 0; x < sheet.getWidth(); x++) {
                    final int pixel = drawn.getPixel(x, from + y);
                    if ((pixel & 0xFF) == 0) continue;
                    final int index = pixel >>> 28;
                    sheet.drawPixel(x, y, index == NOTHING ? 0
                            : palette.getPixel(index, colors) & 0xFFFFFF00 | pixel & 0xFF);
                }
            }
            final int x = Math.round(frame.left * source.getWidth());
            final int y = Math.round(frame.top * source.getHeight());
            HEADS.put(file, heads(source, x, y, width, height, head(source, x, y, width, height, drawn, left, top)));
            drawn.dispose();
            palette.dispose();
            put(key, sheet);
        }
        final SmartTexture sheet = TextureCache.get(key);
        final int cellWidth = sheet.width / cols;
        final int cellHeight = sheet.height / rows;
        final Skin skin = new Skin(sheet, model, cellWidth, cellHeight, cellWidth - width, cellHeight - height);
        skin.heads(HEADS.get(file));
        return skin;
    }

    /** Herself, for someone else. */
    static Skin ofHer(Hero hero) {
        final int tier = hero.tier();
        final MirrorSprite model = new MirrorSprite();
        model.updateArmor(tier);
        final int cell = Kitsune.tailCell(hero.tails);
        final String key = Kitsune.SPRITES + ":" + tier + ":" + cell;
        final int cols = model.texture.width / Kitsune.WIDTH;
        final int rows = model.texture.height / Kitsune.HEIGHT;
        if (!TextureCache.contains(key)) {
            final Pixmap tails = TextureCache.get(Kitsune.TAILS).bitmap;
            final Pixmap sheet = blank(cols * Kitsune.TAIL_W, rows * Kitsune.TAIL_H);
            for (int frame = 0; frame < cols; frame++) {
                final int[] offset = Kitsune.frameOffset(frame);
                final int x = frame * Kitsune.TAIL_W;
                final int y = tier * Kitsune.TAIL_H;
                if (offset != null) {
                    copy(tails, cell * Kitsune.TAIL_W + Math.max(0, -offset[0]), 0,
                            Kitsune.TAIL_W - Math.abs(offset[0]), Kitsune.TAIL_H - offset[1],
                            sheet, x + Math.max(0, offset[0]), y + offset[1]);
                }
                copy(model.texture.bitmap, frame * Kitsune.WIDTH, tier * Kitsune.HEIGHT, Kitsune.WIDTH, Kitsune.HEIGHT,
                        sheet, x + Kitsune.HERO_X, y + Kitsune.HERO_Y);
            }
            put(key, sheet);
        }
        return new Skin(TextureCache.get(key), model, Kitsune.TAIL_W, Kitsune.TAIL_H, Kitsune.HERO_X, Kitsune.HERO_Y);
    }

    /** The way she was when people still came to her shrine. */
    static Skin goddess() {
        final MirrorSprite model = new MirrorSprite();
        model.updateArmor(0);
        return new Skin(TextureCache.get(GODDESS), model, Kitsune.TAIL_W, Kitsune.TAIL_H, Kitsune.HERO_X, Kitsune.HERO_Y);
    }

    // --- pictures

    /** The top of a monster's head in one frame of its sheet: in the middle of its highest pixels. */
    private static int[] head(Pixmap sheet, int x, int y, int width, int height, Pixmap drawn, int left, int top) {
        final int cellX = x / width * (width + left) + left;
        final int cellY = y / height * (height + top) + top;
        final int[] heights = new int[width];
        int highest = height;
        for (int i = 0; i < width; i++) {
            int j = 0;
            while (j < height && ((sheet.getPixel(x + i, y + j) & 0xFF) <= 40
                    || drawn.getPixel(cellX + i, cellY + j) >>> 28 == NOTHING)) j++;
            heights[i] = j;
            highest = Math.min(highest, j);
        }
        int sum = 0;
        int count = 0;
        for (int i = 0; i < width; i++) {
            for (int j = heights[i]; j < highest + 4; j++) {
                sum += i;
                count++;
            }
        }
        final int middle = count == 0 ? width / 2 : Math.round(sum / (float) count);
        int row = height;
        for (int i = Math.max(0, middle - 1); i <= Math.min(width - 1, middle + 1); i++) row = Math.min(row, heights[i]);
        return new int[]{middle, row};
    }

    /** Where that head is in all the other frames: it looks nearly the same there, but not at the same place. */
    private static int[][] heads(Pixmap sheet, int x, int y, int width, int height, int[] head) {
        final int cols = sheet.getWidth() / width;
        final int[][] heads = new int[cols * (sheet.getHeight() / height)][];
        for (int cell = 0; cell < heads.length; cell++) {
            final int cellX = cell % cols * width;
            final int cellY = cell / cols * height;
            float least = Float.MAX_VALUE;
            for (int dy = -4; dy <= 4; dy++) {
                for (int dx = -5; dx <= 5; dx++) {
                    float differs = .5f * (Math.abs(dx) + Math.abs(dy));
                    for (int j = head[1]; j < head[1] + 6 && differs < least; j++) {
                        for (int i = head[0] - 3; i <= head[0] + 3; i++) {
                            final int was = pixel(sheet, x, y, i, j, width, height);
                            final int is = pixel(sheet, cellX, cellY, i + dx, j + dy, width, height);
                            if (was != is) differs += was == 0 || is == 0 ? 2 : 1;
                        }
                    }
                    if (differs >= least) continue;
                    least = differs;
                    heads[cell] = new int[]{head[0] + dx, head[1] + dy};
                }
            }
            //nothing like it is there
            if (least > 42) heads[cell] = head;
        }
        return heads;
    }

    /** Everything that can be seen through is 0, and so is what isn't in that frame. */
    private static int pixel(Pixmap sheet, int cellX, int cellY, int x, int y, int width, int height) {
        if (x < 0 || y < 0 || x >= width || y >= height) return 0;
        final int pixel = sheet.getPixel(cellX + x, cellY + y);
        return (pixel & 0xFF) <= 40 ? 0 : pixel;
    }

    private static Pixmap blank(int width, int height) {
        final Pixmap pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        pixmap.setBlending(Pixmap.Blending.None);
        return pixmap;
    }

    /** Only what isn't see-through. */
    private static void copy(Pixmap from, int fromX, int fromY, int width, int height, Pixmap to, int toX, int toY) {
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                final int pixel = from.getPixel(fromX + x, fromY + y);
                if ((pixel & 0xFF) != 0) to.drawPixel(toX + x, toY + y, pixel);
            }
        }
    }

    private static void put(String key, Pixmap pixmap) {
        final SmartTexture texture = TextureCache.create(key, 1, 1);
        texture.bitmap.dispose();
        texture.bitmap = pixmap;
        texture.width = pixmap.getWidth();
        texture.height = pixmap.getHeight();
        texture.filter(Texture.NEAREST, Texture.NEAREST);
    }
}
