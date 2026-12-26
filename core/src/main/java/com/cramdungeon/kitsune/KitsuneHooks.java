package com.cramdungeon.kitsune;

import com.cramdungeon.AnkiCombat;
import com.cramdungeon.CheckResult;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AscensionChallenge;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bleeding;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bless;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Burning;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Chill;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Corrosion;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Levitation;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Ooze;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Regeneration;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Roots;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Monk;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.effects.Lightning;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.Splash;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.CursedWand;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfBlastWave;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.enchantments.Shocking;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MissileSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.TenguSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.BArray;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;

/**
 * Where the game's own code calls into the Kitsune's. Everything here does nothing (and
 * changes nothing) for the other classes.
 */
public final class KitsuneHooks {

    /** Turns a charge of the tail lasts. */
    private static final float TURNS = 12;

    private KitsuneHooks() {
    }

    public static boolean is(Char ch) {
        return ch instanceof Hero && ((Hero) ch).heroClass == HeroClass.KITSUNE;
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

    static int round(float number) {
        return (int) number + (Random.Float() < number - (int) number ? 1 : 0);
    }

    /** Something her tricks work on. */
    static boolean isTarget(Char ch) {
        return ch != null && ch != Dungeon.hero && ch.isAlive() && ch.alignment != Char.Alignment.ALLY
                && !Char.hasProp(ch, Char.Property.OBJECT);
    }

    /** An enemy that's still there. */
    static boolean isEnemy(Char ch) {
        return ch != null && ch.isAlive() && ch.alignment == Char.Alignment.ENEMY && Actor.chars().contains(ch);
    }

    /** A hit by something, not acid, gas, hunger or something else that takes a while. */
    static boolean isHit(Object source) {
        return !(source instanceof Buff) && !(source instanceof Blob);
    }

    /** The closest enemy that {@code near} can see, other than {@code except}, or null. */
    static Mob closest(Char near, int range, Char except) {
        ArrayList<Mob> best = new ArrayList<>();
        int distance = range;
        for (Mob mob : Dungeon.level.mobs) {
            if (mob == except || mob == near || !isEnemy(mob) || !Dungeon.level.heroFOV[mob.pos]
                    || mob.isInvulnerable(KitsuneHooks.class)) continue;
            int d = Dungeon.level.distance(near.pos, mob.pos);
            if (d > distance) continue;
            if (d < distance) best.clear();
            distance = d;
            best.add(mob);
        }
        return Random.element(best);
    }

    static ArrayList<Mob> visibleEnemies() {
        ArrayList<Mob> visible = new ArrayList<>();
        for (Mob mob : Dungeon.level.mobs) {
            if (isEnemy(mob) && Dungeon.level.heroFOV[mob.pos]) visible.add(mob);
        }
        return visible;
    }

    // --- tails

    /** One more for the subclass, one more for the ability. */
    public static void countTails(Hero hero) {
        if (!is(hero)) return;
        hero.tails = 1 + (hero.subClass != HeroSubClass.NONE ? 1 : 0) + (hero.armorAbility != null ? 1 : 0);
        final Tail tail = Tail.of(hero);
        if (tail != null) tail.forget(hero.tails);
    }

    /** One of the level 21 abilities is on, the tails have to wait. */
    static boolean busy(Hero hero) {
        return hero.buff(BossFace.Boss.class) != null || hero.buff(RealShape.Goddess.class) != null;
    }

    static float turnsPerCharge(Hero hero) {
        return hero.hasTalent(Talent.LONG_TAIL) ? TURNS + 3 * hero.pointsInTalent(Talent.LONG_TAIL) : TURNS;
    }

    /** For the vault everything a hero has is put away, and given back later. */
    public static void packed(Hero hero) {
        if (!is(hero)) return;
        Buff.detach(hero, Shifted.class);
    }

    /** She just turned into something. True if others have to move now. */
    static boolean changed(Hero hero, Shifted form) {
        int shield = 0;
        if (hero.hasTalent(Talent.FLUFFY)) shield += 1 + hero.pointsInTalent(Talent.FLUFFY);

        if (hero.hasTalent(Talent.SHED_SKIN)) {
            Buff.detach(hero, Burning.class);
            Buff.detach(hero, Ooze.class);
            Buff.detach(hero, Corrosion.class);
            Buff.detach(hero, Roots.class);
            if (hero.pointsInTalent(Talent.SHED_SKIN) > 1) {
                Buff.detach(hero, Poison.class);
                Buff.detach(hero, Bleeding.class);
                Buff.detach(hero, Cripple.class);
                Buff.detach(hero, Slow.class);
                Buff.detach(hero, Chill.class);
            }
        }

        final Tail tail = Tail.of(hero);
        final boolean isNew = tail != null && tail.newHere(form.shapes());
        if (isNew && hero.hasTalent(Talent.NEW_LOOK)) form.extend(6 * hero.pointsInTalent(Talent.NEW_LOOK));
        final Offering offering = hero.buff(Offering.class);
        if (offering != null) {
            form.extend(offering.turns());
            offering.detach();
        }

        final boolean slapped = hero.hasTalent(Talent.TAIL_SLAP) && slap(hero, hero.pointsInTalent(Talent.TAIL_SLAP));

        if (form.mixed()) {
            if (hero.hasTalent(Talent.EWW)) {
                Mob closest = null;
                for (Mob mob : visibleEnemies()) {
                    if (mob.buff(Eww.class) == null && !mob.isImmune(Terror.class) && (closest == null
                            || Dungeon.level.distance(hero.pos, mob.pos) < Dungeon.level.distance(hero.pos, closest.pos))) {
                        closest = mob;
                    }
                }
                if (closest != null) {
                    Buff.affect(closest, Eww.class);
                    Buff.affect(closest, Terror.class, 1 + hero.pointsInTalent(Talent.EWW)).object = hero.id();
                    closest.sprite.showStatus(CharSprite.WARNING, Messages.get(Eww.class, "eww"));
                }
            }
            if (hero.hasTalent(Talent.EXTRA_PADDING)) {
                shield += Math.round(hero.HT * 0.04f * hero.pointsInTalent(Talent.EXTRA_PADDING));
            }
        }
        if (shield > 0) {
            Buff.affect(hero, Barrier.class).setShield(shield);
            hero.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(shield), FloatingText.SHIELDING);
        }
        return slapped;
    }

