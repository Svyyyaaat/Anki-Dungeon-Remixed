package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.VaultLevel;

/** Which colors the light has in a part of the dungeon, and what it comes from. Colors are red, green and blue; 1 is as bright as the tiles are painted. */
final class RegionLight implements Cloneable {

    /** Cold light that comes from everywhere. */
    float[] sky;
    /** There are two kinds of lamps on the walls, and what each of them looks like. */
    float[] first, second;
    int firstLook = TORCH, secondLook = TORCH;
    static final int TORCH = 0, CRYSTAL = 1, RED_TORCH = 2, MUSHROOM = 3;
    /** If this part of the dungeon has places for torches already, they hang there. */
    boolean niches;
    /**
     * What lights the middle of large rooms from above: daylight through a grate right below the city, and
     * deeper down, where no day ever gets, a lantern on a chain, threads of glowworms, or a floating stone.
     */
    int above = NOTHING;
    static final int NOTHING = 0, DAYLIGHT = 1, LANTERN = 2, WORMS = 3, STONE = 4;
    /** The color of that light, and for daylight where it comes from: x, up, z. */
    float[] fall, from = {0, 1, 0};
    /** How high a lamp hangs, how far its light reaches on the ground, and how wide it is at the top, in tiles. */
    float height = 1, wide = 1, top;
    /** How far apart these are at least, in tiles. */
    float apart = 6.7f;
    /** How far its light swings on the ground, in pixels, and how fast. */
    float swing, swingSpeed;
    /** The same light in the dusty air, and the dust. */
    float[] beam = {0, 0, 0}, dust = {0, 0, 0};
    /** Cracks in the floor glow, in the color of {@link #fall}. */
    boolean cracks;
    /** Tiny things in the water that shine when it moves. */
    float[] algae = {0, 0, 0};
    /** Tint of the water, and what shows in it where nothing is near. */
    float[] water, deep;
    boolean lava;
    /** Mist far down in a chasm. */
    float[] haze;
    /** Sparks above a torch. */
    float[] spark = {1, .55f, .15f};
    /** What floats around everywhere: how many for every nine tiles, how fast they rise, and if they look like sparks or like dust. */
    int many;
    float rise;
    boolean embers;
    /** What else moves there by itself. */
    int life = NOTHING;
    static final int DRIPS = 1, CHAINS = 2, CRUMBS = 3, PAGES = 4, HOPS = 5;
    /** The lamp that goes with the hero. */
    float[] lamp = {.78f, .66f, .56f};
    /** Tints of dark and of bright places. */
    float[] shade, bright;
    /** The color of all shadows there. See {@link Shaders#MOOD}. */
    float[] mood;
    /** Water has more of it, so that it can be told from the ground. */
    float[] pool;
    /** How much color of their own its tiles keep. */
    float own = .36f;
    /** How much of the light lit places give to what is around them. */
    float bounce = .5f;
    /** Which side doors hang on: -1 is left, 1 is right, and 0 if there are two leaves. */
    int hinge = -1;
    /** How far a torch shines, and how far apart they are at least, in tiles. */
    float reach = 6.6f, every = 5.5f;

    private RegionLight() {
    }

    /** How bright the darkest places are. */
    static final float LEAST = .70f;

    /** The color of the light there always is. Half of it is the color of the place. */
    float least(int color) {
        return .5f + .5f * sky[color] / (sky[0] * .3f + sky[1] * .55f + sky[2] * .15f);
    }

    /** How much of that light is needed where it is that bright: a lot in the dark, and none next to a torch. */
    static float needed(float bright) {
        return (float) Math.sqrt(Math.sqrt(bright * bright * bright * bright + LEAST * LEAST * LEAST * LEAST)) - bright;
    }

    private RegionLight copy() {
        try {
            return (RegionLight) clone();
        } catch (CloneNotSupportedException e) {
            throw new RuntimeException(e);
        }
    }

    private static float[] rgb(float r, float g, float b) {
        return new float[]{r, g, b};
    }

