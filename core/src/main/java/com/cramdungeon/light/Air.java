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
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/**
 * What is between the floor and the eye: light that falls in through above or out of lamps, dust that floats
 * in it, threads of glowworms, and sparks. None of it is remembered from one frame to the next, time alone
 * says where it is.
 */
final class Air {

    private static final int SIZE = FloorLight.SIZE;

    /** How far up daylight is seen, in tiles, and how many pixels one tile of height is on the map. */
    private static final float TOP = 5.2f;
    static final float UP = 14;

    private final DungeonLight light;
    private final RegionLight region;
    private final List<FloorLight.Lamp> above;
    /** The way a beam goes on the map, from its foot to its top, in pixels. */
    private final float wayX, wayY;
    /** One for each light, but those of the same size share one picture. */
    private final Shaft[] shafts;
    /** Whether the light comes from lamps, and not from far above. */
    private final boolean hung;

    private final FloatBuffer quad = Quad.create();
    private final float[] corners = new float[16];

    private static final int MOST = 700;
    private final FloatBuffer motes = Quad.createSet(MOST);
    private int count;

    Air(DungeonLight light, List<FloorLight.Lamp> above, RegionLight region) {
        this.light = light;
        this.region = region;
        this.above = above;
        hung = region.above > RegionLight.DAYLIGHT;
        float[] from = region.from;
        float up = hung ? region.height : TOP;
        wayX = from[0] / from[1] * up * SIZE;
        wayY = from[2] / from[1] * up * SIZE - up * UP;
        shafts = new Shaft[above.size()];
        for (int i = 0; i < shafts.length; i++) {
            FloorLight.Lamp lamp = above.get(i);
            for (int k = 0; k < i && shafts[i] == null; k++) if (above.get(k).halfWidth == lamp.halfWidth && above.get(k).halfDepth == lamp.halfDepth) shafts[i] = shafts[k];
            if (shafts[i] == null) shafts[i] = new Shaft(lamp);
        }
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
                        float air;
                        if (hung) {
                            //a cone, the brightest near the lamp
                            float round = lamp.halfWidth + (region.top - lamp.halfWidth) * up;
                            air = 1 - FloorLight.smooth(.45f, 1, (float) Math.sqrt(px * px + py * py) / round);
                            if (air <= 0) continue;
                            sum += air * (.25f + .75f * FloorLight.smooth(0, .4f, up)) * (region.above == RegionLight.WORMS ? 1 : 1 + 1.6f * up * up * up);
                            continue;
                        }
                        air = FloorLight.pool(lamp, px, py);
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
        for (Shaft shaft : new HashSet<>(Arrays.asList(shafts))) shaft.dispose();
    }