    private static boolean slap(Hero hero, int tiles) {
        boolean hit = false;
        for (int i : PathFinder.NEIGHBOURS8) {
            final Char ch = Actor.findChar(hero.pos + i);
            if (!isEnemy(ch)) continue;
            knock(ch, i, tiles);
            hit = true;
        }
        if (hit) Sample.INSTANCE.play(Assets.Sounds.BLAST, 0.6f, 1.4f);
        return hit;
    }

    /** Knocks {@code ch} back that many tiles in a direction. It doesn't get hurt by that. */
    static void knock(Char ch, int direction, int tiles) {
        Ballistica path = new Ballistica(ch.pos, ch.pos + direction, Ballistica.MAGIC_BOLT);
        WandOfBlastWave.throwChar(ch, path, tiles, false, false, KitsuneHooks.class);
    }

    /** She disgusted this one once, that doesn't work again. */
    public static class Eww extends Buff {
        {
            revivePersists = true;
        }
    }

    /** She hit this one already, as a gnoll. */
    public static class Greeted extends Buff {
        {
            revivePersists = true;
        }
    }

    /**
     * If a fight with {@code other} is worth something. Only what she has outleveled isn't, by more
     * than {@code levels}, and on the way back up that would be everything.
     */
    static boolean counts(Hero hero, Char other, int levels) {
        if (!(other instanceof Mob)) return false;
        if (Char.hasProp(other, Char.Property.BOSS) || Char.hasProp(other, Char.Property.MINIBOSS)
                || Char.hasProp(other, Char.Property.BOSS_MINION)
                || hero.buff(AscensionChallenge.class) != null) {
            return true;
        }
        //no level of its own: ripper demons, wraiths, mimics, the vault's and the blacksmith's monsters...
        final int max = ((Mob) other).maxLvl;
        return max <= 0 || max >= Hero.MAX_LEVEL - 1 || hero.lvl <= max + levels;
    }

