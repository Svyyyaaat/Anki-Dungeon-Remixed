package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Quad;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.ArrayList;

/**
 * Shows doors on their way between open and closed. On the map they are one or the other all the time. A door
 * on its way looks open, and its leaf is drawn over that: it is what the picture of a closed door has and that of
 * an open one doesn't. All of them turn away from whoever opens them, and stay like that until they close again.
 */
public final class Doors {

    /** In seconds. Whoever leaves a door is still in it for a moment. */
    private static final float OPENS = .13f, WAITS = .09f, CLOSES = .20f;
    private static final int SIZE = FloorLight.SIZE, MOST = 4 * SIZE;
    private static final byte NONE = 0, CLOSED = 1, OPEN = 2, OPEN_BACK = 3;
    //how high the wall below a door begins, which hides what is behind it
    private static final int WALL = 8;
    private static final float BEHIND = .45f;
    /** How wide the narrow side of an open door is. */
    private static final int THICK = 4;

    private static final class Door {
        int cell;
        /** Back is to the left, or towards the one who looks at the screen. */
        boolean opens, back;
        float open, waits;

        Door(int cell, float open, boolean back) {
            this.cell = cell;
            this.open = open;
            this.back = back;
            opens = open == 1;
        }
    }

    private final Level level;
    private final View view;
    private final SmartTexture sheet;
    private final int hinge;
    /** All that aren't closed. */
    private final ArrayList<Door> doors = new ArrayList<>();
    private byte[] states;

    //the leaf on the pictures: from the front, its upper edge, and from the side on two tiles
    private final int[] front, edge, sideAbove, side;

    private final FloatBuffer quads = Quad.createSet(MOST);
    private final float[] corners = new float[16];
    private int count;

    /** @param hinge -1 if doors turn to the left, 1 to the right, and 0 if they have two leaves */
    Doors(Level level, View view, int hinge) {
        this.level = level;
        this.view = view;
        this.hinge = hinge;
        sheet = TextureCache.get(level.tilesTex());
        front = difference(DungeonTileSheet.RAISED_DOOR, DungeonTileSheet.RAISED_DOOR_OPEN);
        edge = difference(DungeonTileSheet.DOOR_OVERHANG, DungeonTileSheet.DOOR_OVERHANG_OPEN);
        sideAbove = difference(DungeonTileSheet.DOOR_SIDEWAYS, -1);
        side = difference(DungeonTileSheet.DOOR_SIDEWAYS_OVERHANG_CLOSED, DungeonTileSheet.DOOR_SIDEWAYS_OVERHANG);
        reset();
    }

