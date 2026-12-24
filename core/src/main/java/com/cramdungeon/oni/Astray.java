package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FlavourBuff;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.Image;

/** Wayward: far less accurate until it lands a hit. */
public class Astray extends FlavourBuff {

    public static final float TURNS = 10f;
    public static final float ACCURACY = 0.25f;

    {
        type = buffType.NEGATIVE;
        announced = true;
    }

    @Override
    public int icon() {
        return BuffIndicator.VERTIGO;
    }

    @Override
    public void tintIcon(Image icon) {
        icon.hardlight(0.6f, 0.6f, 1f);
    }

    @Override
    public float iconFadePercent() {
        return Math.max(0, (TURNS - visualcooldown()) / TURNS);
    }

    @Override
    public String desc() {
        return Messages.get(this, target == Dungeon.hero ? "desc_her" : "desc", dispTurns(visualcooldown()));
    }
}
