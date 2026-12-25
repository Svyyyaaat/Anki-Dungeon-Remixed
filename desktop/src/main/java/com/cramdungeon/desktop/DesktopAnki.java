package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.cramdungeon.AnkiCheck;
import com.cramdungeon.AnkiDeck;
import com.cramdungeon.AnkiPlatform;
import com.cramdungeon.AnkiPrefs;
import com.cramdungeon.CardOutcome;
import com.cramdungeon.CardRequest;
import com.cramdungeon.KanjiSetup;
import com.cramdungeon.Txt;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndMessage;
import com.watabou.noosa.Game;
import com.watabou.utils.GameSettings;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Cards from Anki on this computer, through the Cram Dungeon add-on (anki-addon/). Anki has to be
 * open. Requests run on a background thread; results go back to the game thread.
 */
public final class DesktopAnki implements AnkiPlatform {

    private static final String UNSAVED = "anki_desktop_unsaved";
    private static final long STATUS_TTL_MS = 3000;
    private static final int STATUS_REPLY_MS = 3000;

    private static DesktopAnki instance;

    private final ExecutorService io = background("anki");
    // on its own, so that a long request doesn't make Anki look closed
    private final ExecutorService statusIo = background("anki-status");

    private volatile Status status = Status.NOT_INSTALLED;
    private volatile boolean everReady;
    private volatile File media;
    private volatile long askedAt;
    private volatile boolean asking;

    // set up with the first status that says Anki is there: starting a browser takes a moment
    private CardScreen screen;
    private Throwable screenError;
    private boolean errorShown;

    // checks Anki didn't get yet, as sent (io thread only)
    private final List<JSONObject> unsaved = new ArrayList<>();
    // the same as text, and what the settings have of it, for when the game is closed before Anki is back
    private volatile String toKeep = "";
    private String kept = "";

    private DesktopAnki() {
        loadUnsaved();
        refreshStatus();
    }

    /** Call once the game's settings can be read. */
    public static void start() {
        instance = new DesktopAnki();
        AnkiCheck.setPlatform(instance);
    }

    /** Draws the card, if there is one, over the finished frame. */
    public static void draw() {
        if (instance != null && instance.screen != null) {
            instance.screen.draw();
        }
    }

    /** Call when the game's window is gone. */
    public static void stop() {
        if (instance == null) {
            return;
        }
        instance.keep();
        if (instance.screen != null) {
            instance.screen.shutDown();
        }
    }

