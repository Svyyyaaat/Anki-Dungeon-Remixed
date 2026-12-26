package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.watabou.utils.PathFinder;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntPredicate;

/** Finds room for someone who is summoned. */
public final class Nearby {

    private static final int RANGE = 5;

    private Nearby() {
    }

    /**
     * The free tiles next to {@code pos} or, if there are none, the closest ones after that: in a
     * corridor or a crowd everything next to it is often taken. Those are never behind a wall or
     * out of sight. Empty if there is really no room.
     *
     * @param fits whether they could be on a tile at all, no matter who is there now
     */
    public static ArrayList<Integer> free(int pos, IntPredicate fits) {
        final ArrayList<Integer> free = new ArrayList<>();
        final Set<Integer> reached = new HashSet<>();
        reached.add(pos);
        List<Integer> ring = Collections.singletonList(pos);
        for (int distance = 1; distance <= RANGE && free.isEmpty(); distance++) {
            final List<Integer> next = new ArrayList<>();
            for (int from : ring) {
                for (int i : PathFinder.NEIGHBOURS8) {
                    final int cell = from + i;
                    if (!Dungeon.level.insideMap(cell) || !fits.test(cell)
                            || distance > 1 && !Dungeon.level.heroFOV[cell] || !reached.add(cell)) {
                        continue;
                    }
                    next.add(cell);
                    if (Actor.findChar(cell) == null) free.add(cell);
                }
            }
            ring = next;
        }
        return free;
    }
}
