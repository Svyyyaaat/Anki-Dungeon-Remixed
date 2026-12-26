package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;

import java.util.function.LongSupplier;

/**
 * Syncing Anki from inside the game: with the button next to the journal, and by itself at the end
 * of a loading screen, where nobody notices that the game stands still while Android switches to
 * AnkiDroid and back.
 */
public final class AnkiSync {

    // as often as on a computer (sync_minutes in the add-on)
    private static final long EVERY_MS = 10 * 60_000;
    // a loading screen doesn't wait longer than this for the game to come back
    private static final long LONGEST_WAIT_MS = 5_000;

    // a platform that is gone (Android started the game's activity anew) doesn't report back
    private static AnkiPlatform syncing;
    private static boolean away; // until the game is back from AnkiDroid
    private static boolean warned;
    private static long last;

    static LongSupplier clock = System::currentTimeMillis;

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
        if (!running() && available()) {
            start(false);
        }
    }

    /**
     * Asked again and again at the dark end of a loading screen. Starts a sync if it is time for
     * one; the next scene has to wait for as long as this is true.
     */
    public static boolean holdsLoading() {
        long since = clock.getAsLong() - last;
        if (away && running() && since >= 0 && since < LONGEST_WAIT_MS) {
            return true;
        }
        away = false;
        if (running() || (since >= 0 && since < EVERY_MS)
                || !available() || !AnkiCheck.platform().syncsUnseen()) {
            return false;
        }
        away = true;
        start(true);
        return away;
    }

    private static void start(boolean automatic) {
        last = clock.getAsLong();
        syncing = AnkiCheck.platform();
        syncing.sync(automatic, () -> away = false, result -> {
            syncing = null;
            away = false;
            if (!automatic) {
                report(result);
            } else if (result == AnkiPlatform.SyncResult.FAILED && !warned) {
                warned = true;
                report(result);
            }
        });
    }

    private static void report(AnkiPlatform.SyncResult result) {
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
    }
}
