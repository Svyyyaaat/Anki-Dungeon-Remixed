package com.cramdungeon.light;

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
 * an open one doesn't. In a wall to the side it slides into the wall, all others turn.
 */
public final class Doors {

    /** In seconds. Whoever leaves a door is still in it for a moment. */
    private static final float OPENS = .15f, WAITS = .09f, CLOSES = .20f;

    private static final int SIZE = FloorLight.SIZE, MOST = 24;
    private static final byte NONE = 0, CLOSED = 1, OPEN = 2;

    private static final class Door {
        int cell;
        boolean opens;
        float open, waits;
    }

    private final Level level;
    private final SmartTexture sheet;
    private final int hinge;
    private final ArrayList<Door> moving = new ArrayList<>();
    private byte[] states;

    //the leaf on the pictures: from the front, its upper edge, and from the side on two tiles
    private final int[] front, edge, sideAbove, side;

    private final FloatBuffer quads = Quad.createSet(MOST);
    private final float[] corners = new float[16];
    private int count;

    /** @param hinge -1 if doors turn to the left, 1 to the right, and 0 if they have two leaves */
    Doors(Level level, int hinge) {
        this.level = level;
        this.hinge = hinge;
        sheet = TextureCache.get(level.tilesTex());
        front = difference(DungeonTileSheet.RAISED_DOOR, DungeonTileSheet.RAISED_DOOR_OPEN);
        edge = difference(DungeonTileSheet.DOOR_OVERHANG, DungeonTileSheet.DOOR_OVERHANG_OPEN);
        edge[0] = front[0] = Math.min(edge[0], front[0]);
        edge[2] = front[2] = Math.max(edge[2], front[2]);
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
        moving.clear();
        states = new byte[level.length()];
        for (int i = 0; i < states.length; i++) states[i] = state(level.map[i]);
    }

    /** Something may have changed there. This may come from any thread, and before the tiles are looked up again. */
    public synchronized void changed(int cell) {
        byte was = states[cell], now = states[cell] = state(level.map[cell]);
        if (was == now) return;
        Door door = null;
        for (Door d : moving) if (d.cell == cell) door = d;
        if (was == NONE || now == NONE) {
            moving.remove(door);
            return;
        }
        if (door == null) {
            door = new Door();
            door.cell = cell;
            door.open = now == OPEN ? 0 : 1;
            moving.add(door);
        }
        door.opens = now == OPEN;
        door.waits = now == OPEN ? 0 : WAITS;
    }

    /** What the tiles should show for what is on the map there. */
    synchronized int look(int cell, int terrain) {
        if (terrain == Terrain.DOOR) for (Door door : moving) if (door.cell == cell) return Terrain.OPEN_DOOR;
        return terrain;
    }

    /** The same for a level without light. */
    public static int shown(int cell, int terrain) {
        DungeonLight light = terrain == Terrain.DOOR ? DungeonLight.current() : null;
        return light == null ? terrain : light.doors().look(cell, terrain);
    }

    private synchronized int move() {
        for (int i = 0; i < moving.size(); i++) {
            Door door = moving.get(i);
            if (door.waits > 0) {
                door.waits -= Game.elapsed;
                continue;
            }
            door.open += door.opens ? Game.elapsed / OPENS : -Game.elapsed / CLOSES;
            if (door.open < 0 || door.open > 1) {
                moving.remove(i);
                if (!door.opens) return door.cell;
                i--;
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
        if (moving.isEmpty()) return;
        count = 0;
        ((Buffer) quads).position(0);
        for (Door door : moving) {
            if (count + 2 > MOST || door.cell < level.width()) continue;
            int x = door.cell % level.width() * SIZE, y = door.cell / level.width() * SIZE;
            float open = Math.max(0, Math.min(1, door.open));
            if (!sideways(door.cell)) {
                if (above) turned(DungeonTileSheet.DOOR_OVERHANG, edge, x, y - SIZE, open);
                else turned(DungeonTileSheet.RAISED_DOOR, front, x, y, open);
            } else if (above) {
                slid(x, y, open);
            }
        }
        if (count > 0) {
            NoosaScript script = NoosaScript.get();
            sheet.bind();
            script.camera(gizmo.camera());
            script.uModel.valueM4(DungeonLight.IDENTITY);
            script.lighting(1, 1, 1, 1, 0, 0, 0, 0);
            script.drawQuadSet(quads, count);
        }
        ((Buffer) quads).position(0);
    }

    /** It gets narrower the further it is turned. */
    private void turned(int tile, int[] leaf, int x, int y, float open) {
        int width = leaf[2] - leaf[0], left = (int) Math.round((hinge == 0 ? width / 2 : width) * Math.cos(open * Math.PI / 2));
        if (left == 0) return;
        if (hinge == 0) {
            int middle = leaf[0] + width / 2;
            add(tile, leaf[0], leaf[1], middle, leaf[3], x + leaf[0], y + leaf[1], left);
            add(tile, middle, leaf[1], leaf[2], leaf[3], x + leaf[2] - left, y + leaf[1], left);
        } else {
            add(tile, leaf[0], leaf[1], leaf[2], leaf[3], hinge < 0 ? x + leaf[0] : x + leaf[2] - left, y + leaf[1], left);
        }
    }

    /** It moves up, and is gone where the wall begins. */
    private void slid(int x, int y, float open) {
        int upper = sideAbove[3] - sideAbove[1], high = upper + side[3] - side[1];
        int gone = Math.round(high * open * open * (3 - 2 * open)), top = y - SIZE + sideAbove[1];
        if (gone < upper) {
            add(DungeonTileSheet.DOOR_SIDEWAYS, sideAbove[0], sideAbove[1] + gone, sideAbove[2], sideAbove[3], x + sideAbove[0], top, sideAbove[2] - sideAbove[0]);
        }
        int cut = Math.max(0, gone - upper);
        if (side[1] + cut < side[3]) {
            add(DungeonTileSheet.DOOR_SIDEWAYS_OVERHANG_CLOSED, side[0], side[1] + cut, side[2], side[3], x + side[0], top + Math.max(0, upper - gone), side[2] - side[0]);
        }
    }

    private void add(int tile, int left, int top, int right, int bottom, int x, int y, int width) {
        float fromX = tile % 16 * SIZE, fromY = tile / 16 * SIZE;
        Quad.fill(corners, x, x + width, y, y + bottom - top, (fromX + left) / sheet.width, (fromX + right) / sheet.width,
                (fromY + top) / sheet.height, (fromY + bottom) / sheet.height);
        quads.put(corners);
        count++;
    }
}