    // --- killing

    /** A mob died. {@code cause} is what its last damage came from. */
    public static void died(Mob mob, Object cause) {
        final Hero hero = Dungeon.hero;
        if (!is(hero) || mob.alignment != Char.Alignment.ENEMY) return;
        if (cause instanceof Char ? cause != hero : !Dungeon.level.heroFOV[mob.pos]) return;

        final Tail tail = Tail.of(hero);
        if (tail == null) return;
        final Shape shape = Shape.of(mob);
        if (shape != null) tail.remember(shape, hero.tails);

        final Shifted form = Shifted.of(hero);
        if (form != null && form.mixed() && hero.hasTalent(Talent.NOTHING_TO_WASTE)
                && Regeneration.regenOn() //like the tail itself, so that nobody farms the minions of a boss
                && counts(hero, mob, 2)) {
            tail.refill(0.05f + 0.15f * hero.pointsInTalent(Talent.NOTHING_TO_WASTE));
        }
    }

    /** Multiplier for how likely a monster drops something. */
    public static float loot(Hero hero) {
        return Shifted.can(hero, Power.LUCKIEST) ? 2f
                : Shifted.can(hero, Power.LUCKIER) ? 1.75f
                : Shifted.can(hero, Power.LUCKY) ? 1.5f : 1f;
    }

    /** The extra items she finds are as good as with a ring of wealth of this level. */
    public static int wealth(Char ch) {
        return Shifted.can(ch, Power.LUCKIEST) ? 4
                : Shifted.can(ch, Power.LUCKIER) ? 3
                : Shifted.can(ch, Power.LUCKY) ? 2 : 0;
    }

    // --- equipment

    /** How many levels better {@code item} is than it should be. */
    public static int extraLevel(Item item) {
        final Hero hero = Dungeon.hero;
        return Shifted.can(hero, Power.FINE_GEAR) && item.isEquipped(hero) ? 1 : 0;
    }

    // --- cards

    /** An exchange with the hero is about to be resolved. {@code result} is null if there was no card to ask. */
    public static void answered(Char attacker, Char defender, CheckResult result, boolean right) {
        final Hero hero = Dungeon.hero;
        if (!is(hero) || result == CheckResult.NEW_CARD) return;

        //what's free neither helps nor hurts, and without a card it's the hits that count, see landed
        if (hero.subClass == HeroSubClass.TRUE_FOX && result != null && !result.skipped && !result.momentum) {
            Untouched.answered(hero, attacker == hero ? defender : attacker, right);
        }
        final RealShape.Goddess goddess = hero.buff(RealShape.Goddess.class);
        if (goddess != null && right) goddess.answered();
    }

    /** And now it's over. {@code lit} is whether {@code defender} was shining when it started. */
    public static void resolved(Char attacker, Char defender, boolean lit) {
        final Hero hero = Dungeon.hero;
        if (defender != hero || attacker == hero || !is(hero) || !hero.isAlive()) return;
        if (lit) Untouched.dontTouch(hero, attacker);
    }

    // --- being noticed

    public static float stealth(Char ch) {
        return Shifted.can(ch, Power.SNEAKY) ? 3f : 0f;
    }

    /** Whether golden bees think that this is one of them. */
    public static boolean sameHive(Char ch) {
        return ch instanceof Friend.Bee || Shifted.can(ch, Power.HIVE);
    }

    /** She did something that ends invisibility. */
    public static void dispel(Char ch) {
        final Shifted form = Shifted.of(ch);
        if (form != null) form.appear();
    }

    /** Whether a monster that's awake can see her from where it is now. */
    static boolean isSeen(Hero hero) {
        final boolean[] sees = new boolean[Dungeon.level.length()];
        for (Mob mob : Dungeon.level.mobs) {
            if (!isEnemy(mob) || mob.state == mob.SLEEPING || mob.state == mob.PASSIVE
                    || Dungeon.level.distance(mob.pos, hero.pos) > mob.viewDistance) continue;
            Dungeon.level.updateFieldOfView(mob, sees);
            if (sees[hero.pos]) return true;
        }
        return false;
    }

