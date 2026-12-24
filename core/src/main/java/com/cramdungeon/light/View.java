package com.cramdungeon.light;

import com.watabou.noosa.Camera;

/** The part of the map that is on the screen, in pixels of the map. */
final class View {

    int x, y, width, height;

    /** A little more of what is above: it shows in the water. */
    private static final int ABOVE = 24;

    void follow(Camera camera, int mapWidth, int mapHeight) {
        float[] m = camera.matrix;
        x = Math.max(0, (int) Math.floor((-1 - m[12]) / m[0]) - 1);
        y = Math.max(0, (int) Math.floor((1 - m[13]) / m[5]) - 1 - ABOVE);
        //the soft light has bigger points, which shouldn't move about
        x -= x % DungeonLight.GLOW;
        y -= y % DungeonLight.GLOW;
        width = Math.min(mapWidth, (int) Math.ceil((1 - m[12]) / m[0]) + 1) - x;
        height = Math.min(mapHeight, (int) Math.ceil((-1 - m[13]) / m[5]) + 1) - y;
        if (width <= 0 || height <= 0) {
            x = y = 0;
            width = height = 1;
        }
    }

    boolean shows(float left, float top, float right, float bottom) {
        return right > x && bottom > y && left < x + width && top < y + height;
    }
}
