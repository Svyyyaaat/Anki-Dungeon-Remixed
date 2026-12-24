package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Where light falls on a floor: a picture with one point for each pixel of the tiles. It is worked out
 * once when the floor is entered, and again around a door that opens or closes.
 *
 * <p>It only reads a copy of the map. Nothing in the level knows about it, nothing is saved, and it has
 * random numbers of its own, so a seed makes the same dungeon with or without it. The torches hang in the
 * same places each time, as only the walls and the seed decide about that.
 *
 * <p>It gives nothing away either: a secret door is a wall here, a hidden trap is floor, and light never
 * passes a wall, not even to its upper edge.
 */
final class FloorLight {

    static final int SIZE = 16;

    /** Height of a wall in tiles, how high a torch burns, and how much of a wall's tile its upper edge takes. */
    private static final float WALL_HEIGHT = 1.12f, TORCH_HEIGHT = .92f;
    static final int RIM = 4;
    /** Rows of a tile that are still seen if there is a wall below it. */
    private static final int BEHIND_WALL = 8;

    /** What the tiles are for the light. A closed door is in the middle of its tile. */
    static final byte OPEN = 0, WALL = 1, DOOR = 2, SIDE_DOOR = 3, LOW = 4;

    /** Which of the picture's channels a light is in: torches flicker in two groups. */
    static final int TORCH_A = 0, TORCH_B = 1, ABOVE = 2, SKY = 3;

    static final class Lamp {
        /** In tiles, y is up. For daylight it is the middle of the light on the ground. */
        final float x, y, z;
        final int channel;
        /** Half the size of a grate, and where it is above the ground. */
        float halfWidth, halfDepth, aboveX, aboveZ;

        private int left, top, width, height;
        private short[] light;
        /** The same as an average for each tile. */
        private float[] tiles;

        /** What it looks like, see {@link RegionLight}. */
        int look;
        /** Lamps that swing don't do it all at once. */
        float phase;
        /** Not if its wall is gone. */
        boolean on = true;

