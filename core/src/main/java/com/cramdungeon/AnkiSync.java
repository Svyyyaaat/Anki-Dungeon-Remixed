package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;

import java.util.function.LongSupplier;

/**
 * Syncing Anki from inside the game: with the button next to the journal, and by itself at the end
 * of a loading screen, where nobody notices that the game stands still while Android switches to
 * AnkiDroid and back. Also when the last card is done, as many stop playing then.
 */
public final class AnkiSync {

    // as often as on a computer (sync_minutes in the add-on)
    private static final long EVERY_MS = 10 * 60_000;
    // AnkiDroid takes the next one after this long
    private static final long AGAIN_MS = 2 * 60_000;
    // a loading screen doesn't wait longer than this for the game to come back
    private static final long LONGEST_WAIT_MS = 5_000;

    // a platform that is gone (Android started the game's activity anew) doesn't report back
    private static AnkiPlatform syncing;
    private static boolean away; // until the game is back from AnkiDroid
    private static boolean warned;
    private static long last;
    private static long pause = EVERY_MS;
    private static boolean again; // the one that is running may have missed the last answers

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

    /** There are no cards left: everything answered so far goes out now, or as soon as it can. */
    static void deckFinished() {
        if (AnkiCheck.platform() != null) {
            AnkiCheck.platform().deckFinished();
        }
        if (running()) {
            again = true;
        } else if (available()) {
            start(true);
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
        if (running() || (since >= 0 && since < pause)
                || !available() || !AnkiCheck.platform().syncsUnseen()) {
            return false;
        }
        away = true;
        start(true);
        return away;
    }

    private static void start(boolean automatic) {
        last = clock.getAsLong();
        pause = EVERY_MS;
        again = false;
        syncing = AnkiCheck.platform();
        syncing.sync(automatic, () -> away = false, result -> {
            syncing = null;
            away = false;
            if (again || result == AnkiPlatform.SyncResult.TOO_SOON) {
                pause = AGAIN_MS;
            }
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
