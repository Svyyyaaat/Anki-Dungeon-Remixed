package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;

/** Syncing Anki from inside the game, with the button next to the journal. */
public final class AnkiSync {

    // a platform that is gone (Android started the game's activity anew) doesn't report back
    private static AnkiPlatform syncing;

    private AnkiSync() {
    }

    /** Whether there is anything to sync from here: the button is only there then. */
    public static boolean available() {
        AnkiPlatform platform = AnkiCheck.platform();
        return platform != null && AnkiPrefs.enabled() && platform.canSync();
    }

    public static boolean running() {
        return syncing != null && syncing == AnkiCheck.platform();
    }

    public static void start() {
        if (running() || !available()) {
            return;
        }
        syncing = AnkiCheck.platform();
        syncing.sync(result -> {
            syncing = null;
            switch (result) {
                case DONE:
                    GLog.p(Txt.get("sync.done"));
                    break;
                case OFFLINE:
                    GLog.w(Txt.get("sync.offline"));
                    break;
                case TOO_SOON:
                    GLog.i(Txt.get("sync.too_soon"));
                    break;
                case MOBILE_DATA:
                    GLog.w(Txt.get("sync.mobile_data"));
                    break;
                default:
                    GLog.w(Txt.get("sync.failed"));
            }
        });
    }
}
