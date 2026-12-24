package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.GhostSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Visual;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Characters or items, each in the light where they stand. Without a light it is like any other group,
 * but the light can still look at what is in it. */
public class LitGroup extends Group {

    private final DungeonLight light;

    public LitGroup(DungeonLight light) {
        this.light = light;
    }

    static List<Gizmo> members(Group group) {
        return group instanceof LitGroup && group.length > 0 ? ((LitGroup) group).copy() : Collections.<Gizmo>emptyList();
    }

    private final ArrayList<Gizmo> copy = new ArrayList<>();

    private synchronized List<Gizmo> copy() {
        copy.clear();
        for (Gizmo g : members) if (g != null) copy.add(g);
        return copy;
    }

    @Override
    public synchronized void draw() {
        if (light == null || !light.ready()) {
            super.draw();
            return;
        }
        boolean lit = false;
        for (int i = 0; i < length; i++) {
            Gizmo g = members.get(i);
            if (g == null || !g.exists || !g.isVisible()) continue;
            boolean stands = g instanceof CharSprite || g instanceof ItemSprite;
            if (stands != lit) {
                if (stands) light.sprites();
                else light.done();
                lit = stands;
            }
            if (stands) light.stand((Visual) g);
            g.draw();
        }
        if (lit) light.done();
    }

    /** Spells fly among the characters, and a few of those shine themselves. */
    synchronized void drawShining() {
        for (int i = 0; i < length; i++) {
            Gizmo g = members.get(i);
            if (g == null || !g.exists || !g.isVisible()) continue;
            if (g instanceof GhostSprite || !(g instanceof CharSprite || g instanceof ItemSprite)) g.draw();
        }
    }
}
