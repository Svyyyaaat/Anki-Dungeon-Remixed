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
 * an open one doesn't. All of them turn: those in a wall to the side away from whoever opens them.
 */
public final class Doors {

    /** In seconds. Whoever leaves a door is still in it for a moment. */
    private static final float OPENS = .13f, WAITS = .09f, CLOSES = .20f;
    /** An open door in a wall to the side has no leaf on its picture, so that fades away in the end. */
    private static final float FADES = .18f;

    private static final int SIZE = FloorLight.SIZE, MOST = 2 * SIZE;
    private static final byte NONE = 0, CLOSED = 1, OPEN = 2, OPEN_TO_LEFT = 3;
    //how high the wall below a door begins, which hides what is behind it
    private static final int WALL = 8;
    private static final float BEHIND = .45f;

    private static final class Door {
        int cell;
        boolean opens, left;
        float open, waits, gone;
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
        byte was = states[cell], now = state(level.map[cell]);
        if (was == now || was == OPEN_TO_LEFT && now == OPEN) return;
        boolean left = was == OPEN_TO_LEFT || now == OPEN && fromRight(cell);
        states[cell] = now == OPEN && left ? OPEN_TO_LEFT : now;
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
            door.left = left;
            door.gone = now == OPEN ? 0 : 1;
            moving.add(door);
        }
        door.opens = now == OPEN;
        door.waits = now == OPEN ? 0 : WAITS;
    }

    /** Whether the one in this door comes from the right. */
    private boolean fromRight(int cell) {
        Char who = Dungeon.hero != null && Dungeon.hero.pos == cell ? Dungeon.hero : null;
        if (who == null) for (Mob mob : level.mobs.toArray(new Mob[0])) if (mob.pos == cell) who = mob;
        return who != null && who.sprite != null && who.sprite.center().x > (cell % level.width() + .5f) * SIZE + 1;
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
                //it opens the rest of the way until they are through
                door.waits -= Game.elapsed;
                door.open = Math.min(1, door.open + Game.elapsed / OPENS);
                door.gone = Math.max(0, door.gone - Game.elapsed / WAITS);
                continue;
            }
            if (!door.opens) {
                door.open -= Game.elapsed / CLOSES;
                door.gone = 0;
            } else if (door.open < 1) {
                door.open += Game.elapsed / OPENS;
                door.gone = Math.max(0, door.gone - Game.elapsed / WAITS);
            } else {
                door.gone += Game.elapsed / FADES;
            }
            if (door.open < 0 || door.gone > 1) {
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
        for (Door door : moving) {
            if (door.cell < level.width()) continue;
            count = 0;
            ((Buffer) quads).position(0);
            float seen = 1;
            int x = door.cell % level.width() * SIZE, y = door.cell / level.width() * SIZE;
            float open = Math.max(0, Math.min(1, door.open));
            if (!sideways(door.cell)) {
                if (above) turned(DungeonTileSheet.DOOR_OVERHANG, edge, x, y - SIZE, open);
                else turned(DungeonTileSheet.RAISED_DOOR, front, x, y, open);
            } else if (above == open < BEHIND) {
                //once it is that far whoever goes through is in front of it
                swung(x, y, open, door.left ? -1 : 1);
                seen = Math.max(0, 1 - door.gone);
            }
            if (count == 0) continue;
            NoosaScript script = NoosaScript.get();
            sheet.bind();
            script.camera(gizmo.camera());
            script.uModel.valueM4(DungeonLight.IDENTITY);
            script.lighting(1, 1, 1, seen, 0, 0, 0, 0);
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
            add(tile, leaf[0], leaf[1], middle, leaf[3], x + leaf[0], y + leaf[1], left, leaf[3] - leaf[1]);
            add(tile, middle, leaf[1], leaf[2], leaf[3], x + leaf[2] - left, y + leaf[1], left, leaf[3] - leaf[1]);
        } else {
            add(tile, leaf[0], leaf[1], leaf[2], leaf[3], hinge < 0 ? x + leaf[0] : x + leaf[2] - left, y + leaf[1], left, leaf[3] - leaf[1]);
        }
    }

    /**
     * It hangs at its upper end, and the lower end turns to one side. So what was seen from above, its upper edge,
     * turns into what doors look like from the front. All of it is made of slices, from the far end to the near one.
     */
    private void swung(int x, int y, float open, int way) {
        double turn = open * open * (3 - 2 * open) * Math.PI / 2;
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

    private void add(int tile, int left, int top, int right, int bottom, int x, int y, int width, int height) {
        float fromX = tile % 16 * SIZE, fromY = tile / 16 * SIZE;
        Quad.fill(corners, x, x + width, y, y + height, (fromX + left) / sheet.width, (fromX + right) / sheet.width,
                (fromY + top) / sheet.height, (fromY + bottom) / sheet.height);
        quads.put(corners);
        count++;
    }
}