    /** Whether sleeping monsters don't hear her at all. */
    public static boolean silent(Char ch) {
        return Shifted.can(ch, Power.SNEAKY);
    }

    /** How far she smells {@code mob}. */
    public static int smells(Hero hero, Mob mob) {
        if (!hero.hasTalent(Talent.FAMILIAR_SMELL)) return 0;
        final Tail tail = Tail.of(hero);
        if (tail == null || mob.alignment != Char.Alignment.ENEMY) return 0;
        return tail.memory().contains(Shape.of(mob)) ? 6 * hero.pointsInTalent(Talent.FAMILIAR_SMELL) : 0;
    }

    public static boolean canSmell(Hero hero) {
        return is(hero) && hero.hasTalent(Talent.FAMILIAR_SMELL);
    }

    /** Whether she's shining like a torch. */
    public static boolean lit(Char hero) {
        return Untouched.isLit(hero);
    }

    // --- moving

    public static float speed(Char ch) {
        return Shifted.can(ch, Power.FAST) ? 1.5f : 1f;
    }

    public static float attackSpeed(Char ch) {
        return Shifted.can(ch, Power.FAST) ? 1.2f : 1f;
    }

    /** Whether something other than levitation keeps her in the air. */
    public static boolean flies(Char ch) {
        return Shifted.can(ch, Power.FLY);
    }

    /** Whether she's in the air now, but not anymore in that many turns. */
    public static boolean landsWithin(Hero hero, float turns) {
        final Levitation levitation = hero.buff(Levitation.class);
        final boolean ends = levitation != null && levitation.detachesWithinDelay(turns);
        if (!flies(hero)) return ends;
        return (levitation == null || ends) && hero.buff(Shifted.class).landsWithin(turns);
    }

    /** Whether she can go into that cell even though it's solid. */
    public static boolean fliesInto(Hero hero, int cell) {
        return Dungeon.level.map[cell] == Terrain.MINE_CRYSTAL && Shifted.can(hero, Power.CRYSTAL);
    }

    /** She jumps down on purpose. */
    public static void jumpsDown(Hero hero) {
        if (flies(hero)) hero.buff(Shifted.class).drop();
    }

    // --- fighting

    public static boolean canReach(Hero hero, Char enemy) {
        if (hitsFromAfar(hero) && seesFromAfar(hero, enemy)) return true;
        final Shifted form = Shifted.of(hero);
        if (form == null) return false;
        if (form.has(Power.REACH)) {
            //one tile further than the weapon, around corners too
            final int range = 1 + (hero.belongings.attackingWeapon() == null ? 1
                    : hero.belongings.attackingWeapon().reachFactor(hero));
            if (Dungeon.level.distance(hero.pos, enemy.pos) > range) return false;
            boolean[] passable = BArray.not(Dungeon.level.solid, null);
            for (Char ch : Actor.chars()) {
                if (ch != hero) passable[ch.pos] = false;
            }
            PathFinder.buildDistanceMap(enemy.pos, passable, range);
            return PathFinder.distance[hero.pos] <= range;
        }
        return false;
    }

    private static boolean hitsFromAfar(Hero hero) {
        return Shifted.can(hero, Power.STING) || BossFace.isTengu(hero);
    }

    private static boolean seesFromAfar(Hero hero, Char enemy) {
        return !Dungeon.level.adjacent(hero.pos, enemy.pos) && Dungeon.level.heroFOV[enemy.pos]
                && new Ballistica(hero.pos, enemy.pos, Ballistica.PROJECTILE).collisionPos == enemy.pos;
    }

    /** Whether something is too close for a scorpion's tail. */
    public static boolean tooClose(Hero hero, Char enemy) {
        return Shifted.can(hero, Power.STING) && Dungeon.level.adjacent(hero.pos, enemy.pos);
    }

    /** Same as above, and she says so. */
    public static boolean refuses(Hero hero, Char enemy) {
        if (!tooClose(hero, enemy)) return false;
        GLog.w(Messages.get(KitsuneHooks.class, "too_close"));
        return true;
    }

