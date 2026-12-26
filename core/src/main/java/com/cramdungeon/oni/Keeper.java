package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.Armor;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.Ring;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfAccuracy;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfArcana;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfEnergy;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfEvasion;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfForce;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfFuror;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfHaste;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfMight;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfTenacity;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfWealth;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.Weapon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;

import java.util.Locale;

/**
 * The Keeper wears cursed things and the tagged enemy suffers from them. What her weapon
 * and armor do is in {@link BallBuff}, her rings are here.
 */
public final class Keeper {

    private Keeper() {
    }

    public static boolean is(Char ch) {
        return ch instanceof Hero && ((Hero) ch).subClass == HeroSubClass.KEEPER;
    }

    /** Also if only the curse of its enchantment is left, or if she took over the curse of an artifact. */
    public static boolean isCursed(Item item) {
        return item != null && (item.cursed
                || item instanceof Weapon && ((Weapon) item).hasCurseEnchant()
                || item instanceof Armor && ((Armor) item).hasCurseGlyph()
                || item instanceof Artifact && ((Artifact) item).keptCurse);
    }

    /** Whether its curse comes from Curse Infusion. She gets no levels from that, but a stronger curse. */
    static boolean infused(Item item) {
        return item instanceof Weapon && ((Weapon) item).curseInfusionBonus
                || item instanceof Armor && ((Armor) item).curseInfusionBonus;
    }

    /** Without what she lost for now by dying. */
    private static Item[] worn(Hero hero) {
        return new Item[]{hero.belongings.weapon(), hero.belongings.armor(),
                hero.belongings.artifact(), hero.belongings.misc(), hero.belongings.ring()};
    }

    public static int cursedThings(Hero hero) {
        int things = 0;
        for (Item item : worn(hero)) {
            if (isCursed(item)) things++;
        }
        return things;
    }

    /** Share of any damage she still takes. */
    public static float damageTaken(Hero hero) {
        int points = hero.pointsInTalent(Talent.MINE);
        float each = points == 0 ? 0.04f : 0.04f + 0.01f * points;
        return (float) Math.pow(1f - each, cursedThings(hero));
    }

    // --- rings

    /** How much of her cursed rings {@code enemy} gets. */
    private static float share(Hero hero, Char enemy) {
        if (BallCurse.immune(enemy)) return 0;
        BallBuff ball = BallBuff.of(hero);
        if (ball != null && ball.isTagged(enemy)) return 1f;
        switch (hero.pointsInTalent(Talent.SHARE_THE_MISERY)) {
            case 0:
                return 0;
            case 1:
                return Dungeon.level.adjacent(hero.pos, enemy.pos) ? 0.5f : 0;
            case 2:
                return Dungeon.level.adjacent(hero.pos, enemy.pos) ? 1f : 0;
            default:
                return Dungeon.level.adjacent(hero.pos, enemy.pos) || Dungeon.level.heroFOV[enemy.pos] ? 1f : 0;
        }
    }

    private static int strength(Ring ring) {
        return Math.max(2, ring.level() + 1);
    }

    /** How strongly {@code enemy} suffers from her cursed rings of a type, in ring levels. */
    static float ring(Char enemy, Class<? extends Ring> type) {
        final Hero hero = Dungeon.hero;
        if (!is(hero) || enemy == null || enemy.alignment != Char.Alignment.ENEMY) return 0;
        int levels = 0;
        for (Item item : worn(hero)) {
            if (item instanceof Ring && item.cursed && item.getClass() == type) levels += strength((Ring) item);
        }
        return levels == 0 ? 0 : levels * share(hero, enemy);
    }

    /** {@code base} to the power of how strongly it suffers. */
    static float ring(Char enemy, Class<? extends Ring> type, float base) {
        float levels = ring(enemy, type);
        return levels == 0 ? 1f : (float) Math.pow(base, levels);
    }

    /** Curses are stronger on it. */
    static float arcana(Char enemy) {
        return ring(enemy, RingOfArcana.class, 1.1f);
    }

    /** And work on it again sooner. */
    static float energy(Char enemy) {
        return ring(enemy, RingOfEnergy.class, 1.175f);
    }

    /** What her rings do to {@code enemy}, for its description. Null if nothing. */
    static String jewelry(Char enemy) {
        final Hero hero = Dungeon.hero;
        if (!is(hero) || share(hero, enemy) == 0) return null;
        StringBuilder text = new StringBuilder();
        for (Item item : worn(hero)) {
            if (item instanceof Ring && item.cursed) {
                text.append(text.length() == 0 ? "" : "\n").append(jewelry((Ring) item));
            }
        }
        return text.length() == 0 ? null : text.toString();
    }

    /** What a cursed ring does to the tagged enemy. */
    public static String jewelry(Ring ring) {
        final int levels = ring.levelKnown ? strength(ring) : 2;
        final double times;
        if (ring instanceof RingOfFuror) times = 1 - Math.pow(1.0905, -levels);
        else if (ring instanceof RingOfMight) times = 1 - Math.pow(1.05, -levels);
        else if (ring instanceof RingOfAccuracy || ring instanceof RingOfEvasion) times = 1 - Math.pow(1.125, -levels);
        else if (ring instanceof RingOfHaste || ring instanceof RingOfEnergy) times = 1 - Math.pow(1.175, -levels);
        else if (ring instanceof RingOfForce) times = 1 - Math.pow(0.85, levels);
        else if (ring instanceof RingOfTenacity) times = Math.pow(0.85, -levels) - 1;
        else if (ring instanceof RingOfArcana) times = Math.pow(1.1, levels) - 1;
        else if (ring instanceof RingOfWealth) times = Math.min(1, 0.25 + 0.1 * levels);
        else times = Math.pow(1.15, levels) - 1;

        String percent = Math.round(100 * times) + "%";
        if (!ring.levelKnown) percent = Messages.get(Keeper.class, "at_least", percent);
        String name = ring.getClass().getSimpleName().replace("RingOf", "").toLowerCase(Locale.ENGLISH);
        return Messages.get(Keeper.class, name, percent);
    }
}
