package com.cramdungeon.light;

import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.util.List;

/**
 * What is between the floor and the eye: light that falls in through grates, dust that floats in it, and
 * sparks above the torches. None of it is remembered from one frame to the next, time alone says where it is.
 */
final class Air {

    private static final int SIZE = FloorLight.SIZE;

    /** How far up a beam is seen, in tiles, and how many pixels one tile of height is on the map. */
    private static final float TOP = 5.2f, UP = 14;

    private final DungeonLight light;
    private final RegionLight region;
    private final List<FloorLight.Lamp> grates;
    /** The way a beam goes on the map, from its foot to its top, in pixels. */
    private final float wayX, wayY;
    private final Shaft wide, small;

    private final FloatBuffer quad = Quad.create();
    private final float[] corners = new float[16];

    private static final int MOST = 400;
    private final FloatBuffer motes = Quad.createSet(MOST);
    private int count;

    Air(DungeonLight light, List<FloorLight.Lamp> grates, RegionLight region) {
        this.light = light;
        this.region = region;
        this.grates = grates;
        float[] from = region.grateFrom;
        wayX = from[0] / from[1] * TOP * SIZE;
        wayY = from[2] / from[1] * TOP * SIZE - TOP * UP;
        FloorLight.Lamp a = null, b = null;
        for (FloorLight.Lamp lamp : grates) {
            if (lamp.halfWidth > 1) a = lamp;
            else b = lamp;
        }
        wide = a == null ? null : new Shaft(a);
        small = b == null ? null : new Shaft(b);
    }

    /** A picture of one beam. For each point it adds up all the lit air that is seen there. */
    private final class Shaft {

        final int left, top, width, height;
        final Pixmap pixmap;
        final com.badlogic.gdx.graphics.Texture texture;

        Shaft(FloorLight.Lamp lamp) {
            int sideX = (int) Math.ceil((lamp.halfWidth + .5f) * SIZE), sideY = (int) Math.ceil((lamp.halfDepth + .5f) * SIZE);
            left = (int) Math.floor(Math.min(0, wayX)) - sideX;
            top = (int) Math.floor(Math.min(0, wayY)) - sideY;
            width = (int) Math.ceil(Math.max(0, wayX)) + sideX - left;
            height = (int) Math.ceil(Math.max(0, wayY)) + sideY - top;
            pixmap = new Pixmap(width, height, Pixmap.Format.RGBA8888);
            ByteBuffer pixels = pixmap.getPixels();
            int steps = 48;
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    float sum = 0;
                    for (int i = 0; i < steps; i++) {
                        float up = (i + .5f) / steps;
                        float px = (left + x + .5f - wayX * up) / SIZE, py = (top + y + .5f - wayY * up) / SIZE;
                        float air = FloorLight.pool(lamp, px, py);
                        if (air <= 0) continue;
                        air *= (1 - .75f * FloorLight.bar(px)) * (1 - .75f * FloorLight.bar(py));
                        sum += air * FloorLight.smooth(1, .35f, up) * (.35f + .65f * FloorLight.smooth(0, .3f, up));
                    }
                    pixels.put((x + y * width) * 4, (byte) Math.min(255, Math.round(sum / steps * 2.6f * 255)));
                }
            }
            texture = new com.badlogic.gdx.graphics.Texture(new PixmapTextureData(pixmap, null, false, false, true));
        }

        void dispose() {
            texture.dispose();
            pixmap.dispose();
        }
    }

    void dispose() {
        if (wide != null) wide.dispose();
        if (small != null) small.dispose();
    }

    void draw(float time, View view, Torches torches, com.badlogic.gdx.graphics.Texture noise) {
        Blending.setLightMode();
        BeamScript script = null;
        count = 0;
        ((Buffer) motes).position(0);
        for (int n = 0; n < grates.size(); n++) {
            FloorLight.Lamp lamp = grates.get(n);
            Shaft shaft = lamp.halfWidth > 1 ? wide : small;
            float x = Math.round(lamp.x * SIZE), y = Math.round(lamp.z * SIZE);
            if (!view.shows(x + shaft.left, y + shaft.top, x + shaft.left + shaft.width, y + shaft.top + shaft.height)) continue;
            float strength = seen((int) lamp.x, (int) lamp.z) * light.strength();
            if (strength <= 0) continue;
            if (script == null) {
                script = (BeamScript) DungeonLight.lit(BeamScript.class);
                script.camera(null);
                script.uTex.value1i(0);
                script.uNoise.value1i(3);
                script.uTime.value1f(time % 6400);
                noise.bind(3);
            }
            float length = (float) Math.sqrt(wayX * wayX + wayY * wayY);
            script.uWay.value4f(-wayY / length, wayX / length, x, y);
            script.uColor.value3f(region.beam[0] * strength, region.beam[1] * strength, region.beam[2] * strength);
            shaft.texture.bind(0);
            Quad.fill(corners, x + shaft.left, x + shaft.left + shaft.width, y + shaft.top, y + shaft.top + shaft.height, 0, 1, 0, 1);
            ((Buffer) quad).position(0);
            quad.put(corners);
            script.drawQuad(quad);
            dust(lamp, n, x, y, strength, time);
        }
        Texture.activate(0);
        Texture.clear();
        torches.sparks(this, time);
        if (count > 0) {
            MoteScript small = (MoteScript) DungeonLight.lit(MoteScript.class);
            small.camera(null);
            small.uFirst.value3f(region.dust[0], region.dust[1], region.dust[2]);
            small.uSecond.value3f(region.spark[0], region.spark[1], region.spark[2]);
            ((Buffer) motes).position(0);
            small.drawQuadSet(motes, count);
        }
        DungeonLight.lit(null);
        Blending.setNormalMode();
    }

    private float seen(int x, int y) {
        return light.known(x, y) ? Math.max(.15f, light.seen(x, y)) : 0;
    }

    static float hash(int n) {
        n = (n << 13) ^ n;
        n = n * (n * n * 15731 + 789221) + 1376312589;
        return (n & 0x7fffffff) / (float) 0x7fffffff;
    }

    private void dust(FloorLight.Lamp lamp, int index, float x, float y, float strength, float time) {
        int amount = lamp.halfWidth > 1 ? 16 : 8;
        for (int i = 0; i < amount; i++) {
            int seed = (index * 40 + i) * 5;
            float a = hash(seed), b = hash(seed + 1), c = hash(seed + 2), d = hash(seed + 3);
            float up = a - time * (.012f + .014f * b);
            up -= (float) Math.floor(up);
            float px = x + (c * 2 - 1) * lamp.halfWidth * SIZE + wayX * up + (float) Math.sin(time * (.25 + .2 * b) + a * 20) * 4;
            float py = y + (d * 2 - 1) * lamp.halfDepth * SIZE + wayY * up + (float) Math.sin(time * (.2 + .2 * c) + b * 20) * 2;
            float bright = Math.min(1, up * 6) * Math.min(1, (1 - up) * 1.8f) * (.55f + .45f * (float) Math.sin(time * (.5 + d) + c * 30));
            mote(px, py, bright * strength, 0);
        }
    }

    /** Adds a small square of light. */
    void mote(float x, float y, float bright, float kind) {
        if (count == MOST || bright < .02f) return;
        x = (float) Math.floor(x);
        y = (float) Math.floor(y);
        Quad.fill(corners, x, x + 1, y, y + 1, bright, bright, kind, kind);
        motes.put(corners);
        count++;
    }
}