    /** Her swing is over. Hits from afar have to get there first. */
    public static void swing(Hero hero, Char enemy, Runnable land) {
        if (enemy == null || !hitsFromAfar(hero) || Dungeon.level.adjacent(hero.pos, enemy.pos)) {
            land.run();
            return;
        }
        ((MissileSprite) hero.sprite.parent.recycle(MissileSprite.class)).reset(hero.sprite, enemy.sprite,
                BossFace.isTengu(hero) ? new TenguSprite.TenguShuriken() : new Sting(), land::run);
    }

    private static class Sting extends Item {
        {
            image = ItemSpriteSheet.FISHING_SPEAR;
        }
    }

    /** Multiplier for how well {@code attacker} hits. */
    public static float accuracy(Char attacker) {
        return attacker == Dungeon.hero ? Untouched.bonus(attacker) : 1f;
    }

    /** Multiplier for how well {@code defender} dodges. */
    public static float evasion(Char defender) {
        if (defender != Dungeon.hero) return 1f;
        return Untouched.bonus(defender) * (Shifted.can(defender, Power.DODGE) ? 1.5f : 1f)
                * (Shifted.can(defender, Power.FAST) ? 1.2f : 1f);
    }

    private static boolean blocked;

    /** Whether she blocks this hit completely. */
    public static boolean blocks(Char defender, boolean magic) {
        final Shifted form = magic ? null : Shifted.of(defender);
        blocked = form != null && form.block();
        return blocked;
    }

    /** Whether an attack goes right through her. */
    public static boolean goesThrough(Char defender) {
        return Shifted.can(defender, Power.GHOSTLY) && Random.Float() < 0.6f;
    }

    /** What's shown when she wasn't hit, or null for the usual thing. */
    public static String defenseVerb(Hero hero) {
        if (!blocked || !is(hero)) return null;
        blocked = false;
        Sample.INSTANCE.play(Assets.Sounds.HIT_PARRY, 1, Random.Float(0.96f, 1.05f));
        return Messages.get(Monk.class, "parried");
    }

    /** An attack on someone hit. Wands don't get here, they can't miss. */
    public static void landed(Char attacker, Char defender) {
        final Hero hero = Dungeon.hero;
        if (!is(hero) || hero.subClass != HeroSubClass.TRUE_FOX || !AnkiCombat.withoutCard()) return;
        if (defender == hero) {
            Untouched.touched(hero);
        } else if (attacker == hero && defender.alignment != Char.Alignment.ALLY) {
            Untouched.hit(hero, defender);
        }
    }

    /** An attack on someone missed. */
    public static void missed(Char attacker, Char defender) {
        if ((attacker == Dungeon.hero || defender == Dungeon.hero) && is(Dungeon.hero) && AnkiCombat.withoutCard()) {
            Untouched.stall(Dungeon.hero);
        }
        if (defender == Dungeon.hero && is(defender)) Untouched.missed((Hero) defender, attacker);
    }

    /** Multiplier for what a hit of hers does. */
    public static float strength(Char attacker, Char enemy) {
        if (attacker != Dungeon.hero || !is(attacker)) return 1f;
        final Hero hero = (Hero) attacker;
        final Shifted form = Shifted.of(hero);
        float times = 1f;
        if (form != null) {
            if (form.has(Power.FIRST_HIT) && enemy.buff(Greeted.class) == null) {
                Buff.affect(enemy, Greeted.class);
                times *= 1.25f;
            }
            if (form.has(Power.SNEAKY) && enemy instanceof Mob && ((Mob) enemy).surprisedBy(hero)) times *= 1.5f;
            if (form.has(Power.RAGE) && raging(hero)) times *= 1.5f;
            if (form.has(Power.STING) && !(hero.belongings.attackingWeapon() instanceof MissileWeapon)) times *= 0.75f;
        }
        final BossFace.Boss boss = hero.buff(BossFace.Boss.class);
        if (boss != null) times *= boss.strength();
        return times;
    }

