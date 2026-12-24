package com.cramdungeon.light;

import com.badlogic.gdx.graphics.Pixmap;

/**
 * Gives the flat pictures of the tiles some depth: next to a dark pixel, light from the side finds an edge.
 * That's how the joints between bricks catch the light of a torch.
 */
final class PixelRelief {

    private static final int SIZE = FloorLight.SIZE;
    private static final float STRENGTH = 2.6f;

    private final int columns, tiles;
    private final float[] slopeX, slopeY;

    PixelRelief(Pixmap sheet) {
        columns = sheet.getWidth() / SIZE;
        tiles = columns * (sheet.getHeight() / SIZE);
        slopeX = new float[tiles * SIZE * SIZE];
        slopeY = new float[tiles * SIZE * SIZE];
        for (int tile = 0; tile < tiles; tile++) {
            for (int y = 0; y < SIZE; y++) {
                for (int x = 0; x < SIZE; x++) {
                    int at = (tile * SIZE + y) * SIZE + x;
                    slopeX[at] = STRENGTH * (light(sheet, tile, x - 1, y, x, y) - light(sheet, tile, x + 1, y, x, y));
                    slopeY[at] = STRENGTH * (light(sheet, tile, x, y - 1, x, y) - light(sheet, tile, x, y + 1, x, y));
                }
            }
        }
    }

    /** How bright a pixel is. If it is empty or in another tile, it counts as the one in the middle. */
    private float light(Pixmap sheet, int tile, int x, int y, int middleX, int middleY) {
        int color = x < 0 || y < 0 || x >= SIZE || y >= SIZE ? 0 : pixel(sheet, tile, x, y);
        if ((color & 0xFF) < 128) color = pixel(sheet, tile, middleX, middleY);
        if ((color & 0xFF) < 128) return 0;
        return ((color >>> 24) * .35f + (color >>> 16 & 0xFF) * .5f + (color >>> 8 & 0xFF) * .15f) / 255f;
    }

    private int pixel(Pixmap sheet, int tile, int x, int y) {
        return sheet.getPixel(tile % columns * SIZE + x, tile / columns * SIZE + y);
    }

    float x(int tile, int x, int y) {
        return tile < 0 || tile >= tiles ? 0 : slopeX[(tile * SIZE + y) * SIZE + x];
    }

    float y(int tile, int x, int y) {
        return tile < 0 || tile >= tiles ? 0 : slopeY[(tile * SIZE + y) * SIZE + x];
    }
}