        private Lamp(float x, float y, float z, int channel) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.channel = channel;
        }
    }

    /** One of the lamps that light someone: the way to it, and how much of its light gets there. */
    static final class Ray {
        Lamp lamp;
        float x, y, z;
        float light;
        /** The same for the ground there. */
        float ground;
    }

    final int width, height;
    /** The picture: the square root of each kind of light, so dark places have more steps. */
    final byte[] picture;
    final List<Lamp> torches = new ArrayList<>(), above = new ArrayList<>();

    private final RegionLight region;
    private final byte[] cells;
    /** Ways out of a room, as far as they are known. They are always a little brighter, so they can be found. */
    private final boolean[] ways;
    /** Lava, and crystals that shine. */
    private final byte[] glows;
    private static final byte LAVA = 1, CRYSTAL = 2, CRACK = 3, CANDLE = 4;
    /** Where candles are on the floor: the map itself doesn't know. */
    private volatile boolean[] candles;
    private final long seed;
    private final float every;
    private final float[] day;
    private final PixelRelief relief;
    private int[] visuals;
    /** The light that falls on each tile, one list for each kind. */
    private final float[][] averages;

    /**
     * @param map     the terrain of the level
     * @param visuals which picture of the tile sheet each tile shows, for {@code relief}
     * @param every   how far apart the torches are at least, or 0 if the floor is meant to be dark
     */
    FloorLight(int width, int height, int[] map, int[] visuals, PixelRelief relief, RegionLight region, long seed, float every) {
        this.width = width;
        this.height = height;
        this.region = region;
        this.relief = relief;
        this.visuals = visuals;
        picture = new byte[width * height * SIZE * SIZE * 4];
        averages = new float[3][width * height];
        cells = new byte[width * height];
        ways = new boolean[width * height];
        glows = new byte[width * height];
        candles = new boolean[width * height];
        this.seed = seed;
        this.every = every;
        for (int i = 0; i < cells.length; i++) {
            cells[i] = kind(map, i);
            ways[i] = isWay(map[i]);
            glows[i] = glow(map, i);
        }
        float[] g = region.from;
        float length = (float) Math.sqrt(g[0] * g[0] + g[1] * g[1] + g[2] * g[2]);
        day = new float[]{g[0] / length, g[1] / length, g[2] / length};
        hang(map, new Random(seed * 31 + 7), every);
    }

    // --- the map

    private static boolean isWall(int terrain) {
        switch (terrain) {
            case Terrain.WALL:
            case Terrain.WALL_DECO:
            case Terrain.SECRET_DOOR:
            case Terrain.BOOKSHELF:
            case Terrain.LOCKED_EXIT:
            case Terrain.UNLOCKED_EXIT:
                return true;
            default:
                return false;
        }
    }

    private static boolean isDoor(int terrain) {
        switch (terrain) {
            case Terrain.DOOR:
            case Terrain.OPEN_DOOR:
            case Terrain.LOCKED_DOOR:
            case Terrain.HERO_LKD_DR:
            case Terrain.CRYSTAL_DOOR:
                return true;
            default:
                return false;
        }
    }

    private static boolean isWay(int terrain) {
        return isDoor(terrain) || terrain == Terrain.ENTRANCE || terrain == Terrain.ENTRANCE_SP || terrain == Terrain.EXIT;
    }

    private byte glow(int[] map, int cell) {
        int terrain = map[cell];
        if (candles[cell]) return CANDLE;
        if (terrain == Terrain.WATER && region.lava) return LAVA;
        if (terrain == Terrain.EMPTY_DECO && region.cracks) return CRACK;
        return terrain == Terrain.MINE_CRYSTAL ? CRYSTAL : 0;
    }

    private byte kind(int[] map, int cell) {
        int terrain = map[cell];
        if (isWall(terrain)) return WALL;
        switch (terrain) {
            case Terrain.DOOR:
            case Terrain.LOCKED_DOOR:
            case Terrain.HERO_LKD_DR:
                int x = cell % width;
                return x > 0 && x < width - 1 && isWall(map[cell - 1]) && isWall(map[cell + 1]) ? DOOR : SIDE_DOOR;
            case Terrain.STATUE:
            case Terrain.STATUE_SP:
            case Terrain.BARRICADE:
            case Terrain.ALCHEMY:
            case Terrain.REGION_DECO:
            case Terrain.REGION_DECO_ALT:
            case Terrain.MINE_CRYSTAL:
            case Terrain.MINE_BOULDER:
                return LOW;
            default:
                return OPEN;
        }
    }

    /** What is there. Everything outside the map is wall. */
    byte at(int x, int y) {
        return x < 0 || y < 0 || x >= width || y >= height ? WALL : cells[x + y * width];
    }

    private boolean wall(int x, int y) {
        return at(x, y) == WALL;
    }

    /** Whether there is nothing but rock around this tile, so that it's always black. */
    private boolean rock(int cellX, int cellY) {
        for (int y = cellY - 1; y <= cellY + 1; y++) for (int x = cellX - 1; x <= cellX + 1; x++) if (!wall(x, y)) return false;
        return true;
    }

    // --- where the lights are

    /** Neither wall nor any kind of door, so that finding a secret door doesn't move the torches. */
    private boolean room(int[] map, int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return false;
        int terrain = map[x + y * width];
        return !isWall(terrain) && !isDoor(terrain);
    }

    private boolean near(float x, float y, float distance) {
        for (Lamp lamp : torches) {
            float dx = x + .5f - lamp.x, dy = (y + 1.34f - lamp.z) * 1.2f;
            if (dx * dx + dy * dy < distance * distance) return true;
        }
        return false;
    }

    private void hang(float x, float y) {
        boolean first = torches.size() % 2 == 0;
        int look = first ? region.firstLook : region.secondLook;
        if (look == RegionLight.CRYSTAL && torches.size() % 4 == 1) look = RegionLight.MUSHROOM;
        //mushrooms grow lower than crystals
        Lamp lamp = new Lamp(x + .5f, look == RegionLight.MUSHROOM ? .6f : TORCH_HEIGHT, y + 1.34f, first ? TORCH_A : TORCH_B);
        lamp.look = look;
        torches.add(lamp);
    }

    private void hang(int[] map, Random random, float every) {
        //niches with torches in them are there even if the floor is dark
        if (region.niches) {
            for (int i = 0; i < map.length - width; i++) {
                if (map[i] == Terrain.WALL_DECO && !isWall(map[i + width])) hang(i % width, i / width);
            }
        }
        if (every == 0) return;
        List<float[]> spots = new ArrayList<>();
        for (int y = 0; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                float chance = random.nextFloat() * 1.5f;
                if (map[x + y * width] != Terrain.WALL || !room(map, x, y + 1)) continue;
                float free = 0;
                for (int k = 1; k < 6 && room(map, x, y + k); k++) free++;
                for (int k = 1; k < 5 && room(map, x - k, y + 1); k++) free += .6f;
                for (int k = 1; k < 5 && room(map, x + k, y + 1); k++) free += .6f;
                spots.add(new float[]{free + chance, x, y});
            }
        }
        Collections.sort(spots, (a, b) -> Float.compare(b[0], a[0]));
        for (float[] spot : spots) {
            if (!near(spot[1], spot[2], every)) hang(spot[1], spot[2]);
        }

        //light from above, where the rooms are the widest
        if (region.above == RegionLight.NOTHING) return;
        List<float[]> middles = new ArrayList<>();
        for (int y = 1; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                float chance = random.nextFloat() * .9f;
                int free = 0;
                while (free < 6 && square(map, x, y, free)) free++;
                if (free < 2) continue;
                int deep = 0;
                for (int j = -1; j <= 1; j++) {
                    for (int i = -1; i <= 1; i++) {
                        if (map[x + i + (y + j) * width] == Terrain.CHASM) deep++;
                    }
                }
                if (hung() && hides(map, x, y)) continue;
                if (deep < 4) middles.add(new float[]{Math.min(free, 3) + chance - deep * .2f, x, y, free});
            }
        }
        Collections.sort(middles, (a, b) -> Float.compare(b[0], a[0]));
        for (float[] middle : middles) {
            boolean alone = true;
            for (Lamp lamp : above) {
                float x = middle[1] + .5f - lamp.x, y = middle[2] + .5f - lamp.z;
                if (x * x + y * y < region.apart * region.apart) {
                    alone = false;
                    break;
                }
            }
            if (!alone) continue;
            boolean wide = middle[3] >= 3;
            if (hung()) {
                Lamp lamp = new Lamp(middle[1] + .5f, region.height, middle[2] + .5f, ABOVE);
                lamp.halfWidth = lamp.halfDepth = region.wide * (wide ? 1 : .8f);
                lamp.phase = random.nextFloat();
                above.add(lamp);
                continue;
            }
            Lamp lamp = new Lamp(middle[1] + .5f, 4.2f, middle[2] + .5f, ABOVE);
            lamp.halfWidth = wide ? 1.25f : .75f;
            lamp.halfDepth = wide ? 1 : .75f;
            lamp.aboveX = lamp.x + day[0] / day[1] * lamp.y;
            lamp.aboveZ = lamp.z + day[2] / day[1] * lamp.y;
            above.add(lamp);
        }
    }

    /** Whether the light from above comes from a lamp there, and not from the sky. */
    boolean hung() {
        return region.above > RegionLight.DAYLIGHT;
    }

    /** Whether a lamp there would hang in front of something. */
    private boolean hides(int[] map, int x, int y) {
        float seenAt = y + .5f - region.height * Air.UP / SIZE;
        if (seenAt < 0 || !plain(map[x + (int) seenAt * width])) return true;
        for (Lamp torch : torches) {
            if (Math.abs(torch.x - x - .5f) < 1 && Math.abs(torch.z - 1.6f - seenAt) < 1.4f) return true;
        }
        return false;
    }

    private static boolean plain(int terrain) {
        switch (terrain) {
            case Terrain.STATUE:
            case Terrain.STATUE_SP:
            case Terrain.WELL:
            case Terrain.EMPTY_WELL:
            case Terrain.PEDESTAL:
            case Terrain.ALCHEMY:
            case Terrain.REGION_DECO:
            case Terrain.REGION_DECO_ALT:
            case Terrain.ENTRANCE:
            case Terrain.ENTRANCE_SP:
            case Terrain.EXIT:
                return false;
            default:
                return true;
        }
    }

    private boolean square(int[] map, int x, int y, int around) {
        for (int j = -around; j <= around; j++) {
            for (int i = -around; i <= around; i++) {
                if (!room(map, x + i, y + j)) return false;
            }
        }
        return true;
    }

    // --- what is in the way

    /** Whether light gets from one place to the other. The first one has to be in front of walls, not in them. */
    boolean clear(float fromX, float fromY, float fromZ, float toX, float toY, float toZ) {
        float dx = toX - fromX, dy = toY - fromY, dz = toZ - fromZ;
        int x = (int) fromX, z = (int) fromZ;
        int lastX = (int) toX, lastZ = (int) toZ;
        int stepX = dx > 0 ? 1 : -1, stepZ = dz > 0 ? 1 : -1;
        float eachX = dx == 0 ? Float.MAX_VALUE : 1 / Math.abs(dx), eachZ = dz == 0 ? Float.MAX_VALUE : 1 / Math.abs(dz);
        float nextX = dx == 0 ? Float.MAX_VALUE : (dx > 0 ? x + 1 - fromX : fromX - x) * eachX;
        float nextZ = dz == 0 ? Float.MAX_VALUE : (dz > 0 ? z + 1 - fromZ : fromZ - z) * eachZ;
        float way = 0;
        for (int i = 0; i < 40; i++) {
            if (x < 0 || z < 0 || x >= width || z >= height) return false;
            byte kind = cells[x + z * width];
            if (kind != OPEN) {
                if (kind == WALL) return false;
                float end = Math.min(1, Math.min(nextX, nextZ));
                float x0 = fromX + dx * way - x, z0 = fromZ + dz * way - z, x1 = fromX + dx * end - x, z1 = fromZ + dz * end - z;
                if (kind == DOOR) {
                    if ((z0 - .5f) * (z1 - .5f) < 0) return false;
                } else if (kind == SIDE_DOOR) {
                    if ((x0 - .5f) * (x1 - .5f) < 0) return false;
                } else if (fromY + dy * (way + end) / 2 < .7f) {
                    float wx = x1 - x0, wz = z1 - z0, length = wx * wx + wz * wz;
                    float t = length == 0 ? 0 : Math.max(0, Math.min(1, ((.5f - x0) * wx + (.62f - z0) * wz) / length));
                    float ox = x0 + wx * t - .5f, oz = (z0 + wz * t - .62f) * 1.4f;
                    if (ox * ox + oz * oz < .11f) return false;
                }
            }
            if (x == lastX && z == lastZ) return true;
            if (nextX < nextZ) {
                x += stepX;
                way = nextX;
                nextX += eachX;
            } else {
                z += stepZ;
                way = nextZ;
                nextZ += eachZ;
            }
        }
        return false;
    }

    /** How many cells left and above of each are not open. */
    private int[] blocked;

    private void countBlocked() {
        int[] count = new int[(width + 1) * (height + 1)];
        for (int y = 0; y < height; y++) {
            int row = 0;
            for (int x = 0; x < width; x++) {
                if (cells[x + y * width] != OPEN) row++;
                count[x + 1 + (y + 1) * (width + 1)] = count[x + 1 + y * (width + 1)] + row;
            }
        }
        blocked = count;
    }

    /** Whether nothing at all is between these two cells. Most of the time this saves the closer look. */
    private boolean open(int x0, int y0, int x1, int y1) {
        int left = Math.min(x0, x1), right = Math.max(x0, x1) + 1, top = Math.min(y0, y1) * (width + 1), bottom = (Math.max(y0, y1) + 1) * (width + 1);
        return blocked[right + bottom] - blocked[left + bottom] - blocked[right + top] + blocked[left + top] == 0;
    }

    /**
     * How much of a lamp is seen from places in one cell. For four by four pixels at once if it is the same
     * in all of their corners.
     */
    private final class Sight {

        private static final int BLOCK = 4, UNKNOWN = 0, MIXED = 1, SAME = 2;

        final Lamp lamp;
        final float sideX, back, front;
        private final Spot corner = new Spot();
        private final int[] blocks = new int[SIZE / BLOCK * SIZE / BLOCK];
        private int cellX, cellY;

        Sight(Lamp lamp) {
            this.lamp = lamp;
            sideX = lamp.channel == ABOVE ? .12f : .11f;
            back = lamp.channel == ABOVE ? -.12f : -.06f;
            front = lamp.channel == ABOVE ? .12f : .1f;
        }

        void cell(int x, int y) {
            cellX = x;
            cellY = y;
            Arrays.fill(blocks, UNKNOWN);
        }

        float from(int column, int row, Spot spot) {
            if (open((int) spot.frontX, (int) spot.frontZ, (int) lamp.x, (int) lamp.z)) return 1;
            int block = column / BLOCK + row / BLOCK * (SIZE / BLOCK);
            if (blocks[block] == UNKNOWN) {
                int first = -1;
                blocks[block] = MIXED;
                for (int i = 0; i < 4; i++) {
                    spot(cellX, cellY, column / BLOCK * BLOCK + (i & 1) * (BLOCK - 1), row / BLOCK * BLOCK + (i >> 1) * (BLOCK - 1), corner);
                    int count = look(corner);
                    if (i == 0) first = count;
                    else if (count != first) break;
                    if (i == 3) blocks[block] = SAME + count;
                }
            }
            return (blocks[block] == MIXED ? look(spot) : blocks[block] - SAME) / 4f;
        }

        private int look(Spot spot) {
            int count = 0;
            float y = Math.min(spot.y + .02f, .85f);
            for (int i = 0; i < 4; i++) {
                if (clear(spot.frontX, y, spot.frontZ, lamp.x + (i % 2 == 0 ? -sideX : sideX), lamp.y, lamp.z + (i < 2 ? back : front))) count++;
            }
            return count;
        }
    }

    // --- the picture

    /** Only the light from everywhere, as long as there is nothing better. */
    void darken() {
        for (int i = SKY; i < picture.length; i += 4) picture[i] = (byte) 220;
    }

    /** Works out the whole picture, with the help of these threads. */
    void bake(ExecutorService helpers) {
        List<Lamp> all = new ArrayList<>(torches);
        all.addAll(above);
        bake(all, helpers);
        compose(0, 0, width, height, helpers);
    }

    private void bake(List<Lamp> lamps, ExecutorService helpers) {
        countBlocked();
        List<Future<?>> parts = new ArrayList<>();
        for (Lamp lamp : lamps) parts.add(helpers.submit(() -> bake(lamp)));
        await(parts);
    }

    private static void await(List<Future<?>> parts) {
        for (Future<?> part : parts) {
            try {
                part.get();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }
    }

    void candles(boolean[] candles) {
        this.candles = candles;
    }

    /** The light for quite another map, with lamps in other places. It isn't worked out yet. */
    FloorLight another(int[] map, int[] visuals) {
        return new FloorLight(width, height, map, visuals, relief, region, seed, every);
    }

    /** Takes over what changed, and returns the part of the picture this touched in tiles: left, top, right, bottom. */
    int[] change(int[] map, int[] visuals, ExecutorService helpers) {
        this.visuals = visuals;
        int[] area = null;
        List<Lamp> touched = new ArrayList<>();
        for (int i = 0; i < cells.length; i++) {
            byte kind = kind(map, i);
            boolean way = isWay(map[i]);
            byte glow = glow(map, i);
            if (kind == cells[i] && way == ways[i] && glow == glows[i]) continue;
            int x = i % width, y = i / width;
            area = union(area, x - 2, y - 2, x + 3, y + 3);
            ways[i] = way;
            glows[i] = glow;
            if (kind == cells[i]) continue;
            cells[i] = kind;
            for (Lamp lamp : torches) if (lamp.light != null && reaches(lamp, x, y) && !touched.contains(lamp)) touched.add(lamp);
            for (Lamp lamp : above) if (lamp.light != null && reaches(lamp, x, y) && !touched.contains(lamp)) touched.add(lamp);
        }
        if (area == null) return null;
        for (Lamp lamp : torches) {
            boolean on = wall((int) lamp.x, (int) lamp.z - 1) && !wall((int) lamp.x, (int) lamp.z);
            if (on == lamp.on) continue;
            lamp.on = on;
            if (!touched.contains(lamp)) touched.add(lamp);
        }
        bake(touched, helpers);
        for (Lamp lamp : touched) {
            area = union(area, lamp.left / SIZE - 1, lamp.top / SIZE - 1,
                    (lamp.left + lamp.width) / SIZE + 1, (lamp.top + lamp.height) / SIZE + 1);
        }
        area = union(area, area[0] - SPREAD, area[1] - SPREAD, area[2] + SPREAD, area[3] + SPREAD);
        compose(area[0], area[1], area[2], area[3], helpers);
        return area;
    }

    private static boolean reaches(Lamp lamp, int x, int y) {
        //also what is next to it: the edge of a wall is lit from the nearest place that isn't one
        return (x + 2) * SIZE > lamp.left && (y + 2) * SIZE > lamp.top && (x - 1) * SIZE < lamp.left + lamp.width && (y - 1) * SIZE < lamp.top + lamp.height;
    }

    private int[] union(int[] a, int left, int top, int right, int bottom) {
        left = Math.max(0, left);
        top = Math.max(0, top);
        right = Math.min(width, right);
        bottom = Math.min(height, bottom);
        if (a == null) return new int[]{left, top, right, bottom};
        return new int[]{Math.min(a[0], left), Math.min(a[1], top), Math.max(a[2], right), Math.max(a[3], bottom)};
    }

    private static final int GROUND = 0, FRONT = 1, EDGE = 2;

    /** What is seen at a pixel of the map, and where that is. */
    private static final class Spot {
        int kind;
        float x, y, z;
        /** The nearest place in front of it that isn't in a wall: only light that gets there counts. */
        float frontX, frontZ;
        boolean dark;
    }

    private void spot(int cellX, int cellY, int column, int row, Spot spot) {
        byte kind = at(cellX, cellY);
        spot.x = cellX + (column + .5f) / SIZE;
        spot.z = cellY + (row + .5f) / SIZE;
        spot.dark = false;
        if (kind == WALL && !wall(cellX, cellY + 1)) {
            spot.frontX = spot.x;
            spot.frontZ = cellY + 1.03f;
            if (row < RIM) {
                spot.kind = EDGE;
                spot.y = WALL_HEIGHT;
                spot.z = cellY + 1;
            } else {
                spot.kind = FRONT;
                spot.y = (SIZE - row - .5f) / (SIZE - RIM) * WALL_HEIGHT;
                spot.z = cellY + 1.03f;
            }
        } else if (kind == DOOR) {
            spot.kind = FRONT;
            spot.y = (SIZE - row - .5f) / SIZE * WALL_HEIGHT;
            //it is a little back in the wall, but that shouldn't keep light from the side away
            spot.frontX = spot.x;
            spot.z = spot.frontZ = cellY + 1.03f;
        } else if (kind == WALL) {
            spot.kind = EDGE;
            spot.y = WALL_HEIGHT;
            float nearest = Float.MAX_VALUE;
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    if (wall(cellX + i, cellY + j)) continue;
                    float x = Math.max(cellX + i + .03f, Math.min(cellX + i + .97f, spot.x));
                    float z = Math.max(cellY + j + .03f, Math.min(cellY + j + .97f, spot.z));
                    float away = (x - spot.x) * (x - spot.x) + (z - spot.z) * (z - spot.z);
                    if (away < nearest) {
                        nearest = away;
                        spot.frontX = x;
                        spot.frontZ = z;
                    }
                }
            }
            spot.dark = nearest == Float.MAX_VALUE;
        } else if (row >= BEHIND_WALL && wall(cellX, cellY + 1)) {
            spot.kind = EDGE;
            spot.y = WALL_HEIGHT;
            spot.frontX = spot.x;
            spot.frontZ = cellY + (BEHIND_WALL - .5f) / SIZE;
        } else {
            spot.kind = GROUND;
            spot.y = 0;
            spot.frontX = spot.x;
            spot.frontZ = spot.z;
        }
    }

    /** Works out the light of one lamp. */
    private void bake(Lamp lamp) {
        float reach = lamp.channel == ABOVE ? hung() ? 4.6f : 3 : region.reach;
        int left = Math.max(0, (int) Math.floor(lamp.x - reach)), top = Math.max(0, (int) Math.floor(lamp.z - reach));
        int right = Math.min(width, (int) Math.ceil(lamp.x + reach)), bottom = Math.min(height, (int) Math.ceil(lamp.z + reach + 1));
        int w = (right - left) * SIZE, h = (bottom - top) * SIZE;
        short[] light = new short[w * h];
        Spot spot = new Spot();
        Sight sight = new Sight(lamp);
        for (int cellY = top; cellY < bottom; cellY++) {
            for (int cellX = left; cellX < right; cellX++) {
                if (rock(cellX, cellY)) continue;
                sight.cell(cellX, cellY);
                for (int row = 0; row < SIZE; row++) {
                    int to = ((cellY - top) * SIZE + row) * w + (cellX - left) * SIZE;
                    for (int column = 0; column < SIZE; column++) {
                        spot(cellX, cellY, column, row, spot);
                        if (spot.dark) continue;
                        float bumpX = 0, bumpY = 0;
                        if (spot.kind != EDGE && relief != null) {
                            bumpX = relief.x(visuals[cellX + cellY * width], column, row);
                            bumpY = relief.y(visuals[cellX + cellY * width], column, row);
                        }
                        float value = lamp.channel == ABOVE ? hung() ? fromHung(lamp, spot, bumpX, bumpY, sight, column, row) : fromGrate(lamp, spot, bumpX, bumpY) : fromTorch(lamp, spot, bumpX, bumpY, sight, column, row);
                        if (value > 0) light[to + column] = (short) Math.min(32767, value * 16384);
                    }
                }
            }
        }
        lamp.left = left * SIZE;
        lamp.top = top * SIZE;
        lamp.width = w;
        lamp.height = h;
        lamp.light = light;
        lamp.tiles = average(lamp);
    }

    /** How directly the light of a lamp in that direction falls on a surface with these scratches, 0 or less if it doesn't. */
    private static float facing(Spot spot, float dx, float dy, float dz, float bumpX, float bumpY) {
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz), facing;
        if (spot.kind == GROUND) {
            facing = (dx * bumpX + dy + dz * bumpY) / (length * (float) Math.sqrt(1 + bumpX * bumpX + bumpY * bumpY));
        } else if (spot.kind == FRONT) {
            if (dz < -.02f * length) return 0;
            facing = (dx * bumpX - dy * bumpY + dz) / (length * (float) Math.sqrt(1 + bumpX * bumpX + bumpY * bumpY));
        } else {
            facing = dy / length;
        }
        return spot.kind == EDGE ? facing * .55f : (facing + .22f) / 1.22f;
    }

    private float fromTorch(Lamp lamp, Spot spot, float bumpX, float bumpY, Sight sight, int column, int row) {
        float dx = lamp.x - spot.x, dz = lamp.z - spot.z;
        float dy = (spot.kind == EDGE ? WALL_HEIGHT + .35f : lamp.y) - spot.y;
        float far = dx * dx + dy * dy + dz * dz, max = region.reach * region.reach;
        if (far >= max) return 0;
        float fade = 1 - far / max;
        fade = fade * fade / (1 + far * .55f);
        float facing = facing(spot, dx, dy, dz, bumpX, bumpY);
        if (facing <= 0) return 0;
        return fade * facing * sight.from(column, row, spot);
    }

    static float smooth(float from, float to, float x) {
        x = Math.max(0, Math.min(1, (x - from) / (to - from)));
        return x * x * (3 - 2 * x);
    }

    /** How much light comes through a grate that far from the middle of it: it fades out to the sides. */
    static float pool(Lamp lamp, float x, float z) {
        return (1 - smooth(lamp.halfWidth - .6f, lamp.halfWidth + .5f, Math.abs(x)))
                * (1 - smooth(lamp.halfDepth - .6f, lamp.halfDepth + .5f, Math.abs(z)));
    }

    /** 1 below a bar of the grate, 0 between them. There are two for each tile. */
    static float bar(float x) {
        x = x * 2 + 100;
        return 1 - smooth(.05f, .3f, Math.abs(x - (int) x - .5f));
    }

    /** The light of a lamp above the ground, that far from the place below it: a circle, with an edge that isn't sharp. */
    private float hung(Lamp lamp, float x, float z) {
        float away = (float) Math.sqrt(x * x + z * z), wide = lamp.halfWidth;
        if (region.above == RegionLight.WORMS) return .8f * (1 - smooth(0, wide + .7f, away));
        float light = 1 - smooth(wide - .75f, wide + .2f, away);
        //dwarves cut patterns into their stones
        if (region.above == RegionLight.STONE && light > 0) {
            float ring = 1 - smooth(.05f, .16f, Math.abs(away - wide * .62f));
            float rays = smooth(wide * .62f, wide * .75f, away);
            if (rays > 0) rays *= smooth(.55f, .9f, (float) Math.cos(Math.atan2(z, x) * 8));
            light *= .86f + .34f * Math.max(ring, rays);
        }
        return light;
    }

    private float fromHung(Lamp lamp, Spot spot, float bumpX, float bumpY, Sight sight, int column, int row) {
        float dx = lamp.x - spot.x, dy = lamp.y - spot.y, dz = lamp.z - spot.z;
        float facing = facing(spot, dx, dy, dz, bumpX * .5f, bumpY * .5f);
        if (facing <= 0) return 0;
        //where it would reach the ground
        float on = spot.kind == EDGE ? 1 : lamp.y / dy;
        float away = (float) Math.sqrt(dx * dx + dz * dz);
        float light = hung(lamp, dx * on, dz * on) + .17f * (float) Math.exp(-.9 * Math.max(0, away - lamp.halfWidth * .6f)) - .012f;
        if (light <= 0) return 0;
        return light * facing * sight.from(column, row, spot);
    }

    private float fromGrate(Lamp lamp, Spot spot, float bumpX, float bumpY) {
        //this light is too soft to show every scratch in the stone
        bumpX *= .35f;
        bumpY *= .35f;
        float facing = spot.kind == FRONT ? day[0] * bumpX - day[1] * bumpY + day[2] : day[0] * bumpX + day[1] + day[2] * bumpY;
        facing /= (float) Math.sqrt(1 + bumpX * bumpX + bumpY * bumpY);
        if (facing <= 0) return 0;
        float x = spot.x + day[0] / day[1] * (lamp.y - spot.y) - lamp.aboveX;
        float z = spot.z + day[2] / day[1] * (lamp.y - spot.y) - lamp.aboveZ;
        float light = pool(lamp, x, z);
        if (light > 0) {
            light *= (1 - .4f * bar(x)) * (1 - .4f * bar(z));
            float up = WALL_HEIGHT - spot.y;
            if (up > .01f && !clear(spot.frontX, spot.y, spot.frontZ, spot.frontX + day[0] / day[1] * up, WALL_HEIGHT, spot.frontZ + day[2] / day[1] * up)) light = 0;
        }
        x = Math.max(0, Math.abs(x) - lamp.halfWidth);
        z = Math.max(0, Math.abs(z) - lamp.halfDepth);
        float spill = .1f * (float) Math.exp(-1.6 * Math.sqrt(x * x + z * z)) - .008f;
        if (spill > 0 && clear(spot.frontX, .5f, spot.frontZ, lamp.x, .9f, lamp.z)) light += spill;
        return light * facing;
    }

    /** Adds up the lamps and all the soft light, in this part of the map. */
    private void compose(int left, int top, int right, int bottom, ExecutorService helpers) {
        //lit places light up what is around them, but not through walls
        average(left, top, right, bottom);
        float[][] soft = new float[3][];
        for (int i = 0; i < 3; i++) soft[i] = soften(averages[i]);

        //in strips, because all of it at once would need a lot of memory
        List<Future<?>> parts = new ArrayList<>();
        for (int y = top; y < bottom; y += STRIP) {
            int from = y, to = Math.min(bottom, y + STRIP);
            parts.add(helpers.submit(() -> compose(left, right, from, to, soft)));
        }
        await(parts);
    }

    private static final int STRIP = 6;

    /** What all lamps give to this strip, for each kind of light. */
    private float[][] sum(int left, int top, int right, int bottom) {
        int w = (right - left) * SIZE, h = (bottom - top) * SIZE;
        float[][] sum = new float[3][w * h];
        for (int k = 0; k < 2; k++) {
            for (Lamp lamp : k == 0 ? torches : above) {
                if (lamp.light == null || !lamp.on) continue;
                int x0 = Math.max(lamp.left, left * SIZE), x1 = Math.min(lamp.left + lamp.width, right * SIZE);
                int y0 = Math.max(lamp.top, top * SIZE), y1 = Math.min(lamp.top + lamp.height, bottom * SIZE);
                float[] to = sum[lamp.channel];
                for (int y = y0; y < y1; y++) {
                    int from = (y - lamp.top) * lamp.width + x0 - lamp.left, at = (y - top * SIZE) * w + x0 - left * SIZE;
                    for (int x = x0; x < x1; x++) to[at++] += lamp.light[from++] / 16384f;
                }
            }
        }
        return sum;
    }

    private void compose(int left, int right, int top, int bottom, float[][] soft) {
        float[][] sum = sum(left, top, right, bottom);
        int w = (right - left) * SIZE;
        Spot spot = new Spot();
        float[] nearby = new float[3];
        boolean[] isSoft = new boolean[3];
        for (int cellY = top; cellY < bottom; cellY++) {
            for (int cellX = left; cellX < right; cellX++) {
                if (rock(cellX, cellY)) {
                    for (int row = 0; row < SIZE; row++) {
                        int to = ((cellY * SIZE + row) * width * SIZE + cellX * SIZE) * 4;
                        Arrays.fill(picture, to, to + SIZE * 4, (byte) 0);
                    }
                    continue;
                }
                boolean open = cellX > 0 && cellY > 0 && cellX < width - 1 && cellY < height - 1 && open(cellX - 1, cellY - 1, cellX + 1, cellY + 1);
                for (int i = 0; i < 3; i++) isSoft[i] = any(soft[i], cellX, cellY);
                for (int row = 0; row < SIZE; row++) {
                    int from = ((cellY - top) * SIZE + row) * w + (cellX - left) * SIZE;
                    int to = ((cellY * SIZE + row) * width * SIZE + cellX * SIZE) * 4;
                    for (int column = 0; column < SIZE; column++, from++, to += 4) {
                        spot(cellX, cellY, column, row, spot);
                        if (spot.dark) {
                            picture[to] = picture[to + 1] = picture[to + 2] = picture[to + 3] = 0;
                            continue;
                        }
                        float corner = open ? 1 : corners(cellX, cellY, spot);
                        for (int i = 0; i < 3; i++) nearby[i] = isSoft[i] ? soft(soft[i], spot.frontX, spot.frontZ) : 0;
                        float way = way(cellX, cellY, column, row);
                        float back = region.bounce * 1.5f * corner * (spot.kind == EDGE ? .35f : 1);
                        for (int i = 0; i < 3; i++) picture[to + i] = root(sum[i][from] + nearby[i] * back + (i == TORCH_A ? way : 0));
                        picture[to + SKY] = root(corner * (spot.kind == FRONT ? .72f : 1));
                    }
                }
            }
        }
    }

    /** Doors and stairs glow a little, fading out to the sides. Doors reach up into the tile above them. */
    private float way(int cellX, int cellY, int column, int row) {
        float x = Math.abs((column + .5f) / SIZE - .5f), y = (row + .5f) / SIZE;
        boolean here = ways[cellX + cellY * width];
        if (!here) {
            if (cellY + 1 >= height || !ways[cellX + (cellY + 1) * width]) return 0;
            cellY++;
            y -= 1;
        }
        byte kind = at(cellX, cellY);
        if (kind == DOOR) return here || row >= BEHIND_WALL ? .11f * (1 - smooth(.32f, .5f, x)) : 0;
        if (kind == SIDE_DOOR) return .13f * (1 - smooth(.1f, .55f, (float) Math.sqrt(x * x * 1.3f + (y - .2f) * (y - .2f) * .6f)));
        return here ? .11f * (1 - smooth(.25f, .5f, Math.max(x, Math.abs(y - .5f)))) : 0;
    }

    private static byte root(float light) {
        return (byte) Math.min(255, Math.round(Math.sqrt(light) * 255));
    }

    /** The light that comes from a tile itself. */
    private static float own(byte glow, int channel) {
        switch (glow) {
            case LAVA:
                return channel == TORCH_A ? .95f : 0;
            case CANDLE:
                return channel == TORCH_A ? .42f : 0;
            case CRYSTAL:
                return channel == TORCH_B ? .38f : 0;
            case CRACK:
                return channel == ABOVE ? .62f : 0;
            default:
                return 0;
        }
    }

    /** Whether there is any soft light that reaches this tile. */
    private boolean any(float[] tiles, int cellX, int cellY) {
        for (int y = Math.max(0, cellY - 2); y <= Math.min(height - 1, cellY + 2); y++) {
            for (int x = Math.max(0, cellX - 2); x <= Math.min(width - 1, cellX + 2); x++) if (tiles[x + y * width] > 0) return true;
        }
        return false;
    }

    /** Takes over the average light of the tiles in this part of the map. */
    private void average(int left, int top, int right, int bottom) {
        for (int i = 0; i < 3; i++) {
            for (int y = top; y < bottom; y++) {
                for (int x = left; x < right; x++) averages[i][x + y * width] = own(glows[x + y * width], i);
            }
        }
        for (int k = 0; k < 2; k++) {
            for (Lamp lamp : k == 0 ? torches : above) {
                if (lamp.light == null || !lamp.on) continue;
                int x0 = lamp.left / SIZE, y0 = lamp.top / SIZE, across = lamp.width / SIZE;
                for (int y = Math.max(top, y0); y < Math.min(bottom, y0 + lamp.height / SIZE); y++) {
                    for (int x = Math.max(left, x0); x < Math.min(right, x0 + across); x++) {
                        averages[lamp.channel][x + y * width] += lamp.tiles[x - x0 + (y - y0) * across];
                    }
                }
            }
        }
    }

    /** The average light one lamp gives to each tile around it. */
    private float[] average(Lamp lamp) {
        int across = lamp.width / SIZE, down = lamp.height / SIZE;
        float[] tiles = new float[across * down];
        for (int y = 0; y < down; y++) {
            for (int x = 0; x < across; x++) {
                if (wall(x + lamp.left / SIZE, y + lamp.top / SIZE)) continue;
                int total = 0;
                for (int j = 0; j < SIZE; j += 2) {
                    int at = (y * SIZE + j) * lamp.width + x * SIZE + (j / 2 & 1);
                    for (int i = 0; i < SIZE; i += 2) total += lamp.light[at + i];
                }
                tiles[x + y * across] = total / (16384f * SIZE * SIZE / 4);
            }
        }
        return tiles;
    }

    /** How many tiles away {@link #soften} and what reads it can still make a difference. */
    private static final int SPREAD = 4;

    /** The light of each tile, spread to the ones next to it. */
    private float[] soften(float[] tiles) {
        for (int i = 0; i < 2; i++) {
            float[] next = new float[tiles.length];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    byte here = at(x, y);
                    if (here == WALL) continue;
                    float total = tiles[x + y * width] * 2;
                    int count = 2;
                    if (here != DOOR && here != SIDE_DOOR) {
                        for (int k = 0; k < 4; k++) {
                            int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                            if (nx < 0 || ny < 0 || nx >= width || ny >= height) continue;
                            byte there = at(nx, ny);
                            count++;
                            if (there != WALL && there != DOOR && there != SIDE_DOOR) total += tiles[nx + ny * width];
                        }
                    }
                    next[x + y * width] = total / count;
                }
            }
            tiles = next;
        }
        return tiles;
    }

    /** The soft light at one place, without steps between the tiles. */
    private float soft(float[] tiles, float x, float z) {
        int cellX = Math.max(0, Math.min(width - 1, (int) x)), cellZ = Math.max(0, Math.min(height - 1, (int) z));
        float own = tiles[cellX + cellZ * width];
        float inX = x - cellX - .5f, inZ = z - cellZ - .5f;
        int toX = cellX + (inX < 0 ? -1 : 1), toZ = cellZ + (inZ < 0 ? -1 : 1);
        inX = Math.abs(inX);
        inZ = Math.abs(inZ);
        boolean side = !wall(toX, cellZ), above = !wall(cellX, toZ);
        float a = side ? tiles[toX + cellZ * width] : own;
        float b = above ? tiles[cellX + toZ * width] : own;
        float c = side && above && !wall(toX, toZ) ? tiles[toX + toZ * width] : (a + b) / 2;
        return (own * (1 - inX) + a * inX) * (1 - inZ) + (b * (1 - inX) + c * inX) * inZ;
    }

    /** How open a place is: corners, and the ground along walls, get less of the light from everywhere. */
    private float corners(int cellX, int cellY, Spot spot) {
        if (spot.kind == EDGE) return .5f;
        float open = 1;
        if (spot.kind == GROUND) {
            for (int j = -1; j <= 1; j++) {
                for (int i = -1; i <= 1; i++) {
                    byte kind = at(cellX + i, cellY + j);
                    if (kind == LOW) {
                        float x = spot.x - cellX - i - .5f, z = (spot.z - cellY - j - .62f) * 1.4f;
                        open *= 1 - .45f * (float) Math.exp(-3.5f * Math.max(0, Math.sqrt(x * x + z * z) - .3f));
                    } else if (kind == WALL || (kind == DOOR && i == 0 && j == -1)) {
                        float x = Math.max(0, Math.max(cellX + i - spot.x, spot.x - cellX - i - 1));
                        float z = Math.max(0, Math.max(cellY + j - spot.z, spot.z - cellY - j - 1));
                        //the other side of the wall is further away than its upper edge
                        if (j == 1) z = Math.max(0, z - .3f);
                        open *= 1 - (i != 0 && j != 0 ? .25f : .5f) * (float) Math.exp(-3.4f * Math.sqrt(x * x + z * z));
                    }
                }
            }
        } else {
            open *= 1 - .5f * (float) Math.exp(-3.4f * spot.y);
            if (wall(cellX - 1, cellY + 1)) open *= 1 - .5f * (float) Math.exp(-3.4f * (spot.x - cellX));
            if (wall(cellX + 1, cellY + 1)) open *= 1 - .5f * (float) Math.exp(-3.4f * (cellX + 1 - spot.x));
        }
        return .12f + .88f * open * open;
    }

    // --- whoever stands somewhere

    /** One kind of light on the ground around a place, 0 to 1. */
    float light(float x, float z, int channel) {
        float total = 0;
        int count = 0;
        for (int j = -1; j <= 1; j++) {
            for (int i = -1; i <= 1; i++) {
                int px = (int) (x * SIZE) + i * 4, py = (int) (z * SIZE) + j * 3;
                if (px < 0 || py < 0 || px >= width * SIZE || py >= height * SIZE) continue;
                if (at(px / SIZE, py / SIZE) == WALL) continue;
                float root = (picture[(px + py * width * SIZE) * 4 + channel] & 0xFF) / 255f;
                total += root * root;
                count++;
            }
        }
        return count == 0 ? 0 : total / count;
    }

    /** Finds the strongest lamps that shine there, and how many of {@code rays} it needed. */
    int rays(float x, float y, float z, Ray[] rays) {
        int count = 0;
        for (int k = 0; k < 2; k++) {
            List<Lamp> lamps = k == 0 ? torches : above;
            for (int n = 0; n < lamps.size(); n++) {
                Lamp lamp = lamps.get(n);
                if (!lamp.on) continue;
                float dx = lamp.x - x, dz = lamp.z - z, light;
                float dirX, dirY, dirZ, ground = 1;
                if (lamp.channel == ABOVE) {
                    light = hung() ? hung(lamp, dx, dz) : pool(lamp, dx, dz);
                    if (light < .02f || (hung() && !clear(x, y, z, lamp.x, lamp.y, lamp.z))) continue;
                    float dy = lamp.y - y, length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                    dirX = hung() ? dx / length : day[0];
                    dirY = hung() ? dy / length : day[1];
                    dirZ = hung() ? dz / length : day[2];
                } else {
                    float dy = lamp.y - y, far = dx * dx + dy * dy + dz * dz, max = region.reach * region.reach;
                    if (far >= max) continue;
                    light = 1 - far / max;
                    light = light * light / (1 + far * .55f);
                    if (light < .02f || !clear(x, y, z, lamp.x, lamp.y, lamp.z)) continue;
                    float length = Math.max(.01f, (float) Math.sqrt(far));
                    dirX = dx / length;
                    dirY = dy / length;
                    dirZ = dz / length;
                    ground = light * (lamp.y / (float) Math.sqrt(dx * dx + lamp.y * lamp.y + dz * dz) + .22f) / 1.22f;
                }
                int at = count;
                while (at > 0 && rays[at - 1].light < light) at--;
                if (at >= rays.length) continue;
                Ray ray = rays[Math.min(count, rays.length - 1)];
                for (int i = Math.min(count, rays.length - 1); i > at; i--) rays[i] = rays[i - 1];
                rays[at] = ray;
                ray.lamp = lamp;
                ray.x = dirX;
                ray.y = dirY;
                ray.z = dirZ;
                ray.light = light;
                ray.ground = ground;
                count = Math.min(rays.length, count + 1);
            }
        }
        return count;
    }

    /** For the graphics chip: what each tile is. */
    byte[] kinds() {
        byte[] kinds = new byte[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                byte kind = at(x, y);
                kinds[x + y * width] = (byte) (kind == WALL ? (wall(x, y + 1) ? 255 : 128) : kind == DOOR ? 128 : 0);
            }
        }
        return kinds;
    }

    /** Which part of its swing the nearest lamp is in, for each tile. */
    byte[] phases() {
        byte[] phases = new byte[width * height];
        for (int i = 0; i < phases.length; i++) {
            float nearest = Float.MAX_VALUE;
            for (Lamp lamp : above) {
                float dx = lamp.x - i % width - .5f, dz = lamp.z - i / width - .5f, away = dx * dx + dz * dz;
                if (away >= nearest) continue;
                nearest = away;
                phases[i] = (byte) Math.round(lamp.phase * 255);
            }
        }
        return phases;
    }

    @Override
    public String toString() {
        return width + "x" + height + ", " + torches.size() + " torches, " + above.size() + " above, " + Arrays.hashCode(picture);
    }
}