    private static ExecutorService background(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            return t;
        });
    }

    private static void post(Runnable r) {
        Game.runOnRenderThread(r::run);
    }

    private static void log(String what, Exception e) {
        System.err.println("[anki] " + what + " failed: " + e);
    }

    // --- is Anki there?

    /** Asked every turn, so it only looks now and then, and never waits. */
    @Override
    public Status status() {
        if (!asking && System.currentTimeMillis() - askedAt > STATUS_TTL_MS) {
            refreshStatus();
        }
        return status;
    }

    private void refreshStatus() {
        asking = true;
        statusIo.execute(() -> {
            Status now = Status.NOT_INSTALLED;
            try {
                JSONObject s = AnkiClient.ask("status", null, STATUS_REPLY_MS).getJSONObject("result");
                if (s.getBoolean("ready")) {
                    now = Status.READY;
                    media = new File(s.getString("media"));
                }
            } catch (IOException | JSONException e) {
                // not open, or without the add-on
            }
            status = now;
            if (now == Status.READY && !everReady) {
                everReady = true;
                if (Gdx.app != null) {
                    post(this::screen);
                }
            }
            askedAt = System.currentTimeMillis();
            asking = false;
        });
    }

    @Override
    public void requestPermission(Consumer<Boolean> onDone) {
        post(() -> onDone.accept(true));
    }

    @Override
    public void openAnkiDroid() {
        // once Anki was there, only the player can bring it back; a download page wouldn't help
        if (!everReady) {
            openUrl("https://apps.ankiweb.net");
        }
    }

    @Override
    public void openUrl(String url) {
        Gdx.net.openURI(url);
    }

    // --- cards

    /** Render thread; null if this computer can't show cards. */
    private CardScreen screen() {
        if (screen == null && screenError == null) {
            try {
                screen = new CardScreen();
            } catch (IOException e) {
                screenError = e;
            }
        }
        return screen;
    }

    private void cantShow(Throwable why) {
        if (!errorShown) {
            errorShown = true;
            System.err.println("[anki] can't show cards: " + why);
            AnkiCheck.show(() -> new WndMessage(Txt.get("no_browser", String.valueOf(why))));
        }
    }

    @Override
    public void listDecks(Consumer<List<AnkiDeck>> onDone) {
        io.execute(() -> {
            List<AnkiDeck> decks = new ArrayList<>();
            try {
                JSONArray found = AnkiClient.ask("decks", null, AnkiClient.REPLY_MS).getJSONArray("result");
                for (int i = 0; i < found.length(); i++) {
                    JSONObject d = found.getJSONObject(i);
                    decks.add(new AnkiDeck(d.getLong("id"), d.getString("name"),
                            d.getInt("learn"), d.getInt("review"), d.getInt("new")));
                }
            } catch (IOException | JSONException e) {
                log("listing decks", e);
            }
            decks.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
            post(() -> onDone.accept(decks));
        });
    }

    @Override
    public void presentCard(long deckId, CardRequest request, Consumer<CardOutcome> onDone) {
        io.execute(() -> {
            if (!unsaved.isEmpty() && sendUnsaved() > 0) {
                // Anki still can't be reached: no new cards until it can
                int left = unsaved.size();
                post(() -> {
                    AnkiCheck.answersNotSaved(left);
                    onDone.accept(CardOutcome.skipped());
                });
                return;
            }
            JSONObject card;
            try {
                card = nextCard(deckId, new ArrayList<>());
            } catch (IOException | JSONException e) {
                log("loading a card", e);
                post(() -> onDone.accept(CardOutcome.error()));
                return;
            }
            if (card == null) {
                post(() -> onDone.accept(CardOutcome.noCards()));
                return;
            }
            post(() -> new Check(deckId, request, onDone).start(card));
        });
    }

    private static JSONObject nextCard(long deckId, List<Long> exclude) throws IOException {
        return AnkiClient.ask("next", new JSONObject().put("deck", deckId).put("exclude", new JSONArray(exclude)),
                AnkiClient.REPLY_MS).optJSONObject("result");
    }

    /** A card skipped with bury/suspend; Anki only hears of it once the check is graded. */
    private static class Skipped {
        final JSONObject card;
        final String action;
        final long elapsedMs;

        Skipped(JSONObject card, String action, long elapsedMs) {
            this.card = card;
            this.action = action;
            this.elapsedMs = elapsedMs;
        }
    }

    /** One flashcard check: the card on screen plus the cards skipped on the way to it. Render thread only. */
    private class Check implements CardScreen.Listener {
        private final long deckId;
        private final CardRequest request;
        private final Consumer<CardOutcome> onDone;
        private final long limitMs = AnkiPrefs.thinkTimeSeconds() * 1000L;
        private final ArrayDeque<Skipped> skipped = new ArrayDeque<>();
        private JSONObject current;

        Check(long deckId, CardRequest request, Consumer<CardOutcome> onDone) {
            this.deckId = deckId;
            this.request = request;
            this.onDone = onDone;
        }

        void start(JSONObject card) {
            current = card;
            if (screen() == null) {
                onFailed(screenError);
                return;
            }
            screen.media(media);
            screen.show(page(0), limitMs, this);
        }

        private String page(long elapsedMs) {
            return CardPage.build(current, request, limitMs, elapsedMs, !skipped.isEmpty(), screen::hasMedia);
        }

        private void finish(JSONObject answer) {
            JSONArray skips = new JSONArray();
            // the oldest is at the end
            skipped.descendingIterator().forEachRemaining(s -> skips.put(
                    new JSONObject().put("id", s.card.getLong("id")).put("action", s.action)));
            JSONObject check = new JSONObject()
                    .put("key", UUID.randomUUID().toString())
                    .put("deck", deckId)
                    .put("skips", skips)
                    .put("answer", answer);
            io.execute(() -> save(check));
        }

        @Override
        public void onGraded(int ease, long thinkMs, long totalMs, boolean timedOut) {
            finish(new JSONObject().put("id", current.getLong("id")).put("ease", ease).put("ms", totalMs));
            onDone.accept(CardOutcome.answered(ease, thinkMs, timedOut, current.getBoolean("isNew"), limitMs));
        }

        @Override
        public void onSkip(String action, long elapsedMs) {
            List<Long> shown = new ArrayList<>();
            shown.add(current.getLong("id"));
            for (Skipped s : skipped) {
                shown.add(s.card.getLong("id"));
            }
            io.execute(() -> {
                try {
                    JSONObject next = nextCard(deckId, shown);
                    post(() -> skipTo(next, action, elapsedMs));
                } catch (IOException | JSONException e) {
                    log("loading the next card", e);
                    post(screen::noOtherCards);
                }
            });
        }

        private void skipTo(JSONObject next, String action, long elapsedMs) {
            skipped.push(new Skipped(current, action, elapsedMs));
            if (next == null) {
                // nothing else to show: bury/suspend this card anyway and let the check pass
                screen.close();
                finish(null);
                onDone.accept(CardOutcome.skipped());
                return;
            }
            current = next;
            screen.replace(page(0), 0, limitMs);
        }

        @Override
        public void onUndoSkip() {
            Skipped back = skipped.poll();
            if (back == null) {
                screen.noOtherCards();
                return;
            }
            current = back.card;
            screen.replace(page(back.elapsedMs), back.elapsedMs, limitMs);
        }

        @Override
        public void onFailed(Throwable why) {
            cantShow(why);
            onDone.accept(CardOutcome.error());
        }
    }

    // --- writing answers back (io thread only)

    private void save(JSONObject check) {
        unsaved.add(check);
        unsavedChanged();
        int left = sendUnsaved();
        if (left > 0) {
            post(() -> AnkiCheck.answersNotSaved(left));
        }
    }

    /** Sends what Anki hasn't got yet, in order; returns how many are left. */
    private int sendUnsaved() {
        while (!unsaved.isEmpty()) {
            try {
                // the add-on knows a check it had before by its key, so none counts twice
                JSONObject result = AnkiClient.ask("finish", unsaved.get(0), AnkiClient.REPLY_MS)
                        .getJSONObject("result");
                if (!result.getBoolean("saved")) {
                    System.err.println("[anki] a card was already answered somewhere else");
                }
            } catch (AnkiClient.RefusedException e) {
                // e.g. the deck was deleted: it will never take this one
                log("saving an answer", e);
            } catch (IOException | JSONException e) {
                log("saving an answer", e);
                break;
            }
            unsaved.remove(0);
            unsavedChanged();
        }
        return unsaved.size();
    }

    private void unsavedChanged() {
        toKeep = unsaved.isEmpty() ? "" : new JSONArray(unsaved).toString();
        post(this::keep);
    }

    /** Main thread, like everything else that writes the settings. */
    private void keep() {
        String now = toKeep;
        if (!now.equals(kept)) {
            GameSettings.put(UNSAVED, now);
            kept = now;
        }
    }

    private void loadUnsaved() {
        kept = toKeep = GameSettings.getString(UNSAVED, "");
        if (kept.isEmpty()) {
            return;
        }
        try {
            JSONArray checks = new JSONArray(kept);
            for (int i = 0; i < checks.length(); i++) {
                unsaved.add(checks.getJSONObject(i));
            }
        } catch (JSONException e) {
            log("reading unsaved answers", e);
        }
    }

    @Override
    public void retryUnsaved(Consumer<Integer> onDone) {
        io.execute(() -> {
            int left = sendUnsaved();
            post(() -> onDone.accept(left));
        });
    }

    // --- decks

    @Override
    public void learnNewCards(long deckId, String deckName, int count, Consumer<Integer> onDone) {
        io.execute(() -> {
            int found = 0;
            try {
                found = AnkiClient.ask("moreNew", new JSONObject().put("deck", deckId).put("count", count),
                        AnkiClient.REPLY_MS).getInt("result");
            } catch (IOException | JSONException e) {
                log("adding new cards", e);
            }
            int result = found;
            post(() -> onDone.accept(result));
        });
    }

    @Override
    public void deckChanged() {
        // the add-on asks Anki for the deck's queue every time
    }

    // --- media: read straight from Anki's folder

    @Override
    public String mediaSummary() {
        return Txt.get("media.from_anki");
    }

    @Override
    public void importMedia() {
    }

    @Override
    public void clearMedia(Runnable onDone) {
        post(onDone);
    }

    // --- kanji decks: not on desktop yet, see KanjiSetup.available()

    @Override
    public void findKanjiDeck(KanjiSetup.Mode mode, Consumer<AnkiDeck> onDone) {
        post(() -> onDone.accept(null));
    }

    @Override
    public void suspendKanjiRecognition(Consumer<Integer> progress, Consumer<Integer> onDone,
                                        Consumer<String> onError) {
        post(() -> onError.accept(""));
    }

    @Override
    public void addKanjiWritingDeck(Consumer<Integer> progress, Consumer<AnkiDeck> onDone,
                                    Consumer<String> onError) {
        post(() -> onError.accept(""));
    }
}
