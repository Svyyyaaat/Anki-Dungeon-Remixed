package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;

/** Cram Dungeon's own text, from messages/cram/cram*.properties in the game's language. */
public final class Txt {

    private Txt() {
    }

    /** Texts about what a card does have another version with this at the end, for playing without cards. */
    public static final String NO_CARDS = "_no_cards";

    public static String get(String key, Object... args) {
        return Messages.get("cram." + key, args);
    }

    /** Whether the version without cards should be used for {@code key}, if it has one. */
    public static boolean noCards(String key) {
        return (key.startsWith("com.cramdungeon.") || key.startsWith("actors.hero.")) && AnkiCheck.withoutCards();
    }
}
