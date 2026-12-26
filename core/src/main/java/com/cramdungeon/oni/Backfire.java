package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bleeding;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Burning;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Ooze;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.Splash;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.BlastParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.FlameParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.LeafParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShadowParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SmokeParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SnowParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SparkParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfBlastWave;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;

/**
 * The curses when they go off on the Oni herself, because she picked up her ball and got its
 * card wrong, or had bad luck without cards. They hurt about as much as one or two hits of an enemy would.
 */
final class Backfire {

    /** Of her full health. */
    static final float HURTS = 0.15f;

    private static final int FLUNG = 3;
    private static final int HUNGRIER = 60;

    private Backfire() {
    }

    static void goOff(BallCurse curse, Hero hero) {
        if (curse == BallCurse.WONDROUS) {
            //any of the others
            do {
                curse = Random.element(BallCurse.values());
            } while (curse == BallCurse.WONDROUS);
        }
        hero.sprite.showStatus(CharSprite.NEGATIVE, curse.title());
        GLog.n(Messages.get(Backfire.class, "cursed", curse.title()));

        final int pos = hero.pos;
        switch (curse) {
            case FIRE:
                CellEmitter.get(pos).burst(FlameParticle.FACTORY, 8);
                Sample.INSTANCE.play(Assets.Sounds.BURNING);
                burn(hero, burning(hero));
                break;
            case SACRIFICIAL:
                CellEmitter.get(pos).burst(ShadowParticle.CURSE, 6);
                Sample.INSTANCE.play(Assets.Sounds.CURSED);
                bleed(hero, HURTS);
                break;
            case EXPLOSIVE:
                CellEmitter.center(pos).burst(BlastParticle.FACTORY, 30);
                CellEmitter.get(pos).burst(SmokeParticle.FACTORY, 4);
                Sample.INSTANCE.play(Assets.Sounds.BLAST);
                for (Char ch : around(hero)) {
                    ch.damage(Math.max(0, BallCurse.round(BallCurse.blast()) - ch.drRoll()), BallCurse.HARM);
                }
                hero.damage(Math.max(0, BallCurse.round(BallCurse.blastOnHer()) - hero.drRoll()), BallCurse.HARM);
                break;
            case CORROSION:
                Sample.INSTANCE.play(Assets.Sounds.DEBUFF);
                Splash.at(pos, 0x000000, 10);
                if (hero.buff(Ooze.class) == null) {
                    Ooze ooze = Buff.affect(hero, Ooze.class);
                    if (ooze.target != null) ooze.set(5f);
                }
                break;
            case STENCH:
                CellEmitter.get(pos).burst(Speck.factory(Speck.STENCH), 12);
                Sample.INSTANCE.play(Assets.Sounds.GAS);
                loseTurns(hero, 2, "cough");
                break;
            case POLARIZED:
                CellEmitter.center(pos).burst(SparkParticle.FACTORY, 12);
                Sample.INSTANCE.play(Assets.Sounds.LIGHTNING, 0.7f);
                hero.damage(Math.max(1, BallCurse.round(hero.HT * HURTS * Random.Float(0.75f, 1.25f))), BallCurse.HARM);
                break;
            case ANTI_ENTROPY:
                CellEmitter.get(pos).burst(FlameParticle.FACTORY, 6);
                Sample.INSTANCE.play(Assets.Sounds.SHATTER);
                for (int i : PathFinder.NEIGHBOURS8) {
                    if (!Dungeon.level.solid[pos + i]) CellEmitter.get(pos + i).burst(SnowParticle.FACTORY, 4);
                }
                for (Char ch : around(hero)) {
                    Buff.prolong(ch, Frost.class, Char.hasProp(ch, Char.Property.BOSS) ? 1.5f : 3f);
                }
                burn(hero, burning(hero));
                break;
            case DAZZLING:
                GameScene.flash(0x60FFFFFF);
                Sample.INSTANCE.play(Assets.Sounds.BLAST, 0.6f, 1.3f);
                Buff.prolong(hero, Blindness.class, 5f);
                break;
            case WAYWARD:
                Sample.INSTANCE.play(Assets.Sounds.DEBUFF);
                Buff.prolong(hero, Astray.class, Astray.TURNS);
                break;
            case BULK:
                Sample.INSTANCE.play(Assets.Sounds.DEGRADE);
                Buff.prolong(hero, Slow.class, 5f);
                break;
            case ANNOYING:
                hero.sprite.centerEmitter().start(Speck.factory(Speck.SCREAM), 0.3f, 3);
                Sample.INSTANCE.play(Assets.Sounds.MIMIC);
                hero.sprite.showStatus(CharSprite.WARNING, Messages.get(Backfire.class, "scream"));
                Invisibility.dispel();
                for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
                    mob.beckon(pos);
                }
                break;
            case METABOLISM:
                Sample.INSTANCE.play(Assets.Sounds.EAT, 0.8f, 1.2f);
                hero.sprite.showStatus(CharSprite.WARNING, Messages.get(Backfire.class, "growl"));
                Hunger hunger = hero.buff(Hunger.class);
                if (hunger != null) hunger.affectHunger(-HUNGRIER);
                break;
            case OVERGROWTH:
                CellEmitter.get(pos).burst(LeafParticle.GENERAL, 12);
                Sample.INSTANCE.play(Assets.Sounds.PLANT);
                overgrow(hero);
                break;
            case MULTIPLICITY:
                if (!company(hero)) loseTurns(hero, 1, "huh");
                break;
            case DISPLACEMENT:
            case DISPLACING:
                if (!ScrollOfTeleportation.teleportChar(hero)) loseTurns(hero, 1, "huh");
                break;
            case PRESSURIZED:
                WandOfBlastWave.BlastWave.blast(pos);
                Sample.INSTANCE.play(Assets.Sounds.PUFF);
                if (!fling(hero)) loseTurns(hero, 1, "huh");
                break;
            default:
                Sample.INSTANCE.play(Assets.Sounds.CHARMS);
                hero.sprite.centerEmitter().start(Speck.factory(Speck.HEART), 0.2f, 5);
                Char love = closest(hero);
                if (love == null) {
                    loseTurns(hero, 1, "huh");
                } else {
                    Buff.prolong(hero, Charm.class, 5f).object = love.id();
                }
                break;
        }
    }

    static int burning(Hero hero) {
        return 2 + hero.lvl / 10;
    }

    private static void burn(Hero hero, int turns) {
        Burning burning = Buff.affect(hero, Burning.class);
        if (burning.target != null) burning.reignite(hero, turns);
    }

    /** For {@code part} of her health in total. */
    private static void bleed(Hero hero, float part) {
        //each turn it's between half and all of what it was, that adds up to three times the start
        Buff.affect(hero, Bleeding.class).set(Math.max(1f, hero.HT * part / 3f), BallCurse.class);
    }

    private static void loseTurns(Hero hero, int turns, String why) {
        hero.sprite.showStatus(CharSprite.WARNING, Messages.get(Backfire.class, why));
        hero.spend(turns * Actor.TICK);
    }

    private static void overgrow(Hero hero) {
        switch (Random.Int(5)) {
            case 0:
                burn(hero, burning(hero));
                break;
            case 1:
                bleed(hero, HURTS);
                break;
            case 2:
                Buff.prolong(hero, Slow.class, 5f);
                break;
            case 3:
                Buff.prolong(hero, Blindness.class, 5f);
                break;
            default:
                loseTurns(hero, 2, "huh");
                break;
        }
    }

    /** Living enemies next to her. */
    private static ArrayList<Char> around(Hero hero) {
        ArrayList<Char> all = new ArrayList<>();
        for (int i : PathFinder.NEIGHBOURS8) {
            Char ch = Actor.findChar(hero.pos + i);
            if (ch != null && BallCurse.canFind(ch) && !BallCurse.immune(ch)) all.add(ch);
        }
        return all;
    }

    private static Char closest(Hero hero) {
        Char closest = null;
        for (Mob mob : Dungeon.level.mobs) {
            if (Dungeon.level.heroFOV[mob.pos] && BallCurse.canFind(mob) && (closest == null
                    || Dungeon.level.distance(hero.pos, mob.pos) < Dungeon.level.distance(hero.pos, closest.pos))) {
                closest = mob;
            }
        }
        return closest;
    }

    /** One of the monsters of this floor shows up next to her, with half health and worth nothing. */
    private static boolean company(Hero hero) {
        Mob mob = Dungeon.level.createMob();
        if (mob == null) return false;
        ArrayList<Integer> cells = BallCurse.room(hero.pos, Char.hasProp(mob, Char.Property.LARGE));
        if (cells.isEmpty()) return false;
        mob.HP = Math.max(1, mob.HT / 2);
        mob.maxLvl = -5;
        mob.pos = Random.element(cells);
        GameScene.add(mob, 1f);
        mob.aggro(hero);
        ScrollOfTeleportation.appear(mob, mob.pos);
        return true;
    }

    /** She flies off somewhere, but not into a hole. */
    private static boolean fling(Hero hero) {
        if (hero.rooted) return false;
        ArrayList<Ballistica> ways = new ArrayList<>();
        for (int i : PathFinder.NEIGHBOURS8) {
            Ballistica way = new Ballistica(hero.pos, hero.pos + i, Ballistica.MAGIC_BOLT);
            int far = Math.min(way.dist, FLUNG);
            if (far > 0 && Actor.findChar(way.path.get(far)) != null) far--;
            if (far > 0 && !Dungeon.level.pit[way.path.get(far)]) ways.add(way);
        }
        if (ways.isEmpty()) return false;
        WandOfBlastWave.throwChar(hero, Random.element(ways), FLUNG, false, true, BallCurse.HARM);
        return true;
    }
}
