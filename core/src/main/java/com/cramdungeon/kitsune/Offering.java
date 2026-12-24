package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.utils.Bundle;

/** She ate something, so her next turns as a monster don't cost anything. */
public class Offering extends Buff {

    private int turns;

    {
        type = buffType.POSITIVE;
        announced = true;
    }

    void set(int turns) {
        this.turns = Math.max(this.turns, turns);
    }

    int turns() {
        return turns;
    }

    @Override
    public int icon() {
        return BuffIndicator.OFFERING;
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
}