    private static boolean raging(Hero hero) {
        return hero.HP * 3 < hero.HT;
    }

    /** Extra damage for a hit of hers. */
    public static int hitBonus(Hero hero) {
        final Shifted form = Shifted.of(hero);
        if (form == null || !form.surprise || !hero.hasTalent(Talent.SURPRISE)) return 0;
        form.surprise = false;
        return 1 + hero.pointsInTalent(Talent.SURPRISE);
    }

    /** She hit something with her weapon. */
    public static void hit(final Hero hero, final Char enemy, final int damage) {
        if (!is(hero) || enemy == hero) return;
        final BossFace.Boss boss = hero.buff(BossFace.Boss.class);
        if (boss != null) boss.hit(enemy, damage);

        final Shifted form = Shifted.of(hero);
        if (form == null) return;
        if (form.has(Power.BLEED)) Buff.affect(enemy, Bleeding.class).set(1 + damage / 10f);
        if (form.has(Power.ACID)) acid(enemy);
        drain(hero, form, damage);
        if (form.has(Power.CHARM) && Random.Int(3) == 0) {
            Charm charm = Buff.affect(enemy, Charm.class, Charm.DURATION / 2f);
            if (charm != null) {
                charm.object = hero.id();
                //the rest of this hit
                charm.ignoreNextHit = true;
            }
            if (enemy.sprite.visible) enemy.sprite.centerEmitter().start(Speck.factory(Speck.HEART), 0.2f, 5);
        }
        if (form.has(Power.FIRE) && Random.Int(2) == 0 && !Dungeon.level.water[enemy.pos]) {
            Buff.affect(enemy, Burning.class).reignite(enemy);
            if (enemy.sprite.visible) Splash.at(enemy.sprite.center(), 0xFFFFBB33, 5);
        }
        if (form.has(Power.COLD) && Random.Int(2) == 0) {
            Buff.prolong(enemy, Chill.class, 5f);
            if (enemy.sprite.visible) Splash.at(enemy.sprite.center(), 0xFF8EE3FF, 5);
        }
        if (form.has(Power.SHOCK) && Random.Int(2) == 0) shock(hero, enemy, damage);
        if (form.has(Power.CHAOS) && Random.Int(2) == 0) {
            final int cell = enemy.pos;
            later(() -> {
                Ballistica aim = new Ballistica(hero.pos, cell, Ballistica.STOP_TARGET);
                CursedWand.randomValidEffect(null, hero, aim, false).effect(null, hero, aim, false);
            });
        }
    }

    private static void acid(Char enemy) {
        final Ooze ooze = enemy.buff(Ooze.class);
        if (ooze == null) {
            Buff.affect(enemy, Ooze.class).set(5f);
        } else {
            ooze.extend(2f);
        }
    }