    /** That color, as bright as white. */
    private static float[] even(float r, float g, float b) {
        float l = r * .3f + g * .55f + b * .15f;
        return rgb(r / l, g / l, b / l);
    }

    private static final RegionLight SEWERS = new RegionLight(), PRISON = new RegionLight(), CAVES = new RegionLight(),
            CITY = new RegionLight(), HALLS = new RegionLight(), DEAD_END = new RegionLight(), CRYSTAL_MINE, GNOLL_MINE, VAULT;

    static {
        RegionLight r = SEWERS;
        r.mood = even(.56f, .96f, 1.40f);
        r.pool = even(.42f, 1, 1.52f);
        r.life = DRIPS;
        r.sky = rgb(.115f, .18f, .26f);
        r.first = r.second = rgb(2.65f, 1.62f, 1.02f);
        r.fall = rgb(.58f, .87f, 1.05f);
        r.from = rgb(.42f, 1, .30f);
        r.above = DAYLIGHT;
        r.beam = rgb(.42f, .72f, .85f);
        r.dust = rgb(.55f, .75f, .8f);
        r.water = rgb(.74f, .95f, 1);
        r.deep = rgb(.012f, .035f, .045f);
        r.haze = rgb(.010f, .024f, .034f);
        r.shade = rgb(.88f, .98f, 1.1f);
        r.bright = rgb(1.05f, 1, .95f);

        r = PRISON;
        r.mood = even(.70f, .94f, 1.42f);
        r.pool = even(.46f, .94f, 1.72f);
        r.life = CHAINS;
        r.sky = rgb(.12f, .14f, .245f);
        r.first = r.second = rgb(2.8f, 1.64f, 1.02f);
        r.niches = true;
        r.above = LANTERN;
        r.fall = rgb(1.18f, .98f, .78f);
        r.height = 1.9f;
        r.wide = 1.9f;
        r.top = .16f;
        r.swing = 3.4f;
        r.swingSpeed = 1.15f;
        r.beam = rgb(.36f, .26f, .15f);
        r.dust = rgb(.9f, .68f, .36f);
        r.water = rgb(1, 1.15f, 1.35f);
        r.deep = rgb(.018f, .03f, .055f);
        r.haze = rgb(.012f, .018f, .036f);
        r.shade = rgb(.92f, .95f, 1.12f);
        r.bright = rgb(1.06f, 1, .92f);
        r.bounce = .55f;
        r.reach = 6.2f;
        r.every = 5;

        r = CAVES;
        r.mood = even(.60f, 1, 1.38f);
        r.pool = even(.36f, 1, 1.50f);
        r.life = CRUMBS;
        r.hinge = 1;
        r.sky = rgb(.10f, .165f, .235f);
        r.first = rgb(2.65f, 1.56f, .98f);
        r.second = rgb(.34f, 1.5f, 1.65f);
        r.secondLook = CRYSTAL;
        r.above = WORMS;
        r.fall = rgb(.42f, .98f, 1.25f);
        r.height = 2.4f;
        r.wide = 2.3f;
        r.top = 1.1f;
        r.apart = 8.2f;
        r.beam = rgb(.08f, .20f, .25f);
        r.dust = rgb(.45f, .95f, 1);
        r.algae = rgb(.06f, .55f, .62f);
        r.many = 1;
        r.rise = 5;
        r.water = rgb(1.1f, 1.7f, 1.75f);
        r.deep = rgb(.012f, .04f, .05f);
        r.haze = rgb(.010f, .028f, .036f);
        r.shade = rgb(.88f, 1, 1.08f);
        r.bright = rgb(1.05f, 1.01f, .94f);
        r.bounce = .6f;
        r.reach = 6.2f;
        r.every = 5.2f;

        r = CITY;
        r.mood = even(.74f, .95f, 1.36f);
        r.pool = even(.50f, .96f, 1.62f);
        r.life = PAGES;
        r.hinge = 0;
        r.sky = rgb(.13f, .14f, .225f);
        r.own = .42f;
        r.first = r.second = rgb(2.3f, 1.5f, 1f);
        r.above = STONE;
        r.fall = rgb(.46f, .64f, .69f);
        //a lot of what is there is white
        r.lamp = rgb(.62f, .56f, .50f);
        r.height = 1.8f;
        r.wide = 2.2f;
        r.top = .2f;
        r.beam = rgb(.105f, .15f, .17f);
        r.dust = rgb(.75f, .9f, 1);
        r.water = rgb(.80f, 1.35f, 1.65f);
        r.deep = rgb(.022f, .022f, .042f);
        r.haze = rgb(.018f, .018f, .034f);
        r.shade = rgb(.93f, .95f, 1.12f);
        r.bright = rgb(1.05f, 1, .93f);

        r = HALLS;
        r.mood = even(1.36f, .78f, .76f);
        r.pool = even(1.3f, .8f, .8f);
        r.life = HOPS;
        r.hinge = 0;
        r.sky = rgb(.235f, .145f, .20f);
        r.first = r.second = rgb(2.65f, 1.12f, .62f);
        r.firstLook = r.secondLook = RED_TORCH;
        r.cracks = true;
        r.fall = rgb(2.1f, .46f, .14f);
        r.many = 3;
        r.rise = 11;
        r.embers = true;
        r.water = rgb(.9f, .8f, .8f);
        r.lava = true;
        r.deep = rgb(.06f, .008f, .004f);
        r.haze = rgb(.050f, .010f, .016f);
        r.spark = rgb(1, .35f, .1f);
        r.lamp = rgb(.92f, .72f, .65f);
        r.shade = rgb(1.03f, .9f, 1.08f);
        r.bright = rgb(1.06f, .98f, .94f);
        r.bounce = .55f;
        r.reach = 6.4f;

        //lamps shouldn't look like what matters there: crystals that can be mined, and crystals that keep watch
        CRYSTAL_MINE = CAVES.copy();
        CRYSTAL_MINE.secondLook = MUSHROOM;
        CRYSTAL_MINE.own = .75f;
        GNOLL_MINE = CAVES.copy();
        GNOLL_MINE.own = .75f;
        VAULT = CITY.copy();
        VAULT.above = NOTHING;
        VAULT.life = NOTHING;

        r = DEAD_END;
        r.sky = CAVES.sky;
        r.first = r.second = CAVES.first;
        r.fall = CAVES.fall;
        r.from = CAVES.from;
        r.above = WORMS;
        r.height = CAVES.height;
        r.wide = CAVES.wide;
        r.top = CAVES.top;
        r.beam = CAVES.beam;
        r.dust = CAVES.dust;
        r.water = HALLS.water;
        r.lava = true;
        r.deep = HALLS.deep;
        r.haze = CAVES.haze;
        r.mood = CAVES.mood;
        r.pool = HALLS.pool;
        r.shade = CAVES.shade;
        r.bright = CAVES.bright;
    }

    /** The light of that level, or null if it has none. */
    static RegionLight of(Level level) {
        String tiles = level.tilesTex(), water = level.waterTex();
        if (tiles == null) return null;
        switch (tiles) {
            case Assets.Environment.TILES_SEWERS:
                return SEWERS;
            case Assets.Environment.TILES_PRISON:
                return PRISON;
            case Assets.Environment.TILES_CAVES:
                return Assets.Environment.WATER_HALLS.equals(water) ? DEAD_END : CAVES;
            case Assets.Environment.TILES_CAVES_CRYSTAL:
                return CRYSTAL_MINE;
            case Assets.Environment.TILES_CAVES_GNOLL:
                return GNOLL_MINE;
            case Assets.Environment.TILES_CITY:
                return level instanceof VaultLevel ? VAULT : CITY;
            case Assets.Environment.TILES_HALLS:
                return HALLS;
            default:
                return null;
        }
    }
}
