package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.watabou.noosa.Image;

/**
 * The Oni: a secret look for any hero. Holding a class's portrait on the hero select
 * screen swaps it for hers, and the next run starts with her sprite; holding it again
 * swaps back. The class itself plays unchanged.
 */
public final class Oni {

    public static final String SPRITES = "sprites/oni.png";
    public static final String HAIR = "sprites/oni_hair.png";

    /**
     * Her hair and horns reach outside the 12x15 hero frame, so they are a layer behind her.
     * Its cells are laid out like the Kitsune's tails, but there is one for each hero frame
     * (empty for the death skulls), so they need no offsets.
     */
    public static final int HAIR_W = Kitsune.TAIL_W;
    public static final int HAIR_H = Kitsune.TAIL_H;

    /** Whether the class picked on the hero select screen starts as the Oni; used up by {@link #startRun}. */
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

    /** Her picture for the hero select button: signature armour, with the horns. */
    public static class Portrait extends Image {

        private final Image hair = new Image(HAIR, 0, 0, HAIR_W, HAIR_H);

        public Portrait() {
            super(SPRITES, 0, 90, 12, 15);
        }

        @Override
        public void draw() {
            hair.x = x - Kitsune.HERO_X;
            hair.y = y - Kitsune.HERO_Y;
            hair.rm = rm; hair.gm = gm; hair.bm = bm; hair.am = am;
            hair.ra = ra; hair.ga = ga; hair.ba = ba; hair.aa = aa;
            hair.camera = camera();
            hair.draw();
            super.draw();
        }
    }
}