    /** A bat heals from whatever damage she deals. */
    static void drain(Hero hero, Shifted form, int damage) {
        if (form == null || !form.has(Power.DRAIN)) return;
        final int heal = Math.min(round(damage / 10f), hero.HT - hero.HP);
        if (heal <= 0) return;
        hero.HP += heal;
        hero.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(heal), FloatingText.HEALING);
    }

    private static void shock(Hero hero, Char enemy, int damage) {
        ArrayList<Char> affected = new ArrayList<>();
        ArrayList<Lightning.Arc> arcs = new ArrayList<>();
        Shocking.arc(hero, enemy, 2, affected, arcs);
        affected.remove(enemy);
        affected.remove(hero);
        if (!arcs.isEmpty()) {
            hero.sprite.parent.addToFront(new Lightning(arcs, null));
            Sample.INSTANCE.play(Assets.Sounds.LIGHTNING);
        }
        for (Char ch : affected) {
            if (ch.alignment != Char.Alignment.ALLY) ch.damage(Math.round(damage * 0.4f), new Shocking());
        }
    }

    // --- being hit

    /** Extra armor. */
    public static int armor(Hero hero) {
        if (!Shifted.can(hero, Power.SHELL)) return 0;
        return Random.NormalIntRange(1 + hero.lvl / 5, 2 + hero.lvl / 2);
    }

    /** What's left of the damage a hero is about to take. */
    public static int protect(Hero hero, int damage, Object source) {
        if (damage <= 0 || !is(hero) || source instanceof Hunger) return damage;
        final boolean hit = isHit(source);

        final BossFace.Boss boss = hero.buff(BossFace.Boss.class);
        if (boss != null && hit) damage = boss.protect(damage);

        if (hit && hero.buff(RealShape.Goddess.class) != null) {
            damage = Math.round(damage * (1f - 0.1f * hero.pointsInTalent(Talent.BLESSING)));
        }

        final Shifted form = Shifted.of(hero);
        if (form == null) return damage;
        if (form.has(Power.TOUGH_RAGE) && raging(hero)) damage = Math.round(damage * 0.75f);
        if (form.has(Power.SQUISH)) damage = squish(hero, damage, 5);
        return damage;
    }

    /** Every hit gets smaller, big ones the most. None is more than one {@code part}th of her health. */
    static int squish(Hero hero, int damage, int part) {
        final int most = Math.max(1, hero.HT / part);
        return Math.max(1, (int) Math.round(most * (1 - Math.exp(-damage / (double) most))));
    }

    /** A hero was hit by something, and lost that much health. */
    public static void hurt(Hero hero, int lost, Object source) {
        if (!is(hero) || !isHit(source)) return;
        final Char attacker = source instanceof Char ? (Char) source : AnkiCombat.attackerOf(hero);
        //even if her armor stopped all of it
        if (attacker != null && attacker != hero && Shifted.can(hero, Power.GHOSTLY)) {
            later(() -> {
                final Shifted form = Shifted.of(hero);
                if (form != null && form.has(Power.GHOSTLY)) form.end("hit");
            });
        }
        //so does a hit from a trap, or one that her armor or a shield stopped
        if ((lost > 0 || attacker != null) && attacker != hero && Shifted.can(hero, Power.FLIES)) {
            later(() -> Friend.fly(hero));
        }
        if (lost <= 0 || !isEnemy(attacker)) return;

        if (Shifted.can(hero, Power.THORNS) && Dungeon.level.adjacent(hero.pos, attacker.pos)) {
            harm(attacker, round(lost / 2f));
        }
        final RealShape.Goddess goddess = hero.buff(RealShape.Goddess.class);
        if (goddess != null) goddess.touched(attacker);
    }

    /** Damage that armor and cards don't change, right after what's happening now. */
    static void harm(final Char victim, final int damage) {
        if (damage <= 0) return;
        later(() -> {
            if (isEnemy(victim)) AnkiCombat.flat(() -> victim.damage(damage, HARM));
        });
    }

    /** What that damage comes from. */
    public static class Harm {
    }

    static final Harm HARM = new Harm();

    public static float damageTaken(Char victim) {
        final ThatsHer.Disguise disguise = victim == Dungeon.hero ? null : victim.buff(ThatsHer.Disguise.class);
        return disguise == null ? 1f : disguise.damageTaken();
    }

    // --- eating, reading

    public static void ate(Hero hero) {
        if (hero.hasTalent(Talent.OFFERING)) {
            final int turns = 10 * hero.pointsInTalent(Talent.OFFERING);
            final Shifted form = Shifted.of(hero);
            if (form != null) {
                form.extend(turns);
            } else {
                Buff.affect(hero, Offering.class).set(turns);
            }
        }
        final Tail tail = Tail.of(hero);
        if (tail != null && hero.hasTalent(Talent.SNACK)) tail.refill(hero.pointsInTalent(Talent.SNACK));
    }

    public static void read(Hero hero) {
        if (hero.hasTalent(Talent.OLD_PRAYERS)) {
            Buff.prolong(hero, Bless.class, 2 + 3 * hero.pointsInTalent(Talent.OLD_PRAYERS));
            hero.sprite.emitter().burst(Speck.factory(Speck.LIGHT), 6);
        }
    }

    /** She put points into a talent. */
    public static void learned(Hero hero, Talent talent) {
        if (talent == Talent.FAMILIAR_SMELL && is(hero)) Dungeon.observe();
    }
}