    /** Where two tiles of the sheet aren't the same: left, top, right, bottom. */
    private int[] difference(int a, int b) {
        int[] box = {SIZE, SIZE, 0, 0};
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int one = pixel(a, x, y), other = b < 0 ? 0 : pixel(b, x, y);
                if (one == other || ((one | other) & 255) == 0) continue;
                box[0] = Math.min(box[0], x);
                box[1] = Math.min(box[1], y);
                box[2] = Math.max(box[2], x + 1);
                box[3] = Math.max(box[3], y + 1);
            }
        }
        return box;
    }

    private int pixel(int tile, int x, int y) {
        return sheet.bitmap.getPixel(tile % 16 * SIZE + x, tile / 16 * SIZE + y);
    }

    private static byte state(int terrain) {
        return terrain == Terrain.DOOR ? CLOSED : terrain == Terrain.OPEN_DOOR ? OPEN : NONE;
    }

    /** The whole map may be new. Nothing moves then. */
    public synchronized void reset() {
        doors.clear();
        states = new byte[level.length()];
        for (int i = 0; i < states.length; i++) {
            states[i] = state(level.map[i]);
            if (states[i] == OPEN) doors.add(new Door(i, 1, false));
        }
    }

    /** Something may have changed there. This may come from any thread, and before the tiles are looked up again. */
    public synchronized void changed(int cell) {
        byte was = states[cell], now = state(level.map[cell]);
        if (was == now || was == OPEN_BACK && now == OPEN) return;
        boolean back = was == OPEN_BACK || now == OPEN && fromAhead(cell);
        states[cell] = now == OPEN && back ? OPEN_BACK : now;
        Door door = null;
        for (Door d : doors) if (d.cell == cell) door = d;
        if (was == NONE || now == NONE) {
            doors.remove(door);
            if (now == OPEN) doors.add(new Door(cell, 1, back));
            return;
        }
        if (door == null) {
            door = new Door(cell, now == OPEN ? 0 : 1, back);
            doors.add(door);
        }
        door.opens = now == OPEN;
        door.waits = now == OPEN ? 0 : WAITS;
    }

    /** Whether the one in this door comes from the right, or from behind the wall. */
    private boolean fromAhead(int cell) {
        Char who = Dungeon.hero != null && Dungeon.hero.pos == cell ? Dungeon.hero : null;
        if (who == null) for (Mob mob : level.mobs.toArray(new Mob[0])) if (mob.pos == cell) who = mob;
        if (who == null || who.sprite == null) return false;
        if (sideways(cell)) return who.sprite.center().x > (cell % level.width() + .5f) * SIZE + 1;
        return DungeonLight.feetZ(who.sprite) * SIZE < (cell / level.width() + 1) * SIZE - 6;
    }

    /** What the tiles should show for what is on the map there. */
    synchronized int look(int cell, int terrain) {
        if (terrain == Terrain.DOOR) for (Door door : doors) if (door.cell == cell) return Terrain.OPEN_DOOR;
        return terrain;
    }

    /** The same for a level without light. */
    public static int shown(int cell, int terrain) {
        DungeonLight light = terrain == Terrain.DOOR ? DungeonLight.current() : null;
        return light == null ? terrain : light.doors().look(cell, terrain);
    }

    /** Returns a door that has just closed, or -1. */
    private synchronized int move() {
        for (int i = 0; i < doors.size(); i++) {
            Door door = doors.get(i);
            if (door.opens) {
                door.open = Math.min(1, door.open + Game.elapsed / OPENS);
            } else if (door.waits > 0) {
                //it opens the rest of the way until they are through
                door.waits -= Game.elapsed;
                door.open = Math.min(1, door.open + Game.elapsed / OPENS);
            } else if ((door.open -= Game.elapsed / CLOSES) < 0) {
                doors.remove(i);
                return door.cell;
            }
        }
        return -1;
    }

    private boolean sideways(int cell) {
        return DungeonTileSheet.wallStitcheable(level.map[cell - level.width()]);
    }

    /** What is below the characters. */
    public Gizmo onGround() {
        return new Gizmo() {
            @Override
            public void update() {
                int closed;
                while ((closed = move()) >= 0) GameScene.updateDoor(closed);
            }

            @Override
            public void draw() {
                show(this, false);
            }
        };
    }

    /** What is above them. */
    public Gizmo above() {
        return new Gizmo() {
            @Override
            public void draw() {
                show(this, true);
            }
        };
    }

    private synchronized void show(Gizmo gizmo, boolean above) {
        if (doors.isEmpty()) return;
        for (Door door : doors) {
            int x = door.cell % level.width() * SIZE, y = door.cell / level.width() * SIZE;
            if (door.cell < level.width() || !view.shows(x - SIZE, y - 2 * SIZE, x + 2 * SIZE, y + 2 * SIZE)) continue;
            count = 0;
            ((Buffer) quads).position(0);
            boolean side = sideways(door.cell);
            //once it is that far whoever goes through is in front of it, and always if they push it away from us
            if (above != (door.open < BEHIND && (side || door.back || !door.opens))) continue;
            float open = Math.max(0, door.open), turn = open * open * (3 - 2 * open) * (float) Math.PI / 2;
            if (side) {
                swung(x, y, turn, door.back ? -1 : 1);
            } else {
                int width = front[2] - front[0], left = hinge < 0 ? width : hinge > 0 ? 0 : width / 2;
                if (left > 0) turned(x, y, turn, left, 1, door.back ? 1 : -1);
                if (left < width) turned(x, y, turn, width - left, -1, door.back ? 1 : -1);
            }
            NoosaScript script = NoosaScript.get();
            sheet.bind();
            script.camera(gizmo.camera());
            script.uModel.valueM4(DungeonLight.IDENTITY);
            script.lighting(1, 1, 1, 1, 0, 0, 0, 0);
            TileScript.sheet(true);
            script.drawQuadSet(quads, count);
        }
        TileScript.sheet(false);
        ((Buffer) quads).position(0);
    }

    /**
     * A leaf in a wall that is seen from the front. It hangs at its left end (1) or at its right one (-1), and the other
     * end turns away (-1) or towards us (1). First it is made of columns, and then, seen from its narrow side, of rows.
     */
    private void turned(int x, int y, float turn, int length, int hinge, int way) {
        float along = (float) Math.cos(turn), across = (float) Math.sin(turn);
        int high = edge[3] - edge[1], tall = front[3] - front[1], top = y - SIZE + edge[1] + (way < 0 ? Math.round((high - 1) * across) : 0);
        int end = hinge > 0 ? front[0] : front[2] - 1;
        for (int k = 0; k < length; k++) {
            int i = way < 0 ? length - 1 - k : k, column = end + hinge * i;
            int atX = x + end + hinge * Math.round(i * along), atY = top + way * Math.round(i * across);
            if (along >= across) {
                add(DungeonTileSheet.RAISED_DOOR, column, front[1], column + 1, front[3], atX, atY + high, 1, tall);
                add(DungeonTileSheet.DOOR_OVERHANG, column, edge[1], column + 1, edge[3], atX, atY, 1, high);
                continue;
            }
            if (hinge < 0) atX -= THICK - 1;
            int far = hinge > 0 ? front[2] - 1 : front[0];
            add(DungeonTileSheet.RAISED_DOOR, end, front[1], end + 1, front[3], hinge > 0 ? atX : atX + THICK - 1, atY + 1, 1, tall);
            add(DungeonTileSheet.RAISED_DOOR, Math.min(end + hinge, end + hinge * (THICK - 2)), front[1], Math.max(end + hinge, end + hinge * (THICK - 2)) + 1, front[3],
                    hinge > 0 ? atX + 1 : atX + 1, atY + 1, THICK - 2, tall);
            add(DungeonTileSheet.RAISED_DOOR, far, front[1], far + 1, front[3], hinge > 0 ? atX + THICK - 1 : atX, atY + 1, 1, tall);
            //its upper edge, turned as well
            onEdge(column, atX, atY);
        }
    }

    /**
     * It hangs at its upper end, and the lower end turns to one side. So what was seen from above, its upper edge,
     * turns into what doors look like from the front. All of it is made of slices, from the far end to the near one.
     */
    private void swung(int x, int y, float turn, int way) {
        float along = (float) Math.cos(turn), across = (float) Math.sin(turn);
        int upper = sideAbove[3] - sideAbove[1], length = upper + side[3] - side[1], thick = side[2] - side[0];
        int middle = x + side[0] + thick / 2, top = y - SIZE + sideAbove[1];
        int wide = Math.max(1, Math.round(thick * along)), high = Math.max(1, Math.round((edge[3] - edge[1]) * across));
        for (int i = 0; i < length; i++) {
            int atX = middle + Math.round(way * i * across), atY = top + Math.round(i * along);
            //the side that can be seen, down to the floor or to the wall in front of it
            int slice = way > 0 ? i : length - 1 - i, column = front[0] + slice * (front[2] - front[0]) / length;
            int bottom = Math.min(atY + high + front[3] - front[1], hidden(atX, x, y));
            if (across > .1f && bottom > atY + high) {
                add(DungeonTileSheet.RAISED_DOOR, column, front[1], column + 1, front[1] + bottom - atY - high, atX, atY + high, 1, bottom - atY - high);
            }
            //and its edge
            if (along > across) {
                boolean above = i < upper;
                int row = above ? sideAbove[1] + i : side[1] + i - upper;
                add(above ? DungeonTileSheet.DOOR_SIDEWAYS : DungeonTileSheet.DOOR_SIDEWAYS_OVERHANG_CLOSED,
                        side[0], row, side[2], row + 1, atX - wide / 2, atY, wide, high);
            } else {
                column = edge[0] + slice * (edge[2] - edge[0]) / length;
                add(DungeonTileSheet.DOOR_OVERHANG, column, edge[1], column + 1, edge[3], atX - wide / 2, atY, wide, high);
            }
        }
    }

    /** Where the wall in front of a door that stands at x, y begins to hide what is behind it. */
    private int hidden(int atX, int x, int y) {
        if (atX >= x + side[0] && atX < x + side[2]) return y + side[3];
        int below = atX / SIZE + (y / SIZE + 1) * level.width();
        return below < level.length() && DungeonTileSheet.wallStitcheable(level.map[below]) ? y + WALL : y + 2 * SIZE;
    }

    /** One row of the upper edge, which is made of columns on its picture. */
    private void onEdge(int column, int x, int y) {
        float fromX = DungeonTileSheet.DOOR_OVERHANG % 16 * SIZE + column, fromY = DungeonTileSheet.DOOR_OVERHANG / 16 * SIZE;
        float u1 = fromX / sheet.width, u2 = (fromX + 1) / sheet.width, v1 = (fromY + edge[1]) / sheet.height, v2 = (fromY + edge[3]) / sheet.height;
        Quad.fill(corners, x, x + THICK, y, y + 1, u1, u1, v1, v2);
        corners[2] = u1;
        corners[3] = v1;
        corners[6] = u1;
        corners[7] = v2;
        corners[10] = u2;
        corners[11] = v2;
        corners[14] = u2;
        corners[15] = v1;
        quads.put(corners);
        count++;
    }

    private void add(int tile, int left, int top, int right, int bottom, int x, int y, int width, int height) {
        float fromX = tile % 16 * SIZE, fromY = tile / 16 * SIZE;
        Quad.fill(corners, x, x + width, y, y + height, (fromX + left) / sheet.width, (fromX + right) / sheet.width,
                (fromY + top) / sheet.height, (fromY + bottom) / sheet.height);
        quads.put(corners);
        count++;
    }
}
