package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Acidic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Albino;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.ArmoredBrute;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bandit;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bat;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bee;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Brute;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CausticSlime;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Crab;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalMimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalWisp;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM100;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM200;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM201;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.EbonyMimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Elemental;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Eye;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Ghoul;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Gnoll;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.GnollExile;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.GnollGuard;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.GoldenMimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Golem;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Guard;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.HermitCrab;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Monk;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Necromancer;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.RipperDemon;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Scorpio;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Senior;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Shaman;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Skeleton;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Slime;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Snake;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.SpectralNecromancer;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Spinner;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Statue;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Succubus;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Swarm;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Thief;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Warlock;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Wraith;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.quest.vault.VaultShaman;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A monster the Kitsune can turn into. The names are in saves, don't change them. */
public enum Shape {

    RAT(Rat.class, Power.SNEAKY),
    ALBINO(Albino.class, Power.SNEAKY, Power.BLEED),
    SNAKE(Snake.class, Power.DODGE),
    GNOLL(Gnoll.class, Power.FIRST_HIT),
    EXILE(GnollExile.class, Power.FIRST_HIT, Power.REACH),
    SWARM(Swarm.class, Power.FLY, Power.FLIES),
    CRAB(Crab.class, Power.FAST),
    HERMIT(HermitCrab.class, Power.SHELL),
    SLIME(Slime.class, Power.SQUISH),
    CAUSTIC(CausticSlime.class, Power.SQUISH, Power.ACID),

    SKELETON(Skeleton.class, Power.THORNS),
    THIEF(Thief.class, Power.STEAL),
    BANDIT(Bandit.class, Power.STEAL, Power.BLIND),
    DM100(DM100.class, Power.LIGHTNING),
    GUARD(Guard.class, Power.CHAIN),
    NECROMANCER(Necromancer.class, Power.SKELETON),
    SPECTRAL(SpectralNecromancer.class, Power.WRAITH),

    BAT(Bat.class, Power.FLY, Power.DRAIN),
    BRUTE(Brute.class, Power.RAGE),
    ARMORED(ArmoredBrute.class, Power.RAGE, Power.TOUGH_RAGE),
    RED_SHAMAN(Shaman.RedShaman.class, Power.WEAKEN),
    BLUE_SHAMAN(Shaman.BlueShaman.class, Power.EXPOSE),
    PURPLE_SHAMAN(Shaman.PurpleShaman.class, Power.HEX),
    SPINNER(Spinner.class, Power.WEB),
    DM200(DM200.class, Power.GAS),
    DM201(DM201.class, Power.ACID_GAS),

    GHOUL(Ghoul.class, Power.GHOUL),
    FIRE(Elemental.FireElemental.class, Power.FLY, Power.FIRE),
    FROST(Elemental.FrostElemental.class, Power.FLY, Power.COLD),
    SHOCK(Elemental.ShockElemental.class, Power.FLY, Power.SHOCK),
    CHAOS(Elemental.ChaosElemental.class, Power.FLY, Power.CHAOS),
    WARLOCK(Warlock.class, Power.DARK_BOLT),
    MONK(Monk.class, Power.BLOCK),
    SENIOR(Senior.class, Power.BLOCK, Power.QUICK_BLOCK),
    GOLEM(Golem.class, Power.TELEPORT),

    SUCCUBUS(Succubus.class, Power.CHARM),
    EYE(Eye.class, Power.BEAM),
    SCORPIO(Scorpio.class, Power.STING),
    ACIDIC(Acidic.class, Power.STING, Power.ACID),
    RIPPER(RipperDemon.class, Power.LEAP),

    //not from one place, or only there for a quest
    WRAITH(Wraith.class, Power.FLY, Power.GHOSTLY),
    STATUE(Statue.class, Power.FINE_GEAR),
    MIMIC(Mimic.class, Power.LUCKY),
    BEE(Bee.class, Power.FLY, Power.HIVE, Power.BEE),
    WISP(CrystalWisp.class, Power.FLY, Power.CRYSTAL, Power.LASER),
    GNOLL_GUARD(GnollGuard.class, Power.FIRST_HIT, Power.REACH),
    CRYSTAL_MIMIC(CrystalMimic.class, Power.LUCKIEST),
    GOLDEN_MIMIC(GoldenMimic.class, Power.LUCKIER),
    EBONY_MIMIC(EbonyMimic.class, Power.LUCKY, Power.INVISIBLE, Power.SNEAKY);

    private static final Map<Class<?>, Shape> BY_MOB = new HashMap<>();

    static {
        for (Shape shape : values()) BY_MOB.put(shape.mob, shape);
    }

    final Class<? extends Mob> mob;
    final Set<Power> powers;

    Shape(Class<? extends Mob> mob, Power... powers) {
        this.mob = mob;
        this.powers = Collections.unmodifiableSet(EnumSet.copyOf(Arrays.asList(powers)));
    }

    /** What she'd remember of {@code ch}, or null if it's nothing she can turn into. */
    static Shape of(Char ch) {
        if (!(ch instanceof Mob) || Char.hasProp(ch, Char.Property.BOSS) || Char.hasProp(ch, Char.Property.MINIBOSS)) {
            return null;
        }
        //the vault's shaman has one of the usual curses
        Class<?> cls = ch instanceof VaultShaman ? ((VaultShaman) ch).cursesLike() : ch.getClass();
        for (; cls != null; cls = cls.getSuperclass()) {
            Shape shape = BY_MOB.get(cls);
            if (shape != null) return shape;
        }
        return null;
    }

    /** The one of its powers that needs a tap, or null. */
    Power trick() {
        for (Power power : powers) {
            if (power.trick) return power;
        }
        return null;
    }

    /** As the monster is called in the game's language. */
    public String title() {
        return Messages.get(mob, "name");
    }

    /** With "a" or "an" in front. */
    String withArticle() {
        String name = title();
        boolean vowel = !name.isEmpty() && "aeiou".indexOf(Character.toLowerCase(name.charAt(0))) >= 0;
        return Messages.get(Shape.class, vowel ? "an" : "a", name);
    }

    public String desc() {
        return Messages.get(Shape.class, name().toLowerCase(Locale.ENGLISH));
    }

    /** "rat", or "rat + crab" for a mix. */
    static String title(Collection<Shape> shapes) {
        StringBuilder text = new StringBuilder();
        for (Shape shape : shapes) {
            if (text.length() > 0) text.append(" + ");
            text.append(shape.title());
        }
        return text.toString();
    }

    static String withArticle(List<Shape> shapes) {
        return shapes.size() == 1 ? shapes.get(0).withArticle() : Messages.get(Shape.class, "a", title(shapes));
    }

    static String[] names(Collection<Shape> shapes) {
        String[] names = new String[shapes.size()];
        int i = 0;
        for (Shape shape : shapes) names[i++] = shape.name();
        return names;
    }

    /** The other way round. Leaves out what this version doesn't know. */
    static ArrayList<Shape> fromNames(String[] names) {
        ArrayList<Shape> shapes = new ArrayList<>();
        if (names == null) return shapes;
        for (String name : names) {
            for (Shape shape : values()) {
                if (shape.name().equals(name)) shapes.add(shape);
            }
        }
        return shapes;
    }
}
