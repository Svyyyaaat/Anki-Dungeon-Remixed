package com.cramdungeon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.levels.DeadEndLevel;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class NearbyTest {

    private static final int WIDTH = 15;
    private static final int HERE = 7 * WIDTH + 7;

    private static class Someone extends Char {
        Someone(int pos) {
            this.pos = pos;
        }
    }

    @Before
    public void aLevelOfWalls() {
        Actor.clear();
        Dungeon.level = new DeadEndLevel();
        Dungeon.level.setSize(WIDTH, WIDTH);
        Dungeon.level.passable = new boolean[WIDTH * WIDTH];
        Dungeon.level.heroFOV = new boolean[WIDTH * WIDTH];
        Arrays.fill(Dungeon.level.heroFOV, true);
    }

    @After
    public void clear() {
        Actor.clear();
        Dungeon.level = null;
    }

    private static void corridor(int from, int to) {
        for (int x = from; x <= to; x++) Dungeon.level.passable[7 * WIDTH + x] = true;
    }

    private static Set<Integer> free() {
        final List<Integer> free = Nearby.free(HERE, cell -> Dungeon.level.passable[cell]);
        final Set<Integer> cells = new HashSet<>(free);
        assertEquals(free.size(), cells.size());
        return cells;
    }

    private static Set<Integer> cells(Integer... cells) {
        return new HashSet<>(Arrays.asList(cells));
    }

    @Test
    public void rightNextToHerIfThereIsRoom() {
        corridor(3, 11);
        assertEquals(cells(HERE - 1, HERE + 1), free());
        Actor.add(new Someone(HERE + 1));
        assertEquals(cells(HERE - 1), free());
    }

    @Test
    public void behindWhoeverIsInTheWay() {
        corridor(3, 11);
        Actor.add(new Someone(HERE - 1));
        Actor.add(new Someone(HERE + 1));
        assertEquals(cells(HERE - 2, HERE + 2), free());
        Actor.add(new Someone(HERE + 2));
        Actor.add(new Someone(HERE - 2));
        assertEquals(cells(HERE - 3, HERE + 3), free());
    }

    @Test
    public void neverBehindAWallOrOutOfSight() {
        corridor(6, 8);
        Dungeon.level.passable[HERE + 3] = true;
        Actor.add(new Someone(HERE - 1));
        Actor.add(new Someone(HERE + 1));
        assertTrue(free().isEmpty());
        corridor(4, 8);
        Dungeon.level.heroFOV[HERE - 2] = false;
        assertTrue(free().isEmpty());
    }
}
