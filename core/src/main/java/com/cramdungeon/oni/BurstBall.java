package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShadowParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.remains.RemainsItem;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.watabou.noosa.audio.Sample;

/** What an Oni who didn't make it leaves for whoever comes next. */
public class BurstBall extends RemainsItem {

    private static final float TURNS = 10f;

    {
        image = ItemSpriteSheet.BURST_BALL;
    }

    @Override
    protected void doEffect(Hero hero) {
        for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
            if (Dungeon.level.heroFOV[mob.pos] && BallCurse.canFind(mob)) {
                Buff.prolong(mob, Hex.class, TURNS);
                Buff.prolong(mob, Vulnerable.class, TURNS);
                mob.sprite.emitter().burst(ShadowParticle.CURSE, 6);
            }
        }
        Sample.INSTANCE.play(Assets.Sounds.CURSED);
    }
}
