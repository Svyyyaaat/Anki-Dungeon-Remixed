package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.items.remains.RemainsItem;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;

/** What a Kitsune who didn't make it leaves for whoever comes next. */
public class TuftOfFur extends RemainsItem {

    private static final float TURNS = 5f;

    {
        image = ItemSpriteSheet.TUFT_OF_FUR;
    }

    @Override
    protected void doEffect(Hero hero) {
        Shifted.puff(hero);
        for (Mob mob : KitsuneHooks.visibleEnemies()) {
            Buff.prolong(mob, Blindness.class, TURNS);
            CellEmitter.get(mob.pos).burst(Speck.factory(Speck.WOOL), 4);
        }
    }
}
