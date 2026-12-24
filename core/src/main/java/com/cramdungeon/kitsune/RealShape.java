package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FlavourBuff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.FlameParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;

/** For a few turns she's the goddess she used to be. Every right answer heals her and burns everyone else. */
public class RealShape extends ArmorAbility {

    static final int TURNS = 10;

    {
        baseChargeUse = 50f;
    }

    @Override
    protected void activate(ClassArmor armor, Hero hero, Integer target) {
        armor.charge -= chargeUse(hero);
        armor.updateQuickslot();

        Buff.detach(hero, Shifted.class);
        Buff.detach(hero, Goddess.class);
        final float turns = TURNS + 2 * hero.pointsInTalent(Talent.STILL_A_GODDESS);
        final Goddess goddess = Buff.affect(hero, Goddess.class, turns);
        goddess.turns = turns;

        Sample.INSTANCE.play(Assets.Sounds.EVOKE, 1f, 0.8f);
        hero.sprite.operate(hero.pos);
        hero.spendAndNext(Actor.TICK);
    }

    static int damage(Hero hero) {
        return 2 + hero.lvl / 6;
    }

    /** In percent of her health. */
    static int heal(Hero hero) {
        return 3 + hero.pointsInTalent(Talent.BLESSING);
    }

    @Override
    public int icon() {
        return HeroIcon.REAL_SHAPE;
    }

    @Override
    public Talent[] talents() {
        return new Talent[]{Talent.STILL_A_GODDESS, Talent.BLESSING, Talent.FOXFIRE, Talent.HEROIC_ENERGY};
    }

    public static class Goddess extends FlavourBuff {

        private float turns = TURNS;

        {
            type = buffType.POSITIVE;
        }

        /** A right answer. */
        void answered() {
            final Hero hero = (Hero) target;
            final int heal = Math.min(Math.max(1, Math.round(hero.HT * heal(hero) / 100f)), hero.HT - hero.HP);
            if (heal > 0) {
                hero.HP += heal;
                hero.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(heal), FloatingText.HEALING);
            }
            for (Mob mob : KitsuneHooks.visibleEnemies()) {
                mob.sprite.emitter().burst(FlameParticle.FACTORY, 4);
                KitsuneHooks.harm(mob, damage(hero));
            }
        }

        /** Someone hurt her. */
        void touched(Char attacker) {
            final int points = ((Hero) target).pointsInTalent(Talent.FOXFIRE);
            if (points == 0) return;
            attacker.sprite.emitter().burst(FlameParticle.FACTORY, 6);
            KitsuneHooks.harm(attacker, 4 * points);
        }

        @Override
        public void fx(boolean on) {
            if (target.sprite instanceof HeroSprite) target.sprite.skin(on ? FoxSkin.goddess() : null);
        }

        @Override
        public int icon() {
            return BuffIndicator.GODDESS;
        }

        @Override
        public float iconFadePercent() {
            return Math.max(0, (turns - visualcooldown()) / turns);
        }

        @Override
        public String desc() {
            final Hero hero = (Hero) target;
            return Messages.get(this, "desc", heal(hero), damage(hero), dispTurns());
        }

        private static final String TURNS_IN_ALL = "turns";

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put(TURNS_IN_ALL, turns);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            turns = bundle.getFloat(TURNS_IN_ALL);
        }
    }
}
