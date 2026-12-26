package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.watabou.utils.DeviceCompat;

/** Cram Dungeon's own text, from messages/cram/cram*.properties in the game's language. */
public final class Txt {

    private Txt() {
    }

    /** Texts about what a card does have another version with this at the end, for playing without cards. */
    public static final String NO_CARDS = "_no_cards";

    public static String get(String key, Object... args) {
        if (!DeviceCompat.isDesktop()) {
            return Messages.get("cram." + key, args);
        }
        // the cards come from Anki itself there; where more than the name differs, there is a text of its own
        String own = Messages.get("cram.desktop." + key, args);
        return own.equals(Messages.NO_TEXT_FOUND)
                ? Messages.get("cram." + key, args).replace("AnkiDroid", "Anki") : own;
    }

    /** Whether the version without cards should be used for {@code key}, if it has one. */
    public static boolean noCards(String key) {
        return (key.startsWith("com.cramdungeon.") || key.startsWith("actors.hero.")) && AnkiCheck.withoutCards();
    }
}
