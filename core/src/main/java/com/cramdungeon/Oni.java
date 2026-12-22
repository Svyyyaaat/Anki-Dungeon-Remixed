package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;

/**
 * The Oni: a secret look for any hero. Holding the class's splash art on the hero
 * select screen for {@link #HOLD} seconds starts the run with her sprite; the class
 * itself plays unchanged.
 */
public final class Oni {

    /** Seconds the splash art has to be held. */
    public static final float HOLD = 6f;

    public static final String SPRITES = "sprites/oni.png";

    /**
     * Her hair and horns reach outside the 12x15 hero frame, so they are a layer behind her.
     * Its cells are laid out like the Kitsune's tails, but there is one for each hero frame
     * (empty for the death skulls), so they need no offsets.
     */
    public static final String HAIR = "sprites/oni_hair.png";

    /** Set by the secret hold right before the run starts; used up by {@link #startRun}. */
    public static boolean selected;

    private Oni() {
    }

    public static boolean is(Hero hero) {
        return hero != null && hero.oni;
    }

    /** Called when a new run starts, after {@link Kitsune#startRun}: a hero can't be both. */
    public static void startRun(Hero hero) {
        hero.oni = selected && !hero.kitsune;
        selected = false;
    }
}
