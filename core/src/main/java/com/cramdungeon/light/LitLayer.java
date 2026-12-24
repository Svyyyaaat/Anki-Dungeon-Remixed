package com.cramdungeon.light;

import com.watabou.noosa.Group;

/** Tiles that get light before they are shown. Without a {@link DungeonLight} it is a group like any other. */
public class LitLayer extends Group {

    private final DungeonLight light;
    private final boolean raised;

    /** @param raised whether this is what is drawn above the characters, and not the ground below them */
    public LitLayer(DungeonLight light, boolean raised) {
        this.light = light;
        this.raised = raised;
    }

    @Override
    public synchronized void draw() {
        if (light == null || !light.ready()) {
            super.draw();
        } else {
            light.show(raised);
        }
    }

    /** Draws the tiles themselves. */
    void drawAll() {
        super.draw();
    }
}
