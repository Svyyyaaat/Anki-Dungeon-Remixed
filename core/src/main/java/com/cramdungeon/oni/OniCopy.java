package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.MirrorImage;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.watabou.utils.Bundle;

/** A copy of her, from Multiplicity. Like a mirror image, but it hits harder. */
public class OniCopy extends MirrorImage {

    /** At the same time. */
    public static final int MOST = 2;

    private static final float DAMAGE = 0.75f;

    private float power = 1f;

    static void appear(Hero hero, int cell, float power) {
        OniCopy copy = new OniCopy();
        copy.duplicate(hero);
        copy.power = power;
        copy.pos = cell;
        GameScene.add(copy);
        ScrollOfTeleportation.appear(copy, cell);
    }

    @Override
    public int damageRoll() {
        Hero hero = Dungeon.hero;
        int damage = hero.belongings.weapon() != null ? hero.belongings.weapon().damageRoll(this) : hero.damageRoll();
        return BallCurse.round(DAMAGE * power * damage);
    }

    private static final String POWER = "power";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(POWER, power);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        power = bundle.getFloat(POWER);
    }
}
