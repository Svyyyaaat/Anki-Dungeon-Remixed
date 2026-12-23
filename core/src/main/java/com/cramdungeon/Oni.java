package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;

/**
 * The Oni's looks. She is a class of her own (see {@code com.cramdungeon.oni}). Before
 * that she was a secret look for the other heroes, and saved runs of theirs keep it.
 */
public final class Oni {

    public static final String SPRITES = "sprites/oni.png";

    /**
     * Her splash art, the size of the class ones. It is only there until the moving one is
     * loaded (see {@code com.cramdungeon.oni.OniScene}), or if that can't be loaded.
     */
    public static final String SPLASH = "splashes/oni.jpg";

    /**
     * Her hair and horns reach outside the 12x15 hero frame, so they are a layer behind her.
     * Its cells are laid out like the Kitsune's tails, but there is one for each hero frame
     * (empty for the death skulls), so they need no offsets.
     */
    public static final String HAIR = "sprites/oni_hair.png";

    /** Her picture for the ending, 24x32 like the class ones. */
    public static final String AVATAR = "sprites/oni_avatar.png";

    private Oni() {
    }

    public static boolean is(Hero hero) {
        return hero != null && hero.oni;
    }

    /** Called when a new run starts, after {@link Kitsune#startRun}: a hero can't be both. */
    public static void startRun(Hero hero) {
        hero.oni = hero.heroClass == HeroClass.ONI && !hero.kitsune;
    }
}
