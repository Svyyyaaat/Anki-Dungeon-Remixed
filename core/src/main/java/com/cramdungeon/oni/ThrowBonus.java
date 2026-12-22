package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.utils.Bundle;

/** Something extra for the next few throws that hit. */
public abstract class ThrowBonus extends Buff {

    private int left;
    private int most;

    {
        type = buffType.POSITIVE;
    }

    void set(int throwing) {
        left = Math.max(left, throwing);
        most = left;
        BuffIndicator.refreshHero();
    }

    void used() {
        if (--left <= 0) detach();
        BuffIndicator.refreshHero();
    }

    @Override
    public float iconFadePercent() {
        return most == 0 ? 0 : 1f - left / (float) most;
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(left);
    }

    @Override
    public String desc() {
        return Messages.get(this, "desc", left, amount((Hero) target));
    }

    abstract int amount(Hero hero);

    private static final String LEFT = "left";
    private static final String MOST = "most";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(LEFT, left);
        bundle.put(MOST, most);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        left = bundle.getInt(LEFT);
        most = bundle.getInt(MOST);
    }

    /** More damage after eating. */
    public static class ComfortFood extends ThrowBonus {
        @Override
        public int icon() {
            return BuffIndicator.COMFORT_FOOD;
        }

        @Override
        int amount(Hero hero) {
            return 1 + hero.pointsInTalent(Talent.COMFORT_FOOD);
        }
    }

    /** A random curse on top after reading. */
    public static class Misread extends ThrowBonus {
        @Override
        public int icon() {
            return BuffIndicator.MISREAD;
        }

        @Override
        int amount(Hero hero) {
            return 1;
        }
    }
}
