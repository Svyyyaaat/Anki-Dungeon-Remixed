package com.cramdungeon.light;

import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Visual;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Characters or items, each in the light where they stand. Without a light it is like any other group. */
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
        light.sprites();
        for (int i = 0; i < length; i++) {
            Gizmo g = members.get(i);
            if (g == null || !g.exists || !g.isVisible()) continue;
            if (g instanceof Visual) light.stand((Visual) g);
            g.draw();
        }
        light.done();
    }
}
