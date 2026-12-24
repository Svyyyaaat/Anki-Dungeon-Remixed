package com.cramdungeon.oni;

import com.cramdungeon.AnkiCheck;
import com.cramdungeon.AnkiCombat;
import com.cramdungeon.CheckKind;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;

import java.util.ArrayList;

/**
 * The kids' game: everyone dances around the oni and sings. When the song is over she has
 * to guess who's standing behind her.
 */
public class KagomeKagome extends ArmorAbility {

    static final int RANGE = 4;
    static final int TURNS = 3;

    {
        baseChargeUse = 35f;
    }

    @Override
    protected void activate(ClassArmor armor, Hero hero, Integer target) {
        ArrayList<Mob> dancers = new ArrayList<>();
        for (Mob mob : Dungeon.level.mobs) {
            if (BallCurse.canFind(mob) && Dungeon.level.distance(hero.pos, mob.pos) <= RANGE
                    && Dungeon.level.heroFOV[mob.pos] && !Char.hasProp(mob, Char.Property.IMMOVABLE)) {
                dancers.add(mob);
            }
        }
        if (dancers.isEmpty()) {
            GLog.w(Messages.get(this, "nobody"));
            return;
        }

        hero.busy();
        armor.charge -= chargeUse(hero);
        armor.updateQuickslot();

        int turns = TURNS + hero.pointsInTalent(Talent.LONGER_SONG);
        for (Mob mob : dancers) {
            mob.aggro(hero);
            Distracted.distract(mob, Distracted.Dancing.class, half(mob, turns));
        }
        Buff.detach(hero, Song.class);
        Buff.affect(hero, Song.class).start(turns, dancers);

        Sample.INSTANCE.play(Assets.Sounds.LULLABY);
        hero.sprite.centerEmitter().start(Speck.factory(Speck.NOTE), 0.3f, 5);
        hero.sprite.operate(hero.pos, () -> hero.sprite.idle());
        Invisibility.dispel();
        hero.spendAndNext(Actor.TICK);
    }

    /** Bosses only half as long. */
    private static int half(Char ch, int turns) {
        return Char.hasProp(ch, Char.Property.BOSS) ? (turns + 1) / 2 : turns;
    }

    @Override
    public int icon() {
        return HeroIcon.KAGOME_KAGOME;
    }

    @Override
    public Talent[] talents() {
        return new Talent[]{Talent.LONGER_SONG, Talent.DIZZY, Talent.CLUMSY, Talent.HEROIC_ENERGY};
    }

    /** The song, until she has to guess. */
    public static class Song extends Buff {

        private int turns;
        private int[] dancers = new int[0];

        {
            type = buffType.POSITIVE;
        }

        void start(int turns, ArrayList<Mob> dancers) {
            this.turns = turns;
            this.dancers = new int[dancers.size()];
            for (int i = 0; i < this.dancers.length; i++) {
                this.dancers[i] = dancers.get(i).id();
            }
        }

        private ArrayList<Char> dancers() {
            ArrayList<Char> alive = new ArrayList<>();
            for (int id : dancers) {
                Actor actor = Actor.findById(id);
                if (actor instanceof Mob && BallCurse.canHit((Char) actor)) alive.add((Char) actor);
            }
            return alive;
        }

        @Override
        public boolean act() {
            final Hero hero = (Hero) target;
            final ArrayList<Char> circle = dancers();
            spend(TICK);
            if (--turns > 0 && !circle.isEmpty()) {
                BuffIndicator.refreshHero();
                return true;
            }

            for (Char dancer : circle) {
                Buff.detach(dancer, Distracted.Dancing.class);
                Stopped.stop(dancer, Stopped.Dizzy.class, half(dancer, 1 + hero.pointsInTalent(Talent.DIZZY)));
            }
            if (circle.isEmpty() || !hero.isAlive()) {
                detach();
                return true;
            }

            //the turn goes on once she has guessed, and if the app gets closed before that she still can
            AnkiCheck.request(CheckKind.GUESS, result -> {
                detach();
                boolean right = AnkiCombat.answeredRight(result.skipped ? null : result);
                OniHooks.answered(right);
                BallBuff ball = BallBuff.of(hero);
                Char behind = Random.element(circle);
                if (right && ball != null && BallCurse.there(behind)) {
                    hero.sprite.showStatus(CharSprite.POSITIVE, Messages.get(this, "right"));
                    hero.sprite.turnTo(hero.pos, behind.pos);
                    ball.guessed(behind);
                } else {
                    hero.sprite.showStatus(CharSprite.NEGATIVE, Messages.get(this, "wrong"));
                }
                next();
            });
            return false;
        }

        @Override
        public int icon() {
            return BuffIndicator.DANCING;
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
        private static final String DANCERS = "dancers";

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put(TURNS, turns);
            bundle.put(DANCERS, dancers);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            turns = bundle.getInt(TURNS);
            dancers = bundle.getIntArray(DANCERS);
        }
    }
}
