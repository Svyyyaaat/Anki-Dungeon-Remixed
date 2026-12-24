package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.SewerBossLevel;
import com.shatteredpixel.shatteredpixeldungeon.levels.SewerLevel;

/** The colors of the light in one part of the dungeon. 1 shows a picture as bright as it is. */
final class RegionLight {

    /** Cold light that comes from everywhere. */
    float[] sky;
    float[] torch;
    /** Light that falls through a grate in the ceiling, and where it comes from: x, up, z. */
    float[] grate, grateFrom;
    /** The same light in the dusty air, and the dust. */
    float[] beam, dust;
    /** Tint of the water, what shows in it where nothing is near, and light of its own. */
    float[] water, deep, waterGlow = {0, 0, 0};
    /** Mist far down in a chasm. */
    float[] haze;
    /** Sparks above a torch. */
    float[] spark = {1, .55f, .15f};
    /** The lamp that goes with the hero. */
    float[] lamp;
    /** Tints of dark and of bright places. */
    float[] shade, bright;
    /** How much of the light lit places give to what is around them. */
    float bounce;
    /** How far a torch shines, and how far apart they are at least, in tiles. */
    float reach, every;

    private RegionLight() {
    }

    private static final RegionLight SEWERS = new RegionLight();

    static {
        SEWERS.sky = new float[]{.115f, .18f, .26f};
        SEWERS.torch = new float[]{2.5f, 1.22f, .42f};
        SEWERS.grate = new float[]{.58f, .87f, 1.05f};
        SEWERS.grateFrom = new float[]{.42f, 1, .30f};
        SEWERS.beam = new float[]{.42f, .72f, .85f};
        SEWERS.dust = new float[]{.55f, .75f, .8f};
        SEWERS.water = new float[]{.74f, .95f, 1};
        SEWERS.deep = new float[]{.012f, .035f, .045f};
        SEWERS.haze = new float[]{.010f, .024f, .034f};
        SEWERS.lamp = new float[]{.78f, .62f, .46f};
        SEWERS.shade = new float[]{.88f, .98f, 1.1f};
        SEWERS.bright = new float[]{1.05f, 1, .95f};
        SEWERS.bounce = .5f;
        SEWERS.reach = 6.6f;
        SEWERS.every = 5.5f;
    }

    /** The light of that level, or null if it has none yet: only the sewers do. */
    static RegionLight of(Level level) {
        return level instanceof SewerLevel && !(level instanceof SewerBossLevel) && Dungeon.branch == 0 ? SEWERS : null;
    }
}
