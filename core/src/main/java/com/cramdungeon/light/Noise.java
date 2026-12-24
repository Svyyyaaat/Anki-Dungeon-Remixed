package com.cramdungeon.light;

import com.badlogic.gdx.graphics.Pixmap;

import java.nio.ByteBuffer;
import java.util.Random;

/** A small picture of random numbers without seams: smooth in red and green, each point by itself in blue. */
final class Noise {

    static final int SIZE = 64;
    private static final int EACH = 4;

    private Noise() {
    }

    static Pixmap create() {
        Pixmap pixmap = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
        ByteBuffer pixels = pixmap.getPixels();
        Random random = new Random(5);
        int cells = SIZE / EACH;
        float[][] values = new float[2][cells * cells];
        for (float[] channel : values) for (int i = 0; i < channel.length; i++) channel[i] = random.nextFloat();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int at = (x + y * SIZE) * 4;
                for (int c = 0; c < 2; c++) {
                    int cellX = x / EACH, cellY = y / EACH;
                    float inX = x % EACH / (float) EACH, inY = y % EACH / (float) EACH;
                    inX = inX * inX * (3 - 2 * inX);
                    inY = inY * inY * (3 - 2 * inY);
                    int nextX = (cellX + 1) % cells, nextY = (cellY + 1) % cells;
                    float top = values[c][cellX + cellY * cells] * (1 - inX) + values[c][nextX + cellY * cells] * inX;
                    float bottom = values[c][cellX + nextY * cells] * (1 - inX) + values[c][nextX + nextY * cells] * inX;
                    pixels.put(at + c, (byte) Math.round((top * (1 - inY) + bottom * inY) * 255));
                }
                pixels.put(at + 2, (byte) random.nextInt(256));
                pixels.put(at + 3, (byte) 255);
            }
        }
        return pixmap;
    }
}
