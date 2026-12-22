package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Paralysis;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalSpire;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DwarfKing;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Pylon;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.YogDzewa;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.Image;
import com.watabou.utils.Bundle;

/**
 * Something keeps an enemy from acting for an exact number of its turns. Counts as
 * paralysis (so what can't be paralysed isn't stopped either), but being hit doesn't end it.
 */
public abstract class Stopped extends Paralysis {

    private int turns;

    /** Stops {@code ch} for its next {@code turns} turns. Not added to a stop that is already on. */
    static void stop(Char ch, Class<? extends Stopped> how, int turns) {
        if (turns <= 0 || !BallCurse.there(ch) || unstoppable(ch)) return;
        Stopped stop = Buff.affect(ch, how);
        if (stop.target == null) return;
        stop.turns = Math.max(stop.turns, turns);
        //just in case it never gets to act
        stop.postpone(3 * turns + 3);
    }

    /** Being paralysed doesn't matter to these: Yog, pylons, spires, and the Dwarf King on his throne. */
    static boolean unstoppable(Char ch) {
        return ch instanceof YogDzewa || ch instanceof Pylon || ch instanceof CrystalSpire
                || ch instanceof DwarfKing && Char.hasProp(ch, Char.Property.IMMOVABLE);
    }

    /** {@code ch} just skipped a turn. */
    static void skipped(Char ch) {
        for (Stopped stop : ch.buffs(Stopped.class)) {
            if (--stop.turns <= 0) stop.detach();
        }
    }

    @Override
    public void fx(boolean on) {
        //they are kept busy, not frozen, unless something else froze them that ended before this
        if (!on && target.paralysed <= 1) target.sprite.remove(CharSprite.State.PARALYSED);
    }

    @Override
    public float iconFadePercent() {
        return 0;
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(turns);
    }

    @Override
    public String desc() {
        return Messages.get(this, "desc", turns);
    }

    private static final String TURNS = "turns";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(TURNS, turns);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        turns = bundle.getInt(TURNS);
    }

    /** Stench. */
    public static class Gagging extends Stopped {
        @Override
        public void tintIcon(Image icon) {
            icon.hardlight(0.6f, 1f, 0.3f);
        }
    }

    /** Annoying. */
    public static class Screaming extends Stopped {
        @Override
        public void tintIcon(Image icon) {
            icon.hardlight(1f, 0.5f, 0.3f);
        }
    }

    /** Swapped places, or hit by a nasty plant. */
    public static class Stunned extends Stopped {
    }

    /** What happens to those that can't be teleported or thrown around. */
    public static class Startled extends Stopped {
    }

    /** After dancing around her. */
    public static class Dizzy extends Stopped {
        @Override
        public int icon() {
            return BuffIndicator.VERTIGO;
        }
    }
}
