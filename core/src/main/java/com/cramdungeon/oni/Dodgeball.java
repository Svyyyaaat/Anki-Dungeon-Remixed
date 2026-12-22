package com.cramdungeon.oni;

import com.cramdungeon.AnkiCombat;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MissileSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.HashMap;

/** The ball bounces from enemy to enemy, with another curse for each. */
public class Dodgeball extends ArmorAbility {

    static final int HITS = 3;
    static final int RANGE = 5;

    {
        baseChargeUse = 35f;
    }

    @Override
    public String targetingPrompt() {
        return Messages.get(this, "prompt");
    }

    @Override
    protected void activate(ClassArmor armor, Hero hero, Integer target) {
        if (target == null) return;

        final Char first = Actor.findChar(target);
        final BallBuff ball = BallBuff.of(hero);
        if (ball == null || !BallCurse.canHit(first) || !Dungeon.level.heroFOV[target]
                || new Ballistica(hero.pos, target, Ballistica.PROJECTILE).collisionPos != first.pos) {
            GLog.w(Messages.get(this, "no_target"));
            return;
        }
        if (hero.belongings.getItem(CursedBall.class) == null) {
            GLog.w(Messages.get(this, "no_ball"));
            return;
        }

        hero.busy();
        armor.charge -= chargeUse(hero);
        armor.updateQuickslot();

        ball.fetch();
        hero.sprite.zap(target);
        new Game(hero, ball).start(first);
    }

    /** One use of it, bounce by bounce. */
    private static class Game {

        private final Hero hero;
        private final BallBuff ball;
        private final HashMap<Char, Integer> hits = new HashMap<>();
        private int left = HITS;
        private int at;
        private Char last;

        Game(Hero hero, BallBuff ball) {
            this.hero = hero;
            this.ball = ball;
            left += hero.pointsInTalent(Talent.ONE_MORE);
            ball.startGame();
        }

        void start(Char first) {
            sound();
            missile().reset(hero.sprite, first.sprite, new CursedBall.Thrown(), () ->
                    AnkiCombat.exchange(hero, first, () -> {
                        boolean right = AnkiCombat.right(true);
                        Invisibility.dispel();
                        //she threw it at them, but nobody lets it bounce on
                        if (!right) left = 1;
                        hit(first, right);
                    }));
        }

        private int hits(Char ch) {
            Integer before = hits.get(ch);
            return before == null ? 0 : before;
        }

        private MissileSprite missile() {
            return (MissileSprite) hero.sprite.parent.recycle(MissileSprite.class);
        }

        private void sound() {
            Sample.INSTANCE.play(Assets.Sounds.MISS, 0.7f, 0.8f, 1.1f);
        }

        private void hit(Char enemy, boolean right) {
            left--;
            hits.put(enemy, hits(enemy) + 1);
            last = enemy;
            at = enemy.pos;
            Sample.INSTANCE.play(Assets.Sounds.HIT, 1f, Random.Float(0.87f, 1.15f));
            ball.bounce(enemy, 1f + 0.5f * hero.pointsInTalent(Talent.HARDER), right);

            if (enemy.isAlive() && !Char.hasProp(enemy, Char.Property.BOSS)
                    && Random.Float() < 0.1f * hero.pointsInTalent(Talent.YOURE_OUT)) {
                Distracted.distract(enemy, Distracted.WalkedOff.class, 5);
            }

            Char next = left > 0 ? next() : null;
            if (next == null) {
                missile().reset(at, hero.sprite, new CursedBall.Thrown(), () -> hero.spendAndNext(Actor.TICK));
                return;
            }
            sound();
            //the same one again: it comes back from the floor next to it
            Integer beside = next.pos == at ? Random.element(BallCurse.freeCells(at, false)) : null;
            missile().reset(beside != null ? beside : at, next.sprite, new CursedBall.Thrown(), () -> hit(next, true));
        }

        /** Whoever got hit least, then the closest. The same one twice in a row only if there's nobody else. */
        private Char next() {
            ArrayList<Char> best = new ArrayList<>();
            long bestScore = Long.MAX_VALUE;
            for (Mob mob : Dungeon.level.mobs) {
                int distance = Dungeon.level.distance(at, mob.pos);
                if (!BallCurse.canFind(mob) || distance > RANGE || !BallBuff.reaches(at, mob.pos)) continue;
                long score = 1000L * hits(mob) + (mob == last ? 100 : 0) + distance;
                if (score < bestScore) best.clear();
                if (score <= bestScore) {
                    bestScore = score;
                    best.add(mob);
                }
            }
            return Random.element(best);
        }
    }

    @Override
    public int icon() {
        return HeroIcon.DODGEBALL;
    }

    @Override
    public Talent[] talents() {
        return new Talent[]{Talent.ONE_MORE, Talent.HARDER, Talent.YOURE_OUT, Talent.HEROIC_ENERGY};
    }
}
