package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.Room;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.connection.ConnectionRoom;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.secret.SecretGardenRoom;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.special.GardenRoom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Where the lights of a floor go. Each room gets one arrangement: what shines from above is in the middle of it,
 * or on the one thing that stands there, and torches hang as far to the left of that as to the right. Some
 * small rooms have only one of the two. Everything else, like tunnels and caves, gets torches wherever there is a gap.
 * <p>
 * Nothing here may depend on what the hero doesn't know: a door that is still secret counts like any other door,
 * and the distance between two torches is by chance, so it doesn't mean anything if there is none at some place.
 */
final class Places {

    /** The column and the row of the wall it hangs on, and if it is one of the first kind of lamps. The column can be between two tiles. */
    static final class Torch {
        final float x;
        final int y;
        final boolean first;

        Torch(float x, int y, boolean first) {
            this.x = x;
            this.y = y;
            this.first = first;
        }
    }

    /** The middle of the light on the ground, in tiles, and half the size of it. */
    static final class Above {
        final float x, z, halfWidth, halfDepth;

        Above(float x, float z, float halfWidth, float halfDepth) {
            this.x = x;
            this.z = z;
            this.halfWidth = halfWidth;
            this.halfDepth = halfDepth;
        }
    }

    final List<Torch> torches = new ArrayList<>();
    final List<Above> above = new ArrayList<>();

    /** Rooms up to this size are small, and room for one more light in a row is every so many tiles. */
    private static final int SMALL = 36;
    private static final float ROW = 6.5f;

    private final int[] map;
    private final int width, height;
    private final RegionLight region;
    private final long seed;
    private final float every;
    /** Where no more torches should go, because the room is finished. */
    private final boolean[] done;

    /**
     * @param rooms the floor of each room: left, top, and the first column and row after it. Null if nobody knows
     * @param every how far apart torches are at least, or 0 if the floor is meant to be dark
     */
    Places(int[] map, int width, int height, int[][] rooms, RegionLight region, long seed, float every) {
        this.map = map;
        this.width = width;
        this.height = height;
        this.region = region;
        this.seed = seed;
        this.every = every;
        done = new boolean[map.length];
        //niches with torches in them are there even if the floor is dark
        if (region.niches) {
            for (int i = 0; i < map.length - width; i++) {
                if (map[i] == Terrain.WALL_DECO && !FloorLight.isWall(map[i + width])) torch(i % width, i / width);
            }
        }
        if (every == 0) return;
        for (int[] room : rooms == null ? find() : rooms) arrange(room);
        fill();
    }

    // --- rooms

    /** The rooms of a level that remembers them, always in the same order. Gardens have a light of their own. */
    static int[][] of(Level level) {
        if (!(level instanceof RegularLevel)) return null;
        List<int[]> rooms = new ArrayList<>();
        for (Room room : ((RegularLevel) level).rooms()) {
            if (room instanceof ConnectionRoom || room instanceof GardenRoom || room instanceof SecretGardenRoom) continue;
            rooms.add(new int[]{room.left + 1, room.top + 1, room.right, room.bottom});
        }
        Collections.sort(rooms, (a, b) -> a[1] != b[1] ? Integer.compare(a[1], b[1]) : Integer.compare(a[0], b[0]));
        return rooms.toArray(new int[0][]);
    }

    /** Everything that is at least three tiles wide and hangs together is a room. */
    private int[][] find() {
        List<int[]> rooms = new ArrayList<>();
        boolean[] seen = new boolean[map.length];
        int[] next = new int[map.length];
        for (int start = 0; start < map.length; start++) {
            if (seen[start] || !free(start % width, start / width, 1)) continue;
            int from = 0, to = 0;
            int[] room = {width, height, 0, 0};
            next[to++] = start;
            seen[start] = true;
            while (from < to) {
                int cell = next[from++], x = cell % width, y = cell / width;
                room[0] = Math.min(room[0], x - 1);
                room[1] = Math.min(room[1], y - 1);
                room[2] = Math.max(room[2], x + 2);
                room[3] = Math.max(room[3], y + 2);
                for (int way = 0; way < 4; way++) {
                    int toX = x + (way == 0 ? 1 : way == 1 ? -1 : 0), toY = y + (way == 2 ? 1 : way == 3 ? -1 : 0);
                    if (!free(toX, toY, 1) || seen[toX + toY * width]) continue;
                    seen[toX + toY * width] = true;
                    next[to++] = toX + toY * width;
                }
            }
            rooms.add(room);
        }
        return rooms.toArray(new int[0][]);
    }

    /** Neither wall nor any kind of door, so that finding a secret door doesn't move the lights. */
    private boolean room(int x, int y) {
        if (x < 0 || y < 0 || x >= width || y >= height) return false;
        int terrain = map[x + y * width];
        return !FloorLight.isWall(terrain) && !FloorLight.isDoor(terrain);
    }

