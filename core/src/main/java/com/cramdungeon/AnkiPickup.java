package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.items.EquipableItem;
import com.shatteredpixel.shatteredpixeldungeon.items.Gold;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.Wand;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;

/**
 * Cards on pickup: gold gets a bonus, unknown gear reveals its curse (or
 * everything, if you were quick). Pickup has already spent its turn, so the card
 * shows while the hero waits for input and doesn't hold the actor thread.
 *
 * <p>Every item gets one card. However it's answered, dropping the item and picking it up again
 * doesn't ask another one.
 */
public final class AnkiPickup {

    private AnkiPickup() {
    }

    private static boolean studiable(Item item) {
        return item != null && (item instanceof EquipableItem || item instanceof Wand)
                && !item.studied && !known(item);
    }

    private static boolean known(Item item) {
        //a wand that only hides its charges looks like any other identified item
        return item.isIdentified() || item instanceof Wand && item.levelKnown && item.cursedKnown;
    }

    /**
     * What the hero has now. A thrown weapon joins the rest of its set, and that one may be
     * identified already. Null if it fell apart.
     */
    private static Item held(Hero hero, Item pickedUp) {
        return pickedUp.quantity() > 0 ? pickedUp : hero.belongings.getSimilar(pickedUp);
    }

    public static void afterPickUp(Hero hero, Item item) {
        if (hero != Dungeon.hero) {
            return;
        }
        if (item instanceof Gold) {
            final int amount = item.quantity();
            if (!AnkiCheck.active(CheckKind.PICKUP)) {
                return;
            }
            AnkiCheck.request(CheckKind.PICKUP, result -> {
                if (result.skipped || !result.correct) {
                    return;
                }
                int bonus = Math.max(1, Math.round(amount * 0.5f * result.performance));
                Dungeon.gold += bonus;
                Statistics.goldCollected += bonus;
                hero.sprite.showStatusWithIcon(CharSprite.NEUTRAL, "+" + bonus, FloatingText.GOLD);
                Item.updateQuickslot();
            });
            return;
        }

        study(held(hero, item));
    }

    private static void study(Item item) {
        if (!studiable(item) || !AnkiCheck.active(CheckKind.PICKUP)) {
            return;
        }
        AnkiCheck.request(CheckKind.PICKUP, result -> {
            //without a card there's still one to come, but a missed new card was one too
            if (result != CheckResult.SKIPPED) {
                item.studied = true;
            }
            if (result.skipped) {
                return;
            }
            if (!result.correct) {
                GLog.i(Txt.get("pickup.confused", item.name()));
                return;
            }
            if (result.fast()) {
                item.identify();
                GLog.p(Txt.get("pickup.seen", item.name()));
            } else {
                item.cursedKnown = true;
                if (item.cursed) {
                    GLog.n(Txt.get("pickup.cursed", item.name()));
                } else {
                    GLog.p(Txt.get("pickup.clean", item.name()));
                }
            }
            Item.updateQuickslot();
        });
    }
}
