package com.cramdungeon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.badlogic.gdx.Preferences;
import com.watabou.utils.GameSettings;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.function.Consumer;

/** When the loading screen syncs, and how long it waits. */
public class AnkiSyncTest {

    private static final long MINUTE = 60_000;
    private static long now = 1_000_000 * MINUTE; // each test starts an hour after the last

    private int syncs;
    private boolean unseen = true;
    private Runnable onBack;
    private Consumer<AnkiPlatform.SyncResult> onDone;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() {
        now += 60 * MINUTE;
        AnkiSync.clock = () -> now;
        GameSettings.set((Preferences) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{Preferences.class}, (p, method, args) -> args[1])); // the default
        AnkiCheck.setPlatform((AnkiPlatform) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{AnkiPlatform.class}, (p, method, args) -> {
                    switch (method.getName()) {
                        case "canSync":
                            return true;
                        case "syncsUnseen":
                            return unseen;
                        case "deckFinished":
                            return null;
                        case "sync":
                            syncs++;
                            onBack = (Runnable) args[1];
                            onDone = (Consumer<AnkiPlatform.SyncResult>) args[2];
                            return null;
                        case "equals":
                            return p == args[0];
                        default:
                            throw new AssertionError(method.getName());
                    }
                }));
    }

    @After
    public void tearDown() {
        AnkiCheck.setPlatform(null);
        GameSettings.set(null);
    }

    @Test
    public void waitsOnlyUntilTheGameIsBack() {
        assertTrue(AnkiSync.holdsLoading());
        now += 500;
        assertTrue(AnkiSync.holdsLoading());
        onBack.run();
        assertFalse(AnkiSync.holdsLoading());
        assertTrue(AnkiSync.running()); // still syncing, in the background
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        assertFalse(AnkiSync.running());
        assertEquals(1, syncs);
    }

    @Test
    public void onceEveryTenMinutes() {
        AnkiSync.holdsLoading();
        onBack.run();
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        now += 9 * MINUTE;
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(1, syncs);
        now += 2 * MINUTE;
        assertTrue(AnkiSync.holdsLoading());
        assertEquals(2, syncs);
    }

    @Test
    public void theButtonCountsToo() {
        AnkiSync.start();
        onBack.run();
        assertFalse(AnkiSync.holdsLoading()); // one is running
        AnkiSync.start();
        assertEquals(1, syncs);
        now += 5 * MINUTE;
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(1, syncs);
    }

    @Test
    public void whenNoCardsAreLeft() {
        AnkiSync.holdsLoading();
        onBack.run();
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        now += 3 * MINUTE;
        AnkiSync.deckFinished();
        assertEquals(2, syncs);
        onBack.run();
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        now += 3 * MINUTE;
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(2, syncs);
    }

    @Test
    public void noCardsLeftWhereAnkiCanBeSeen() {
        unseen = false;
        AnkiSync.deckFinished();
        assertEquals(1, syncs);
    }

    @Test
    public void noCardsLeftTooSoonAfterTheLastSync() {
        AnkiSync.deckFinished();
        onDone.accept(AnkiPlatform.SyncResult.TOO_SOON);
        now += MINUTE;
        assertFalse(AnkiSync.holdsLoading());
        now += MINUTE;
        assertTrue(AnkiSync.holdsLoading());
        assertEquals(2, syncs);
    }

    @Test
    public void noCardsLeftDuringASync() {
        AnkiSync.holdsLoading();
        onBack.run();
        AnkiSync.deckFinished();
        assertEquals(1, syncs);
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        now += 2 * MINUTE;
        assertTrue(AnkiSync.holdsLoading()); // it may have missed the last answers
        assertEquals(2, syncs);
    }

    @Test
    public void neverHoldsTheGameUpForLong() {
        assertTrue(AnkiSync.holdsLoading());
        now += 6_000; // nothing came back
        assertFalse(AnkiSync.holdsLoading());
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(1, syncs);
    }

    @Test
    public void goesOnRightAwayWhenThereIsNothingToSync() {
        assertTrue(AnkiSync.holdsLoading());
        onDone.accept(AnkiPlatform.SyncResult.OFFLINE);
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(1, syncs);
    }

    @Test
    public void onlyWhereAnkiStaysOutOfSight() {
        unseen = false;
        assertFalse(AnkiSync.holdsLoading());
        assertEquals(0, syncs);
    }

    @Test
    public void survivesAClockSetBack() {
        AnkiSync.holdsLoading();
        onBack.run();
        onDone.accept(AnkiPlatform.SyncResult.DONE);
        now -= 30 * MINUTE;
        assertTrue(AnkiSync.holdsLoading());
        now += 60 * MINUTE;
    }
}
