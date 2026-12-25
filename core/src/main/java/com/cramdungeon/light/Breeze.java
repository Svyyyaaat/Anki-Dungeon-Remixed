package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;

/**
 * Whoever walks by moves what is around them: plants lean away from their feet and swing back afterwards.
 * Only of those who can be seen, so that nothing gives away who can't.
 */
final class Breeze {

    static final int MOST = 8;
    private static final int SIZE = FloorLight.SIZE;

    /** How fast plants go down and swing back, and how soon they are quiet again. */
    private static final float DOWN = 26, BACK = 10.5f, QUIET = 2.6f;

    /** For each place: where the feet are, how far the plants lean away from there, and how far they lean where the feet went. */
    final float[] places = new float[MOST * 4];
    private final float[] bend = new float[MOST], speed = new float[MOST], way = new float[MOST];
    private final int[] cells = new int[MOST];
    private final boolean[] stands = new boolean[MOST];
    private boolean any;

    void follow(Group characters, View view, int width, float delta) {
        delta = Math.min(.05f, delta);
        for (int i = 0; i < MOST; i++) stands[i] = false;
        for (Gizmo g : LitGroup.members(characters)) {
            if (!(g instanceof CharSprite) || !g.exists || !g.isVisible()) continue;
            CharSprite sprite = (CharSprite) g;
            if (sprite.ch == null || sprite.ch.flying || !sprite.ch.isAlive()) continue;
            float x = DungeonLight.feetX(sprite), y = DungeonLight.feetZ(sprite);
            if (!view.shows((x - 2) * SIZE, (y - 2) * SIZE, (x + 2) * SIZE, (y + 2) * SIZE)) continue;
            int tileX = (int) x, tileY = (int) (y - .1f), cell = tileX + tileY * width, at = place(cell);
            if (at < 0) continue;
            if (cells[at] != cell) {
                cells[at] = cell;
                bend[at] = speed[at] = way[at] = 0;
            }
            stands[at] = true;
            float dx = sprite.poise().movesX;
            if (dx != 0) way[at] = Math.signum(dx);
            places[at * 4] = tileX * SIZE + SIZE / 2f;
            places[at * 4 + 1] = tileY * SIZE + SIZE - 3;
        }
        any = false;
        for (int i = 0; i < MOST; i++) {
            //in small steps, so that it is the same however fast the phone is
            for (int k = 0; k < 3; k++) {
                float step = delta / 3;
                if (stands[i]) {
                    bend[i] += (1 - bend[i]) * Math.min(1, step * DOWN);
                    speed[i] = 0;
                } else {
                    speed[i] += (-BACK * BACK * bend[i] - 2 * QUIET * speed[i]) * step;
                    bend[i] += speed[i] * step;
                }
            }
            if (!stands[i] && Math.abs(bend[i]) + Math.abs(speed[i]) / BACK < .04f) bend[i] = speed[i] = 0;
            any |= bend[i] != 0;
            places[i * 4 + 2] = bend[i];
            places[i * 4 + 3] = bend[i] * way[i];
        }
    }

    boolean any() {
        return any;
    }

    /** The one for this tile, or one that is not needed any more. */
    private int place(int cell) {
        int best = -1;
        float least = 9;
        for (int i = 0; i < MOST; i++) {
            if (cells[i] == cell && (bend[i] != 0 || stands[i])) return i;
            float still = Math.abs(bend[i]) + Math.abs(speed[i]) / BACK;
            if (!stands[i] && still < least) {
                least = still;
                best = i;
            }
        }
        return best;
    }
}