    void draw(float time, View view, Torches torches, com.badlogic.gdx.graphics.Texture noise) {
        Blending.setLightMode();
        BeamScript script = null;
        count = 0;
        ((Buffer) motes).position(0);
        for (int n = 0; n < above.size(); n++) {
            FloorLight.Lamp lamp = above.get(n);
            Shaft shaft = shafts[n];
            float x = Math.round(lamp.x * SIZE), y = Math.round(lamp.z * SIZE);
            if (!view.shows(x + shaft.left, y + shaft.top, x + shaft.left + shaft.width, y + shaft.top + shaft.height)) continue;
            float strength = seen((int) lamp.x, (int) lamp.z) * light.flicker(FloorLight.ABOVE);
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
            float swing = light.swing(lamp);
            if (hung && region.above != RegionLight.WORMS) {
                //the lamp swings less far than its light on the ground
                script.uFan.value3f(-wayY, swing * .6f, 14);
                float high = swing + swing * .4f * (shaft.top / -wayY), low = swing + swing * .4f * ((shaft.top + shaft.height) / -wayY);
                corners[0] += high;
                corners[4] += high;
                corners[8] += low;
                corners[12] += low;
            } else {
                script.uFan.value3f(0, 0, 0);
            }
            ((Buffer) quad).position(0);
            quad.put(corners);
            script.drawQuad(quad);
            if (region.above == RegionLight.WORMS) worms(n, x, y + wayY, strength, time);
            else dust(lamp, n, x + swing, y, strength, time);
        }
        Texture.activate(0);
        Texture.clear();
        torches.sparks(this, time);
        if (region.many > 0) drift(view, time);
        if (light.extras()) fall(view, time);
        if (count > 0) {
            MoteScript small = (MoteScript) DungeonLight.lit(MoteScript.class);
            small.camera(null);
            small.uFirst.value3f(region.dust[0], region.dust[1], region.dust[2]);
            small.uSecond.value3f(region.spark[0], region.spark[1], region.spark[2]);
            small.uThird.value3f(.62f, .53f, .42f);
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
        int amount = lamp.halfWidth > 1.5f ? 16 : lamp.halfWidth > 1 ? 13 : 8;
        for (int i = 0; i < amount; i++) {
            int seed = (index * 40 + i) * 5;
            float a = hash(seed), b = hash(seed + 1), c = hash(seed + 2), d = hash(seed + 3);
            float up = a - time * (.012f + .014f * b);
            up -= (float) Math.floor(up);
            float side = hung ? 1 + (region.top / lamp.halfWidth - 1) * up : 1;
            float px = x + (c * 2 - 1) * side * lamp.halfWidth * SIZE + wayX * up + (float) Math.sin(time * (.25 + .2 * b) + a * 20) * 4;
            float py = y + (d * 2 - 1) * side * lamp.halfDepth * SIZE + wayY * up + (float) Math.sin(time * (.2 + .2 * c) + b * 20) * 2;
            float bright = Math.min(1, up * 6) * Math.min(1, (1 - up) * 1.8f) * (.55f + .45f * (float) Math.sin(time * (.5 + d) + c * 30));
            mote(px, py, bright * strength, 0);
        }
    }

    /** Threads hang from the ceiling, with glowing drops on them and a worm at the end of each. */
    private void worms(int index, float x, float y, float strength, float time) {
        for (int i = 0; i < 15; i++) {
            int seed = (index * 20 + i) * 7 + 3;
            float a = hash(seed), b = hash(seed + 1), c = hash(seed + 2), d = hash(seed + 3);
            float bright = (.55f + .45f * (float) Math.sin(time * (.35 + .3 * a) + b * 30)) * strength;
            float px = (float) Math.floor(x + (i - 7) * 2.6f + a * 2), top = (float) Math.floor(y - 22 + b * 12), length = 7 + c * 15;
            float sway = (float) Math.sin(time * .7 + px * .15);
            line(px, top, length, 0, .30f * bright);
            for (float k = .35f + .2f * d; k < .95f; k += .27f) mote(px, top + length * k, .5f * bright, 0);
            px += Math.round(sway * .6f);
            mote(px, top + length, bright * 1.1f, 0);
            mote(px, top + length + 1, bright * .8f, 0);
        }
    }

    /** What floats around everywhere, in the parts of the map that are seen now. */
    private void drift(View view, float time) {
        int size = 3 * SIZE;
        for (int cellY = Math.max(0, view.y / size); cellY * size < view.y + view.height; cellY++) {
            for (int cellX = Math.max(0, view.x / size); cellX * size < view.x + view.width; cellX++) {
                for (int i = 0; i < region.many; i++) {
                    int seed = (cellX * 57 + cellY * 131 + i) * 11;
                    float each = 5 + 4 * hash(seed), all = time / each + hash(seed + 1);
                    int turn = (int) all;
                    float age = all - turn;
                    float a = hash(seed + turn * 13 + 2), b = hash(seed + turn * 17 + 3);
                    float x = (cellX + a) * size + (float) Math.sin(age * 6 + b * 6) * 5, y = (cellY + b) * size - age * each * region.rise;
                    float bright = Math.min(1, age * 5) * (1 - age) * (.6f + .4f * (float) Math.sin(time * (2 + a) + b * 20));
                    mote(x, y, bright * light.inSight(x, y), region.embers ? 1 : 0);
                }
            }
        }
    }

    /** Now and then a drop or some grit falls from the ceiling, or a spark jumps out of the lava. */
    private void fall(View view, float time) {
        int kind = region.life;
        if (kind != RegionLight.DRIPS && kind != RegionLight.CRUMBS && kind != RegionLight.HOPS) return;
        int size = (kind == RegionLight.CRUMBS ? 4 : 3) * SIZE;
        for (int cellY = Math.max(0, view.y / size); cellY * size < view.y + view.height + HIGH; cellY++) {
            for (int cellX = Math.max(0, view.x / size); cellX * size < view.x + view.width; cellX++) {
                int seed = (cellX * 83 + cellY * 157) * 19 + 5;
                if (hash(seed) > (kind == RegionLight.CRUMBS ? .85f : .6f)) continue;
                float each = (kind == RegionLight.CRUMBS ? 5 : 3) + 5 * hash(seed + 1), all = time / each + hash(seed + 2);
                int turn = (int) all;
                float age = (all - turn) * each;
                if (age > 2.6f) continue;
                //a leak stays where it is
                int place = seed + (kind == RegionLight.DRIPS ? 0 : turn * 23);
                float x = (cellX + hash(place + 3)) * size, y = (cellY + hash(place + 4)) * size;
                int ground = light.ground(x, y);
                if (ground == DungeonLight.NOTHING || (kind == RegionLight.HOPS) != (ground == DungeonLight.LAVA)) continue;
                float seen = light.inSight(x, y);
                if (seen <= 0) continue;
                if (kind == RegionLight.DRIPS) drip(x, y, age, seen, ground == DungeonLight.WATER);
                else if (kind == RegionLight.CRUMBS) crumbs(x, y, age, seen, place + 5);
                else hop(x, y, age, seen, hash(place + 5), hash(place + 6));
            }
        }
    }

    /** From how high they fall, in pixels, and how long that takes. */
    private static final float HIGH = 52, FALLS = .5f;

    private void drip(float x, float y, float age, float seen, boolean water) {
        float down = age / FALLS;
        if (down < 1) {
            float length = (float) Math.floor(1 + 3 * down);
            box(x, y - HIGH * (1 - down * down) - length, 1, length, Math.min(1, down * 4) * (.4f + .35f * down) * seen, 0);
            return;
        }
        float after = (age - FALLS) / (water ? .7f : .32f);
        if (after >= 1) return;
        float bright = (1 - after) * .75f * seen;
        if (water) {
            //a ring that gets wider
            float wide = (float) Math.floor(1 + 6 * after), high = (float) Math.floor(wide * .45f);
            box(x - wide + 1, y - high, wide * 2 - 1, 1, bright * .6f, 0);
            box(x - wide + 1, y + high, wide * 2 - 1, 1, bright * .8f, 0);
            if (high > 1) {
                box(x - wide, y - high + 1, 1, high * 2 - 1, bright * .7f, 0);
                box(x + wide, y - high + 1, 1, high * 2 - 1, bright * .7f, 0);
            }
        } else {
            float up = 9 * after * (1 - after) * 2;
            mote(x - 1 - 4 * after, y - up, bright, 0);
            mote(x + 1 + 3 * after, y - up * .7f, bright, 0);
            if (after < .4f) mote(x, y, bright, 0);
        }
    }

    /** A trickle that gets thinner, and a little dust where it lands. */
    private void crumbs(float x, float y, float age, float seen, int seed) {
        for (int i = 0; i < 30; i++) {
            float a = hash(seed + i * 3), b = hash(seed + i * 3 + 1), down = (age - i * i * .0011f - i * .012f - a * .05f) / FALLS;
            if (down <= 0 || down > 2.6f) continue;
            float side = (b - .5f) * (i < 18 ? 3 : 5);
            if (down < 1) {
                box(x + side, y - HIGH * (1 - down * down), 1, down > .5f ? 2 : 1, Math.min(1, down * 3) * (.55f + .4f * a) * seen, 2);
            } else {
                float after = (down - 1) / 1.6f;
                if (i % 3 == 0) box(x + side + (b - .5f) * 14 * after, y - 1 - 5 * after * a, 2, 2, (1 - after) * .34f * seen, 2);
                else mote(x + side * (1 + after * 1.8f), y - 3 * after * (1 - after) * 2 + a * 2, (1 - after) * .7f * seen, 2);
            }
        }
    }

    private void hop(float x, float y, float age, float seen, float a, float b) {
        for (int i = 0; i < 3; i++) {
            float along = (age - i * .045f) / (.8f + .3f * a);
            if (along <= 0 || along >= 1) continue;
            float bright = (i == 0 ? 1 : .55f / i) * (1 - along * .5f) * seen;
            mote(x + (b - .5f) * 20 * along, y - (12 + 9 * a) * 4 * along * (1 - along), bright, 1);
        }
        if (age < .3f) box(x - 1, y, 3, 1, (1 - age / .3f) * .8f * seen, 1);
    }

    private void box(float x, float y, float width, float height, float bright, float kind) {
        if (count == MOST || bright < .02f) return;
        x = (float) Math.floor(x);
        y = (float) Math.floor(y);
        Quad.fill(corners, x, x + width, y, y + height, bright, bright, kind, kind);
        motes.put(corners);
        count++;
    }

    /** A line down that gets brighter. */
    private void line(float x, float y, float length, float from, float to) {
        if (count == MOST) return;
        Quad.fill(corners, x, x + 1, y, y + length, from, from, 0, 0);
        corners[10] = corners[14] = to;
        motes.put(corners);
        count++;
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
