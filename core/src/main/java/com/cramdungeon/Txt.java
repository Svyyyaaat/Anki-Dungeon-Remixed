package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.watabou.utils.DeviceCompat;

/** Cram Dungeon's own text, from messages/cram/cram*.properties in the game's language. */
public final class Txt {

    private Txt() {
    }

    public static String get(String key, Object... args) {
        if (!DeviceCompat.isDesktop()) {
            return Messages.get("cram." + key, args);
        }
        // the cards come from Anki itself there; where more than the name differs, there is a text of its own
        String own = Messages.get("cram.desktop." + key, args);
        return own.equals(Messages.NO_TEXT_FOUND)
                ? Messages.get("cram." + key, args).replace("AnkiDroid", "Anki") : own;
    }
}
