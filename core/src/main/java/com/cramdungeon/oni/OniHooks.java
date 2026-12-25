package com.cramdungeon.oni;

import com.cramdungeon.AnkiCombat;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.MirrorImage;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.PrismaticImage;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShadowParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.Gold;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.Ring;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfAccuracy;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfElements;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfEvasion;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfForce;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfFuror;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfHaste;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfMight;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfSharpshooting;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfTenacity;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfWealth;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Random;

import java.util.List;

/**
 * Where the game's own code calls into the Oni's. Everything here does nothing (and
 * changes nothing) for the other classes.
 */
public final class OniHooks {

    private OniHooks() {
    }

    public static boolean is(Char ch) {
        return ch instanceof Hero && ((Hero) ch).heroClass == HeroClass.ONI;
    }

    /** Runs something as soon as what's happening right now is over, still in the same turn. */
    static void later(Runnable effect) {
        Actor.add(new Actor() {
            {
                actPriority = VFX_PRIO;
            }

            @Override
            protected boolean act() {
                Actor.remove(this);
                if (Dungeon.hero != null && Dungeon.hero.isAlive()) effect.run();
                return true;
            }
        });
    }

    // --- cards

    public static void answered(boolean right) {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball != null) ball.answered(right);
    }

    // --- turns

    /** True if one of her tricks took up a mob's turn. */
    public static boolean tookTurn(Actor actor) {
        if (!(actor instanceof Mob)) return false;
        Mob mob = (Mob) actor;
        if (mob.paralysed > 0 || !mob.isAlive()) return false;

        for (Distracted distracted : mob.buffs(Distracted.class)) {
            if (Distracted.works(mob)) {
                distracted.turn(mob);
                return true;
            }
            //by now it's on her side, or on its throne
            distracted.detach();
        }
        if (mob.alignment != Char.Alignment.ENEMY) return false;
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball != null && ball.distracts(mob)) {
            mob.useTurn();
            return true;
        }
        return false;
    }

    /** Whether something keeps {@code actor} from acting this turn. */
    public static boolean stopped(Actor actor) {
        return actor instanceof Mob && ((Mob) actor).paralysed > 0;
    }

    /** And now that turn is over. */
    public static void skippedTurn(Actor actor) {
        Stopped.skipped((Char) actor);
    }

    /** Someone arrived on a tile. */
    public static void moved(Char ch) {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball != null && ch != Dungeon.hero) ball.walked(ch);
    }

    // --- the ball on the floor

    /** Her ball if it's lying at {@code cell}, else null. */
    public static Item ballAt(int cell) {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        return ball == null ? null : ball.at(cell);
    }

    /** She picks up what's under her. True if that was her ball: then the turn is taken care of. */
    public static boolean pickedUpBall(Hero hero) {
        BallBuff ball = BallBuff.of(hero);
        return ball != null && ball.pickUp();
    }

    public static void died(Mob mob) {
        if (mob.alignment != Char.Alignment.ENEMY) return;
        float wealth = Keeper.ring(mob, RingOfWealth.class);
        if (wealth > 0 && mob.EXP > 0 && Dungeon.hero.lvl <= mob.maxLvl + 2 && Random.Float() < 0.25f + 0.1f * wealth) {
            Dungeon.level.drop(new Gold().random(), mob.pos).sprite.drop();
        }
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball != null) ball.died(mob);
    }

    // --- fighting

    /** Multiplier for an attack's accuracy. */
    public static float accuracy(Char attacker) {
        float times = 1f;
        if (attacker.buff(Astray.class) != null) times *= Astray.ACCURACY;
        BallBuff ball = tagging(attacker);
        if (ball != null) times *= 1f - 0.15f * Dungeon.hero.pointsInTalent(Talent.BUTTERFINGERS);
        return times * Keeper.ring(attacker, RingOfAccuracy.class, 1 / 1.125f);
    }

    /** An attack hit something. */
    public static void landed(Char attacker) {
        if (attacker.buff(Astray.class) != null) Buff.detach(attacker, Astray.class);
    }

    /** Multiplier for how well {@code defender} dodges. */
    public static float evasion(Char defender) {
        return Keeper.ring(defender, RingOfEvasion.class, 1 / 1.125f);
    }

    /** Multiplier for what a weapon of {@code attacker} does. */
    public static float strength(Char attacker, Char defender) {
        return strength(attacker, defender,
                attacker == Dungeon.hero && Dungeon.hero.belongings.attackingWeapon() instanceof MissileWeapon);
    }

    static float strength(Char attacker, Char defender, boolean thrown) {
        float times = Keeper.ring(attacker, RingOfMight.class, 1 / 1.05f);
        if (thrown) times *= Keeper.ring(defender, RingOfSharpshooting.class, 1.15f);
        return times;
    }

    /** Smug: her hits are stronger the more answers in a row were right. */
    public static int streak(Char attacker, int damage) {
        BallBuff ball = attacker == Dungeon.hero ? BallBuff.of(attacker) : null;
        int points = ball == null ? 0 : Dungeon.hero.pointsInTalent(Talent.SMUG);
        return points == 0 ? damage : BallCurse.round(damage * (1f + 0.02f * points * ball.streak()));
    }

    /** Multiplier for the armor of {@code defender}. */
    public static float armor(Char defender) {
        return Keeper.ring(defender, RingOfForce.class, 0.85f);
    }

    /** Multiplier for any damage a mob takes. */
    public static float damageTaken(Char victim, Object source) {
        if (victim == Dungeon.hero || victim.alignment != Char.Alignment.ENEMY) return 1f;
        float times = 1f;
        if (tagging(victim) != null) times *= 1f + 0.1f * Dungeon.hero.pointsInTalent(Talent.PILE_UP);
        float tenacity = Keeper.ring(victim, RingOfTenacity.class);
        if (tenacity > 0) {
            times *= Math.pow(0.85, -tenacity * (victim.HT - victim.HP) / victim.HT);
        }
        if (source == BallCurse.HARM || RingOfElements.RESISTS.contains(source.getClass())) {
            times *= Keeper.ring(victim, RingOfElements.class, 1.15f);
        }
        return times;
    }

    /** Multiplier for how long an attack of a mob takes. */
    public static float attackDelay(Char attacker) {
        return Keeper.ring(attacker, RingOfFuror.class, 1.0905f);
    }

    public static float speed(Char ch) {
        return ch == Dungeon.hero ? 1f : Keeper.ring(ch, RingOfHaste.class, 1 / 1.175f);
    }

    private static BallBuff tagging(Char ch) {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        return ball != null && ball.tagged() == ch ? ball : null;
    }

    /** Extra damage for a hit of hers. */
    public static int hitBonus(Hero hero, Char enemy) {
        BallBuff ball = BallBuff.of(hero);
        if (ball == null || !hero.hasTalent(Talent.KICK_THEM)
                || hero.belongings.attackingWeapon() instanceof CursedBall.Thrown) {
            return 0;
        }
        return ball.kick(enemy);
    }

    /** What's left of the damage a hero is about to take. */
    public static int protect(Hero hero, int damage, Object source) {
        if (damage <= 0 || !Keeper.is(hero) || source instanceof Hunger) return damage;
        return BallCurse.round(damage * Keeper.damageTaken(hero));
    }

    /** A hero lost health. */
    public static void hurt(Hero hero, int lost, Object source) {
        final int points = hero.pointsInTalent(Talent.GRUDGE);
        if (points == 0 || lost <= 0) return;
        final Char attacker = source instanceof Char ? (Char) source : AnkiCombat.attackerOf(hero);
        if (attacker == null || attacker == hero || tagging(attacker) == null) return;

        final int damage = BallCurse.round(lost * 0.25f * points);
        if (damage <= 0) return;
        later(() -> {
            if (BallCurse.there(attacker)) AnkiCombat.flat(() -> attacker.damage(damage, BallCurse.HARM));
        });
    }

    // --- what she wears

    /** Whether the curses of what {@code owner} wears leave them alone. Her images fight with what she wears. */
    public static boolean keepsCurses(Char owner) {
        return Keeper.is(owner)
                || (owner instanceof MirrorImage || owner instanceof PrismaticImage) && Keeper.is(Dungeon.hero);
    }

    /** Whether Curse Infusion adds no levels to what the hero wears. */
    public static boolean noInfusionLevels() {
        return Keeper.is(Dungeon.hero);
    }

    /** What the description of something cursed she's wearing says, instead of that she can't take it off. */
    public static String cursedWorn(Item item, Class<?> type) {
        if (!is(Dungeon.hero)) return Messages.get(type, "cursed_worn");
        if (!Keeper.is(Dungeon.hero)) return Messages.get(OniHooks.class, "cursed_worn");
        if (item instanceof Ring) {
            return Messages.get(OniHooks.class, "kept_ring")
                    + (((Ring) item).isKnown() ? "\n" + Keeper.jewelry((Ring) item) : " ???");
        }
        return Messages.get(OniHooks.class, Keeper.infused(item) ? "kept_infused" : "kept_worn");
    }

    /** What happens when a hero puts on something cursed. {@code usual} is that they can't take it off again. */
    public static String equipCursed(Hero hero, String usual) {
        return is(hero) ? Messages.get(OniHooks.class, "equip_cursed") : usual;
    }

    /** She put something on. */
    public static void equipped(Hero hero, Item item) {
        if (!is(hero)) return;
        if (item instanceof Artifact && Keeper.is(hero)) keep((Artifact) item);

        final BallCurse curse = BallCurse.of(item);
        final CursedBall ball = hero.belongings.getItem(CursedBall.class);
        if (curse == null || ball == null || ball.knows(curse)) return;

        if (!ball.full()) {
            learn(hero, ball, curse, null);
        } else {
            ShatteredPixelDungeon.runOnRenderThread(() -> GameScene.show(new WndForget(hero, ball, curse)));
        }
    }

    private static void learn(Hero hero, CursedBall ball, BallCurse curse, BallCurse forget) {
        ball.learn(curse, forget);
        Sample.INSTANCE.play(Assets.Sounds.CURSED);
        if (hero.sprite != null) {
            hero.sprite.emitter().burst(ShadowParticle.CURSE, 6);
        }
        GLog.p(Messages.get(OniHooks.class, "learned", curse.title()));
    }

    /** The ball is full: which curse should it forget? */
    private static class WndForget extends WndOptions {

        private final Hero hero;
        private final CursedBall ball;
        private final BallCurse curse;

        WndForget(Hero hero, CursedBall ball, BallCurse curse) {
            super(new ItemSprite(ball), Messages.titleCase(ball.name()),
                    Messages.get(OniHooks.class, "full", curse.title(), curse.desc()), options(ball));
            this.hero = hero;
            this.ball = ball;
            this.curse = curse;
        }

        private static String[] options(CursedBall ball) {
            List<BallCurse> curses = ball.curses();
            String[] options = new String[curses.size() + 1];
            for (int i = 0; i < curses.size(); i++) {
                options[i] = Messages.get(OniHooks.class, "forget", curses.get(i).title());
            }
            options[curses.size()] = Messages.get(OniHooks.class, "forget_none");
            return options;
        }

        @Override
        protected void onSelect(int index) {
            if (index < ball.curses().size()) learn(hero, ball, curse, ball.curses().get(index));
        }

        @Override
        protected boolean hasInfo(int index) {
            //the window is laid out before the fields are set
            return index < CursedBall.SLOTS;
        }

        @Override
        protected void onInfo(int index) {
            BallCurse known = ball.curses().get(index);
            GameScene.show(new WndTitledMessage(known.icon(), known.title(), known.desc()));
        }
    }

    /** A cursed artifact simply works for the Keeper, until she takes it off. */
    private static void keep(Artifact artifact) {
        if (artifact.cursed) {
            artifact.cursed = false;
            artifact.keptCurse = true;
        }
    }

    public static void unequipped(Artifact artifact) {
        if (artifact.keptCurse) {
            artifact.keptCurse = false;
            artifact.cursed = true;
        }
    }

    /** She just became one of her subclasses. */
    public static void choseSubclass(Hero hero) {
        if (hero.subClass != HeroSubClass.KEEPER) return;
        for (Item item : new Item[]{hero.belongings.artifact, hero.belongings.misc}) {
            if (item instanceof Artifact) keep((Artifact) item);
        }
        //a cursed ring of might no longer takes health from her
        hero.updateHT(false);
        Item.updateQuickslot();
    }

    // --- eating, reading, arriving

    public static void ate(Hero hero) {
        if (hero.hasTalent(Talent.COMFORT_FOOD)) {
            Buff.affect(hero, ThrowBonus.ComfortFood.class).set(3);
        }
        BallBuff ball = BallBuff.of(hero);
        if (ball != null && hero.hasTalent(Talent.QUICK_BITE)) {
            ball.hurry(hero.pointsInTalent(Talent.QUICK_BITE) > 1);
        }
    }

    public static void read(Hero hero) {
        if (hero.hasTalent(Talent.MISREAD)) {
            Buff.affect(hero, ThrowBonus.Misread.class).set(1 + hero.pointsInTalent(Talent.MISREAD));
        }
    }

    /** She got to a floor, or the talent for that. */
    /** For the vault everything a hero has is put away, and given back later. */
    public static void packed(Hero hero) {
        BallBuff ball = BallBuff.of(hero);
        if (ball != null) ball.packed();
    }

    public static void arrived() {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball != null) ball.sniff();
    }
}
