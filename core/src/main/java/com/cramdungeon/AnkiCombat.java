package com.cramdungeon;

import com.cramdungeon.kitsune.KitsuneHooks;
import com.cramdungeon.oni.OniHooks;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.utils.Random;

/**
 * Combat checks: every exchange with the hero asks a card (or spends momentum,
 * see {@link AnkiMomentum}), and the answer scales the exchange.
 */
public final class AnkiCombat {

    /** One attack of the hero, or on the hero, while it is being resolved. */
    private static final class Exchange {
        final Char attacker;
        final Char defender;
        /** How the answer scales it; without a card nothing is scaled. */
        final boolean scaled;
        final float performance;
        /** Whether it counts as a right answer. */
        final boolean right;
        /** There was no card, and none that was missed because it's new either. */
        final boolean cardless;

        Exchange(Char attacker, Char defender, CheckResult result) {
            this.attacker = attacker;
            this.defender = defender;
            scaled = result != null && !result.skipped;
            performance = scaled ? result.performance : 1f;
            right = AnkiCombat.answeredRight(scaled ? result : null);
            cardless = result == null || result.skipped && result != CheckResult.NEW_CARD;
        }
    }

    private static Exchange now;

    /** For what counts right answers. Without a card it's right three times out of four. */
    public static boolean answeredRight(CheckResult result) {
        final Hero hero = Dungeon.hero;
        return (OniHooks.is(hero) || KitsuneHooks.is(hero)) && (result != null ? result.correct : Random.Int(4) != 0);
    }

    /** Damage that the answer doesn't scale is being dealt, see {@link #flat}. */
    private static boolean flat;

    private AnkiCombat() {
    }

    private static boolean heroAttacks(Char attacker, Char defender) {
        Hero hero = Dungeon.hero;
        return attacker == hero && defender != null && defender != hero
                && defender.alignment != Char.Alignment.ALLY;
    }

    private static boolean heroDefends(Char attacker, Char defender) {
        Hero hero = Dungeon.hero;
        return defender == hero && attacker != null && attacker != hero
                && attacker.alignment == Char.Alignment.ENEMY;
    }

    public static boolean shouldCheck(Char attacker, Char defender) {
        if (Dungeon.hero == null) {
            return false;
        }
        if (heroAttacks(attacker, defender)) {
            return AnkiCheck.active(CheckKind.ATTACK);
        }
        if (heroDefends(attacker, defender)) {
            return AnkiCheck.active(CheckKind.DEFENSE);
        }
        return false;
    }

    /** Resolves an exchange after a card (or banked momentum); {@code resolve} performs the actual attack. */
    public static void check(Char attacker, Char defender, Runnable resolve) {
        final boolean attacking = heroAttacks(attacker, defender);
        final Hero hero = Dungeon.hero;
        final CharSprite striking = attacker.sprite;

        if (striking != null) {
            striking.poise().waits(true);
        }
        AnkiCheck.request(attacking ? CheckKind.ATTACK : CheckKind.DEFENSE, result -> {
            if (striking != null) {
                striking.poise().waits(false);
            }
            if (!result.skipped && !result.momentum) {
                if (!result.correct) {
                    hero.sprite.showStatus(CharSprite.NEGATIVE, Txt.get(attacking ? "status.fumble" : "status.exposed"));
                } else if (result.fast()) {
                    hero.sprite.showStatus(CharSprite.POSITIVE, Txt.get(attacking ? "status.precise" : "status.ready"));
                }
            }
            resolveWith(attacker, defender, result, resolve);
        });
    }

    /** Resolves an exchange, after a card if there should be one. */
    public static void exchange(Char attacker, Char defender, Runnable resolve) {
        if (shouldCheck(attacker, defender)) {
            check(attacker, defender, resolve);
        } else if (heroAttacks(attacker, defender) || heroDefends(attacker, defender)) {
            resolveWith(attacker, defender, null, resolve);
        } else {
            resolve.run();
        }
    }

    private static void resolveWith(Char attacker, Char defender, CheckResult result, Runnable resolve) {
        final Exchange outer = now;
        now = new Exchange(attacker, defender, result);
        try {
            OniHooks.answered(now.right);
            KitsuneHooks.answered(attacker, defender, result, now.right);
            final boolean lit = KitsuneHooks.lit(defender);
            resolve.run();
            KitsuneHooks.resolved(attacker, defender, lit);
        } finally {
            now = outer;
        }
    }

    /** Whether the exchange being resolved was answered right, or {@code otherwise} outside of one. */
    public static boolean right(boolean otherwise) {
        return now != null ? now.right : otherwise;
    }

    /** Whether the attack being resolved goes on without a card, or outside of one, whether there are none at all. */
    public static boolean withoutCard() {
        return now != null ? now.cardless : AnkiCheck.withoutCards();
    }

    /** Who is attacking {@code defender} right now, or null. */
    public static Char attackerOf(Char defender) {
        return now != null && now.defender == defender ? now.attacker : null;
    }

    /** Runs something whose damage doesn't depend on how the card was answered. */
    public static void flat(Runnable effect) {
        final boolean outer = flat;
        flat = true;
        try {
            effect.run();
        } finally {
            flat = outer;
        }
    }

    private static boolean modsApply(Char attacker, Char defender) {
        return now != null && now.scaled && attacker == now.attacker && defender == now.defender;
    }

    /** Multiplier for the attacker's accuracy roll. */
    public static float accuracy(Char attacker, Char defender) {
        if (modsApply(attacker, defender) && attacker == Dungeon.hero) {
            return 0.5f + now.performance;
        }
        return 1f;
    }

    /** Multiplier for the defender's evasion roll. */
    public static float evasion(Char defender, Char attacker) {
        if (modsApply(attacker, defender) && defender == Dungeon.hero) {
            return 0.5f + now.performance;
        }
        return 1f;
    }

    /**
     * Damage taken by {@code victim} while an exchange is being resolved. Spells hit
     * with a bolt object as the damage source, so this keys off the exchange's
     * defender rather than the source.
     */
    public static int damageTaken(Char victim, int dmg) {
        if (now == null || !now.scaled || flat || victim != now.defender) {
            return dmg;
        }
        if (victim == Dungeon.hero) {
            return Math.round(dmg * (1.25f - 0.5f * now.performance));
        }
        if (now.attacker == Dungeon.hero) {
            return Math.round(dmg * (0.75f + 0.5f * now.performance));
        }
        return dmg;
    }

    /** Ranged attacks (spells, beams, wand bolts): {@code land} resolves the shot. */
    public static void ranged(Char attacker, Char target, Runnable land) {
        if (target != null) {
            exchange(attacker, target, land);
        } else {
            land.run();
        }
    }
}
