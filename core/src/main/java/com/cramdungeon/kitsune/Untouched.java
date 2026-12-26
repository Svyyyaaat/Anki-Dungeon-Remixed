package com.cramdungeon.kitsune;

import com.cramdungeon.AnkiCheck;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Light;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.FlameParticle;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;

/**
 * The True Fox gets harder to hit, and hits better, with every right answer in a row.
 * At five she lights up. One wrong answer and it's all gone.
 *
 * <p>Without cards every hit of hers counts instead, twice, and it's gone once something hits her.
 * Missing or dodging only keeps it as it is.
 */
public class Untouched extends Buff {

    /** Right answers until she lights up, and as far as it goes without a talent. */
    static final int LIT = 5;
    private static final float PER_ANSWER = 0.15f;
    /** What a hit without a card is worth, in right answers: it's much easier to lose it all then. */
    private static final int PER_HIT = 2;
    /** Turns without a card (or a fight) until it starts to fade. */
    private static final int PATIENCE = 20;

    private int answers;
    private int idle;
    private boolean shining;

    {
        type = buffType.POSITIVE;
    }

    private static Untouched of(Char ch) {
        return ch instanceof Hero ? ch.buff(Untouched.class) : null;
    }

    static int max(Hero hero) {
        return LIT + hero.pointsInTalent(Talent.SHOWING_OFF);
    }

    /** An answer in a fight against {@code other}. */
    static void answered(Hero hero, Char other, boolean right) {
        if (!KitsuneHooks.counts(hero, other, 0)) return;
        if (right) {
            more(hero, 1);
        } else {
            gone(hero);
        }
    }

    // --- without cards

    /** She hit {@code enemy}. */
    static void hit(Hero hero, Char enemy) {
        if (KitsuneHooks.counts(hero, enemy, 0)) more(hero, PER_HIT);
    }

    /** She didn't dodge an attack. It doesn't matter whose. */
    static void touched(Hero hero) {
        gone(hero);
    }

    /** Someone missed, she or whoever attacked her. */
    static void stall(Hero hero) {
        final Untouched buff = of(hero);
        if (buff != null) buff.idle = 0;
    }

    // ---

    private static void gone(Hero hero) {
        final Untouched buff = of(hero);
        if (buff == null) return;
        hero.sprite.showStatus(CharSprite.NEGATIVE, Messages.get(Untouched.class, "gone"));
        buff.detach();
    }

    private static void more(Hero hero, int answers) {
        Untouched buff = of(hero);
        if (buff == null) buff = Buff.affect(hero, Untouched.class);
        buff.idle = 0;
        if (buff.answers < max(hero)) {
            buff.answers = Math.min(buff.answers + answers, max(hero));
            buff.shine();
            BuffIndicator.refreshHero();
        }
    }

    static float bonus(Char hero) {
        final Untouched buff = of(hero);
        return buff == null ? 1f : 1f + PER_ANSWER * buff.answers;
    }

    static boolean isLit(Char hero) {
        final Untouched buff = of(hero);
        return buff != null && buff.answers >= LIT;
    }

    // --- the light

    private void shine() {
        final boolean lit = answers >= LIT;
        if (lit) {
            //a torch may just have burned out, or she's on another floor
            final int distance = Math.max(Dungeon.level.viewDistance, Light.DISTANCE);
            if (target.viewDistance < distance) {
                target.viewDistance = distance;
                Dungeon.observe();
            }
        }
        if (lit == shining) return;
        shining = lit;
        if (target.sprite != null) fx(true);
        if (lit) {
            Sample.INSTANCE.play(Assets.Sounds.BURNING, 0.5f, 1.3f);
            if (target.sprite != null) target.sprite.showStatus(CharSprite.POSITIVE, Messages.get(this, "lit"));
        } else if (target.buff(Light.class) == null) {
            target.viewDistance = Dungeon.level.viewDistance;
            Dungeon.observe();
        }
    }

    @Override
    public void detach() {
        answers = 0;
        shine();
        super.detach();
    }

    @Override
    public void fx(boolean on) {
        if (on && shining) {
            target.sprite.add(CharSprite.State.ILLUMINATED);
        } else if (target.buff(Light.class) == null) {
            target.sprite.remove(CharSprite.State.ILLUMINATED);
        }
    }

    @Override
    public boolean act() {
        idle++;
        if (idle > PATIENCE) {
            answers--;
            if (answers <= 0) {
                detach();
                return true;
            }
            BuffIndicator.refreshHero();
        }
        shine();
        spend(TICK);
        return true;
    }

    // --- talents

    /** Someone attacked her while she's lit, and it doesn't matter if they hit. */
    static void dontTouch(Hero hero, Char attacker) {
        final int points = hero.pointsInTalent(Talent.DONT_TOUCH);
        if (points == 0 || !KitsuneHooks.isEnemy(attacker)) return;
        attacker.sprite.emitter().burst(FlameParticle.FACTORY, 5);
        if (Dungeon.level.adjacent(hero.pos, attacker.pos)) {
            KitsuneHooks.harm(attacker, 1 + 2 * points);
        } else {
            //it already used up this turn
            Buff.prolong(attacker, Blindness.class, points);
        }
    }

    /** Someone missed her, and may hit someone else instead. */
    static void missed(Hero hero, final Char attacker) {
        if (hero.subClass != HeroSubClass.TRUE_FOX) return;
        if (Random.Int(10) >= hero.pointsInTalent(Talent.MISSED_ME)) return;
        if (attacker.alignment != Char.Alignment.ENEMY) return;
        final Mob victim = KitsuneHooks.closest(hero, 2, attacker);
        if (victim == null) return;
        final int damage = attacker.damageRoll() - victim.drRoll();
        victim.sprite.showStatus(CharSprite.WARNING, Messages.get(Untouched.class, "oops"));
        Sample.INSTANCE.play(Assets.Sounds.HIT);
        KitsuneHooks.harm(victim, damage);
    }

    // --- as a buff

    @Override
    public int icon() {
        return BuffIndicator.UNTOUCHED;
    }

    @Override
    public float iconFadePercent() {
        final int max = target instanceof Hero ? max((Hero) target) : LIT;
        return Math.max(0, (max - answers) / (float) max);
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(AnkiCheck.withoutCards() ? percent(answers) : answers);
    }

    private static int percent(int answers) {
        return Math.round(PER_ANSWER * 100 * answers);
    }

    @Override
    public String desc() {
        final Hero hero = (Hero) target;
        String text = Messages.get(this, "desc", answers, percent(answers), max(hero), percent(max(hero)));
        return text + "\n\n" + Messages.get(this, answers >= LIT ? "is_lit" : "not_lit");
    }

    private static final String ANSWERS = "answers";
    private static final String IDLE = "idle";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(ANSWERS, answers);
        bundle.put(IDLE, idle);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        answers = bundle.getInt(ANSWERS);
        idle = bundle.getInt(IDLE);
        shining = answers >= LIT;
    }
}
