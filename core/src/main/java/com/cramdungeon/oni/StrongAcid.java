package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Ooze;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.Image;
import com.watabou.utils.Bundle;

/** Corrosion: ooze that's gone quickly but hurts far more. Washes off in water like the real thing. */
public class StrongAcid extends Ooze {

    /** How much worse than ooze. */
    private static final float STRENGTH = 2.6f;

    private int turns;

    static void on(Char ch, int turns) {
        StrongAcid acid = Buff.affect(ch, StrongAcid.class);
        if (acid.target == null) return;
        acid.turns = Math.max(acid.turns, turns);
        ch.needsIncomingDOTUpdate = true;
    }

    static float perTurn() {
        int depth = Dungeon.scalingDepth();
        return STRENGTH * (depth > 5 ? 1 + depth / 5 : depth == 5 ? 1 : 0.5f);
    }

    @Override
    public boolean act() {
        if (target.isAlive()) {
            target.damage(BallCurse.round(perTurn()), this);
            turns--;
        }
        spend(TICK);
        if (turns <= 0 || !target.isAlive() || Dungeon.level.water[target.pos] && !target.flying) {
            detach();
        }
        target.needsIncomingDOTUpdate = true;
        return true;
    }

    @Override
    public int totalIncomingDMG() {
        return (int) Math.ceil(turns * perTurn());
    }

    @Override
    public int icon() {
        return BuffIndicator.OOZE;
    }

    @Override
    public void tintIcon(Image icon) {
        icon.hardlight(1f, 0.6f, 0.2f);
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
}