    private boolean free(int x, int y, int around) {
        for (int j = -around; j <= around; j++) {
            for (int i = -around; i <= around; i++) {
                if (!room(x + i, y + j)) return false;
            }
        }
        return true;
    }

    // --- one arrangement for each room

    private void arrange(int[] room) {
        int left = room[0], top = room[1], wide = room[2] - left, deep = room[3] - top;
        if (Math.min(wide, deep) < 3) return;
        Random random = new Random(seed * 31 + left * 7919L + top * 104729L);
        int floor = 0, same = 0, marks = 0, mark = 0;
        for (int y = top; y < room[3]; y++) {
            for (int x = left; x < room[2]; x++) {
                if (room(x, y) == room(left + room[2] - 1 - x, y)) same++;
                if (!room(x, y)) continue;
                floor++;
                if (!isMark(map[x + y * width])) continue;
                marks++;
                mark = x + y * width;
            }
        }
        //walls in the room are fine if they are the same on both sides
        boolean mirrored = same >= wide * deep * .94f, regular = floor >= wide * deep * .8f || mirrored, small = wide * deep <= SMALL;
        int there = 0;
        for (Torch torch : torches) if (torch.y == top - 1 && torch.x >= left && torch.x < room[2]) there++;

        int before = above.size(), hung = torches.size();
        boolean may = region.above != RegionLight.NOTHING && Math.min(wide, deep) >= 4;
        if (may && (!small || marks == 1 || there == 0 && random.nextFloat() < .65f)) {
            if (marks == 1) onto(mark, room);
            //the large halls with walls in them, where bosses are
            if (above.size() == before && mirrored && floor < wide * deep * .8f && wide * deep > 300) widest(room, true);
            if (above.size() == before && regular) rows(room);
            if (above.size() == before && regular) sides(room);
            if (above.size() == before && !regular) widest(room, false);
        }
        boolean lit = above.size() > before;
        if (regular && there == 0 && !(small && lit && random.nextFloat() < .3f)) pair(left, top, wide, wide / ROW >= 2 && lit, random);
        boolean dark = !lit && torches.size() == hung && there == 0;
        if (dark && may && regular) widest(room, false);
        //without torches at the usual places, any other place is better than none
        if (!regular || there == 0 && torches.size() == hung && !(small && lit)) return;
        for (int y = Math.max(0, top - 1); y < room[3]; y++) {
            for (int x = left; x < room[2]; x++) done[x + y * width] = true;
        }
    }

    /** What a light can be meant for, if there is only one of it. */
    private static boolean isMark(int terrain) {
        switch (terrain) {
            case Terrain.STATUE:
            case Terrain.STATUE_SP:
            case Terrain.WELL:
            case Terrain.EMPTY_WELL:
            case Terrain.PEDESTAL:
            case Terrain.ALCHEMY:
            case Terrain.ENTRANCE:
            case Terrain.ENTRANCE_SP:
            case Terrain.EXIT:
                return true;
            default:
                return false;
        }
    }

    /** A light on that one thing. If it is far from the middle of the room, there is another one across from it, so that no half is dark. */
    private void onto(int mark, int[] room) {
        float x = mark % width + .5f, z = mark / width + .5f;
        if (!free(mark % width, mark / width, 1) || hides(x, z)) return;
        float wide = Math.min(room[2] - room[0], 8.9f), deep = Math.min(room[3] - room[1], 8.9f);
        shine(x, z, wide, deep);
        float acrossX = room[0] + room[2] - x, acrossZ = room[1] + room[3] - z;
        for (int i = 0; i < 5; i++) {
            float moved = acrossZ + (i + 1) / 2 * (i % 2 == 0 ? 1 : -1);
            if (!apart(above.size() - 1, acrossX, moved) || !fits(acrossX, moved)) continue;
            shine(acrossX, moved, wide, deep);
            return;
        }
    }

