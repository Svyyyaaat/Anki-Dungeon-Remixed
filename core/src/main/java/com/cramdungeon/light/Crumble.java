package com.cramdungeon.light;

import com.watabou.gltextures.SmartTexture;
import com.watabou.glwrap.Quad;
import com.watabou.noosa.Image;
import com.watabou.noosa.NoosaScript;
import com.watabou.utils.RectF;

import java.nio.Buffer;
import java.nio.FloatBuffer;

/**
 * What is left of an enemy falls apart into the pixels it is made of, from the top down, and they drift away.
 * It is only another picture for the time in which the game lets them fade away.
 */
public final class Crumble {

    /** All of it in parts of that time: when the first pixel comes off, when the last one does, and how long one is in the air. */
    private static final float FIRST = .06f, LAST = .58f, FLIES = .30f;
    /** How far one gets, in pixels. */
    private static final float UP = 17, SIDE = 13;

    private final SmartTexture texture;
    private final float alpha;
    private final int count;
    private final short[] x, y;
    private final float[] u, v, starts, stays, side, up;
    private final FloatBuffer quads;
    private final float[] corners = new float[16];
    private float progress;

    /** Null if it has to fade away like it always did. */
    public static Crumble of(Image image) {
        DungeonLight light = DungeonLight.current();
        if (light == null || !light.extras() || image.texture == null || image.texture.bitmap == null || image.am <= 0) return null;
        return new Crumble(image);
    }

    private Crumble(Image image) {
        texture = image.texture;
        alpha = image.am;
        RectF frame = image.frame();
        int left = Math.round(frame.left * texture.width), top = Math.round(frame.top * texture.height);
        int width = Math.round(frame.width() * texture.width), height = Math.round(frame.height() * texture.height), most = width * height;
        x = new short[most];
        y = new short[most];
        u = new float[most];
        v = new float[most];
        starts = new float[most];
        stays = new float[most];
        side = new float[most];
        up = new float[most];
        int first = height, n = 0;
        for (int row = 0; row < height; row++) {
            for (int column = 0; column < width; column++) {
                if ((texture.bitmap.getPixel(left + column, top + row) & 255) < 40) continue;
                first = Math.min(first, row);
                x[n] = (short) (image.flipHorizontal ? width - 1 - column : column);
                y[n] = (short) row;
                u[n] = (left + column + .5f) / texture.width;
                v[n] = (top + row + .5f) / texture.height;
                n++;
            }
        }
        count = n;
        quads = Quad.createSet(Math.max(1, count));
        //all of them go the same way, like in a draught
        int seed = (int) (image.x * 31 + image.y * 17);
        float wind = Air.hash(seed) < .5f ? -1 : 1;
        for (int i = 0; i < count; i++) {
            float a = Air.hash(seed + i * 3), b = Air.hash(seed + i * 3 + 1), c = Air.hash(seed + i * 3 + 2);
            float down = (y[i] - first) / (float) Math.max(1, height - first), across = (wind > 0 ? x[i] : width - 1 - x[i]) / (float) width;
            float order = down * .55f + (1 - across) * .2f + a * .25f;
            starts[i] = FIRST + (LAST - FIRST) * order;
            //a lot of them are gone soon, so that it doesn't get too much
            stays[i] = b < .4f ? FLIES * .25f * (1 + c) : FLIES * (.6f + .7f * c);
            side[i] = wind * (.35f + .65f * b) * SIDE;
            up[i] = (.45f + .55f * a) * UP;
        }
    }

    /** How much of them is still there, 0 to 1. */
    public float left() {
        return Math.max(0, 1 - Math.max(0, progress - FIRST) / (LAST - FIRST));
    }

    /** @param matrix where the picture is */
    public void draw(Image image, float[] matrix) {
        //its color may be set back in between
        progress = Math.max(progress, 1 - image.am / alpha);
        NoosaScript script = NoosaScript.get();
        texture.bind();
        script.camera(image.camera());
        script.picture(texture, image.frame(), image.flipHorizontal);
        script.uModel.valueM4(matrix);
        for (int part = 0; part < 3; part++) {
            int n = 0;
            ((Buffer) quads).position(0);
            for (int i = 0; i < count; i++) {
                float age = (progress - starts[i]) / stays[i];
                if (age >= 1 || (age <= 0 ? 0 : age < .6f ? 1 : 2) != part) continue;
                float left = x[i], top = y[i];
                if (age > 0) {
                    //slow at first, then the air takes them along
                    float far = age * age * (stays[i] / FLIES);
                    left += Math.round(side[i] * far + (float) Math.sin(age * 5 + up[i]) * 1.2f * age);
                    top -= Math.round(up[i] * far);
                }
                Quad.fill(corners, left, left + 1, top, top + 1, u[i], u[i], v[i], v[i]);
                quads.put(corners);
                n++;
            }
            if (n == 0) continue;
            ((Buffer) quads).position(0);
            float bright = part == 0 ? 1 : 1.2f;
            script.lighting(image.rm * bright, image.gm * bright, image.bm * bright, alpha * (part == 2 ? .5f : 1), image.ra, image.ga, image.ba, 0);
            script.drawQuadSet(quads, n);
        }
    }
}
