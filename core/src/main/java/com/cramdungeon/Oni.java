package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.watabou.utils.GameMath;

/**
 * The Oni's looks. She is a class of her own (see {@code com.cramdungeon.oni}), and a
 * secret look for any other hero: holding the class's splash art on the hero select
 * screen for {@link #HOLD} seconds starts the run with her sprite; the class itself
 * plays unchanged.
 */
public final class Oni {

    /** Seconds the splash art has to be held. */
    public static final float HOLD = 6f;

    public static final String SPRITES = "sprites/oni.png";

    /**
     * Her splash art, the size of the class ones. It is only there until the moving one is
     * loaded (see {@code com.cramdungeon.oni.OniScene}), or if a device can't show that.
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

    /** Set by the secret hold right before the run starts; used up by {@link #startRun}. */
    public static boolean selected;

    private Oni() {
    }

    /**
     * How much of her splash art shows over the class's after holding it for {@code held}
     * seconds. A tap or a short press shows nothing, and the whole picture is there for a
     * moment before the run starts.
     */
    public static float splashAlpha(float held) {
        float t = GameMath.gate(0, (held - 0.75f) / (HOLD - 1.5f), 1);
        return t * t * (3 - 2 * t);
    }

    public static boolean is(Hero hero) {
        return hero != null && hero.oni;
    }

    /** Called when a new run starts, after {@link Kitsune#startRun}: a hero can't be both. */
    public static void startRun(Hero hero) {
        hero.oni = (selected || hero.heroClass == HeroClass.ONI) && !hero.kitsune;
        selected = false;
    }
}