    /** One light in the middle, or several at the same distance if the room is large. If one of them doesn't fit, neither does the one across from it. */
    private void rows(int[] room) {
        int wide = room[2] - room[0], deep = room[3] - room[1];
        int columns = Math.max(1, (int) (wide / ROW)), rows = Math.max(1, (int) (deep / ROW));
        float eachX = wide / (float) columns, eachZ = deep / (float) rows;
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                float x = room[0] + (column + .5f) * eachX, z = room[1] + (row + .5f) * eachZ;
                float acrossX = room[0] + room[2] - x, acrossZ = room[1] + room[3] - z;
                if (fits(x, z) && fits(acrossX, z) && fits(x, acrossZ) && fits(acrossX, acrossZ)) shine(x, z, eachX, eachZ);
                //it has to stay in the middle, but not at the same height
                else if (columns == 1 && rows == 1) {
                    for (int i = 0; i < 4; i++) {
                        float moved = z + (i / 2 + 1) * (i % 2 == 0 ? 1 : -1);
                        if (moved < room[1] + 1.5f || moved > room[3] - 1.5f || !fits(x, moved)) continue;
                        shine(x, moved, eachX, eachZ);
                        return;
                    }
                }
            }
        }
    }

    /** If something is in the middle, there is a light to the left and one to the right of it, or behind and in front of it. */
    private void sides(int[] room) {
        float middleX = (room[0] + room[2]) / 2f, middleZ = (room[1] + room[3]) / 2f, best = 0, bestX = 0, bestZ = 0;
        //where two narrow ways cross
        if (fits(middleX, middleZ, .99f)) {
            shine(middleX, middleZ, 5, 5);
            return;
        }
        for (int way = 0; way < 2; way++) {
            for (float far = 2.5f; far <= (way == 0 ? middleX - room[0] : middleZ - room[1]) - 1; far += .5f) {
                float x = way == 0 ? far : 0, z = way == 0 ? 0 : far;
                //the way around can be narrow
                if (!fits(middleX - x, middleZ - z, .99f) || !fits(middleX + x, middleZ + z, .99f)) continue;
                float good = Math.min(wall((int) (middleX + x), (int) (middleZ + z)), wall((int) (middleX - x - .1f), (int) (middleZ - z - .1f)));
                if (good <= best) continue;
                best = good;
                bestX = x;
                bestZ = z;
            }
        }
        if (best == 0) return;
        shine(middleX - bestX, middleZ - bestZ, best * 2 + 1, best * 2 + 1);
        shine(middleX + bestX, middleZ + bestZ, best * 2 + 1, best * 2 + 1);
    }

    /**
     * Rooms without a shape have no middle: there it is where the walls are the furthest away. If both sides of
     * the room are the same, so are the lights.
     */
    private void widest(int[] room, boolean mirrored) {
        int most = Math.max(1, Math.round((room[2] - room[0]) * (room[3] - room[1]) / 110f)), first = above.size();
        for (int n = 0; n < most; n++) {
            float best = 0, bestX = 0, bestZ = 0, far = 0;
            for (int y = room[1]; y < room[3]; y++) {
                for (int x = room[0]; x < room[2]; x++) {
                    if (!room(x, y)) continue;
                    float wall = wall(x, y);
                    if (wall < 2) continue;
                    float dx = x + .5f - (room[0] + room[2]) / 2f, dz = y + .5f - (room[1] + room[3]) / 2f;
                    float good = Math.min(wall, 5) - .12f * (float) Math.sqrt(dx * dx + dz * dz);
                    if (good <= best || !apart(first, x + .5f, y + .5f) || !fits(x + .5f, y + .5f)) continue;
                    if (mirrored && dx != 0 && (Math.abs(dx) < 3.5f || !fits(x + .5f - dx * 2, y + .5f))) continue;
                    best = good;
                    bestX = x + .5f;
                    bestZ = y + .5f;
                    far = wall;
                }
            }
            if (best == 0) return;
            shine(bestX, bestZ, far * 2, far * 2);
            float across = room[0] + room[2] - bestX;
            if (!mirrored || across == bestX) continue;
            shine(across, bestZ, far * 2, far * 2);
            n++;
        }
    }

    private boolean apart(int first, float x, float z) {
        for (int i = first; i < above.size(); i++) {
            float dx = above.get(i).x - x, dz = above.get(i).z - z;
            if (dx * dx + dz * dz < 49) return false;
        }
        return true;
    }

    /** How far away the nearest wall is, from the middle of a tile to the middle of a tile. */
    private float wall(int x, int y) {
        int near = 49;
        for (int j = -6; j <= 6; j++) {
            for (int i = -6; i <= 6; i++) {
                if (i * i + j * j < near && !room(x + i, y + j)) near = i * i + j * j;
            }
        }
        return (float) Math.sqrt(near);
    }

    /** Whether light can fall there: on the ground, and not on a wall or the edge of a chasm. The middle can be between two tiles. */
    private boolean fits(float x, float z) {
        return fits(x, z, 1.49f);
    }

    private boolean fits(float x, float z, float half) {
        int cells = 0, chasm = 0;
        for (int j = (int) (z - half); j <= (int) (z + half); j++) {
            for (int i = (int) (x - half); i <= (int) (x + half); i++) {
                if (!room(i, j)) return false;
                cells++;
                if (map[i + j * width] == Terrain.CHASM) chasm++;
            }
        }
        //all of it may fall into a chasm, but not half of it
        return (chasm < cells * .4f || chasm == cells) && !hides(x, z);
    }

    /** Whether a lamp above that place, or its chain, would be in front of something that matters, or of a torch. */
    private boolean hides(float x, float z) {
        if (region.above <= RegionLight.DAYLIGHT) return false;
        float seenAt = z - region.height * Air.UP / FloorLight.SIZE;
        if (seenAt < 1) return true;
        for (int column = (int) (x - .1f); column <= (int) (x + .1f); column++) {
            for (int up = 0; up < (region.above == RegionLight.LANTERN ? 2 : 1); up++) {
                int terrain = map[column + ((int) seenAt - up) * width];
                if (isMark(terrain) || terrain == Terrain.REGION_DECO || terrain == Terrain.REGION_DECO_ALT) return true;
            }
        }
        for (Torch torch : torches) {
            if (Math.abs(torch.x + .5f - x) < 1 && Math.abs(torch.y - .26f - seenAt) < 1.4f) return true;
        }
        return false;
    }

    /** As much light as fits into this part of a room. */
    private void shine(float x, float z, float wide, float deep) {
        if (region.above > RegionLight.DAYLIGHT) {
            float half = Math.max(region.wide * .75f, Math.min(region.wide * 1.15f, Math.min(wide, deep) / 2 - .5f));
            half = Math.round(half * 5) / 5f;
            above.add(new Above(x, z, half, half));
        } else {
            //so that the bars of the grate end where the light does
            above.add(new Above(x, z, wide >= 8 ? 1.75f : wide >= 6 ? 1.25f : .75f, deep >= 9 ? 1.25f : deep >= 6 ? 1 : .75f));
        }
    }

    // --- torches

    /** One torch in the middle of the wall, or one on each side of it. If there are two lights from above, it is all three. */
    private void pair(int left, int top, int wide, boolean three, Random random) {
        float middle = left + (wide - 1) / 2f;
        //by chance there is none in the middle, or it would mean that there is a secret door if it is missing
        boolean free = hangs(middle, top - 1), center = random.nextFloat() < .65f && free && (wide < 7 || three);
        if (center) torch(middle, top - 1, true);
        if (center && wide < 7) return;
        float best = Float.MAX_VALUE, side = 0, wish = wide * (three ? .36f + .12f * random.nextFloat() : .24f + .2f * random.nextFloat());
        for (float far = middle % 1 == 0 ? 2 : 1.5f; far <= (wide - 1) / 2f; far++) {
            if (!hangs(middle - far, top - 1) || !hangs(middle + far, top - 1) || far * 2 < every - 2) continue;
            if (Math.abs(far - wish) >= best) continue;
            best = Math.abs(far - wish);
            side = far;
        }
        if (side == 0) {
            //very narrow walls never have two, so that would say something too
            if (free && !center && wide > 4) torch(middle, top - 1, true);
            return;
        }
        //fire on one side and crystals on the other don't go together
        boolean same = region.firstLook != region.secondLook, first = same && random.nextBoolean();
        torch(middle - side, top - 1, !same || first);
        torch(middle + side, top - 1, same && first);
    }

    private boolean hangs(float x, int y) {
        for (int column = (int) x; column <= (int) (x + .5f); column++) {
            if (y < 0 || map[column + y * width] != Terrain.WALL || !room(column, y + 1)) return false;
        }
        return true;
    }

    private void torch(float x, int y) {
        torch(x, y, torches.size() % 2 == 0);
    }

    private void torch(float x, int y, boolean first) {
        torches.add(new Torch(x, y, first));
    }

    private boolean near(int x, int y) {
        for (Torch torch : torches) {
            float dx = x - torch.x, dy = (y - torch.y) * 1.2f;
            if (dx * dx + dy * dy < every * every) return true;
        }
        return false;
    }

    /** Torches wherever there is still a gap, the widest places first. */
    private void fill() {
        Random random = new Random(seed * 31 + 7);
        List<float[]> spots = new ArrayList<>();
        for (int y = 0; y < height - 1; y++) {
            for (int x = 1; x < width - 1; x++) {
                float chance = random.nextFloat() * 1.5f;
                if (done[x + y * width] || map[x + y * width] != Terrain.WALL || !room(x, y + 1)) continue;
                float free = 0;
                for (int k = 1; k < 6 && room(x, y + k); k++) free++;
                for (int k = 1; k < 5 && room(x - k, y + 1); k++) free += .6f;
                for (int k = 1; k < 5 && room(x + k, y + 1); k++) free += .6f;
                spots.add(new float[]{free + chance, x, y});
            }
        }
        Collections.sort(spots, (a, b) -> Float.compare(b[0], a[0]));
        for (float[] spot : spots) {
            if (!near((int) spot[1], (int) spot[2])) torch(spot[1], (int) spot[2]);
        }
    }
}
