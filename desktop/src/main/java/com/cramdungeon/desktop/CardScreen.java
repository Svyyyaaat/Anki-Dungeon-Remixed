package com.cramdungeon.desktop;

import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.scenes.scene2d.utils.UIUtils;
import com.watabou.noosa.Game;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shows cards over the game, like CardOverlay on Android: one session can go through several cards
 * (bury/suspend bring a new one, back brings one back) and ends when a card is graded.
 * Render thread only.
 */
final class CardScreen {

    interface Listener {
        void onGraded(int ease, long thinkMs, long totalMs, boolean timedOut);

        /** "bury" or "suspend"; {@code elapsedMs} is the clock of the card being skipped. */
        void onSkip(String action, long elapsedMs);

        /** Bring back the card skipped last. */
        void onUndoSkip();

        /** The card can't be shown. */
        void onFailed(Throwable why);
    }

    // starting JavaFX takes a few seconds on a slow computer
    private static final long LOAD_LIMIT_MS = 20_000;

    private final PageServer pages;
    private final WebPanel web = new WebPanel(this::onMessage);
    private final CardSounds sounds = new CardSounds();
    private final Input input = new Input();

    private Listener listener;

    private long thinkLimitMs;
    // the clock: elapsed thinking time is now - shownAt while the question is up
    private long shownAt;
    private long thinkMs;
    private boolean revealed;
    private boolean timedOut;
    // the page was sent off but hasn't started yet: loadedAt is when that was, startElapsedMs its clock
    private boolean loading;
    private String address;
    private long loadedAt;
    private long startElapsedMs;
    // waiting for the next card after a bury/suspend/undo
    private boolean busy;

    CardScreen() throws IOException {
        pages = new PageServer();
        // never seen: the first page takes much longer than the others
        load(CardPage.blank(), 0, 0);
    }

    void shutDown() {
        pages.stop();
        web.shutDown();
    }

    void media(File folder) {
        pages.media(folder);
    }

    boolean hasMedia(String name) {
        return pages.mediaFile(name) != null;
    }

    void show(String html, long thinkLimit, Listener onEvents) {
        close();
        listener = onEvents;
        Game.inputHandler.addInputProcessor(input);
        load(html, 0, thinkLimit);
    }

    /** Swaps in another card of the same session, its clock starting at {@code elapsedMs}. */
    void replace(String html, long elapsedMs, long thinkLimit) {
        if (listener != null) {
            load(html, elapsedMs, thinkLimit);
        }
    }

    /** A bury/suspend found nothing else to show; the current card stays. */
    void noOtherCards() {
        if (listener != null) {
            busy = false;
            web.run("noOtherCards()");
        }
    }

    void close() {
        if (listener == null) {
            return;
        }
        listener = null;
        busy = false;
        sounds.stop();
        Game.inputHandler.removeInputProcessor(input);
        input.reset();
        // stops what the card was still doing
        web.load("about:blank");
        web.clear();
    }

    private void load(String html, long elapsedMs, long thinkLimit) {
        sounds.stop();
        thinkLimitMs = thinkLimit;
        startElapsedMs = elapsedMs;
        thinkMs = 0;
        revealed = false;
        timedOut = false;
        busy = false;
        loading = true;
        loadedAt = now();
        address = pages.page(html);
        web.load(address);
    }

    private static long now() {
        return System.nanoTime() / 1_000_000;
    }

    private long elapsed() {
        return Math.min(thinkLimitMs, now() - shownAt);
    }

    /** Called every frame, after the game was drawn. */
    void draw() {
        if (listener == null) {
            return;
        }
        if (loading) {
            Throwable error = web.error();
            if (error != null || now() - loadedAt > LOAD_LIMIT_MS) {
                Listener failed = listener;
                close();
                failed.onFailed(error);
                return;
            }
        } else if (!revealed && !busy && elapsed() >= thinkLimitMs) {
            revealed = true;
            timedOut = true;
            thinkMs = thinkLimitMs;
            web.run("timeUp()");
        }
        web.draw();
    }

    private void onMessage(String message) {
        if (listener == null || message == null || !message.startsWith(CardPage.MESSAGE)) {
            return;
        }
        JSONArray m = new JSONArray(message.substring(CardPage.MESSAGE.length()));
        String what = m.getString(0);
        if (what.equals("ready") && m.getString(1).equals(address)) {
            loading = false;
            shownAt = now() - startElapsedMs;
        }
        if (loading) {
            return; // from the page before
        }
        switch (what) {
            case "reveal":
                onReveal();
                break;
            case "grade":
                onGrade(m.getInt(1));
                break;
            case "back":
                onBackToQuestion();
                break;
            case "skip":
                onSkip(m.getString(1));
                break;
            case "undoSkip":
                onUndoSkip();
                break;
            case "play":
                sounds.play(files(new JSONArray(m.getString(1))));
                break;
            case "stopAudio":
                sounds.stop();
                break;
            default:
                break;
        }
    }

    private List<File> files(JSONArray clips) {
        List<File> files = new ArrayList<>();
        for (int i = 0; i < clips.length(); i++) {
            JSONObject clip = clips.getJSONObject(i);
            File file = clip.has("f") ? pages.mediaFile(clip.getString("f")) : null;
            if (file != null) {
                files.add(file);
            }
        }
        return files;
    }

    private void onReveal() {
        if (!revealed && !busy) {
            revealed = true;
            thinkMs = elapsed();
        }
    }

    /** Answer side back to the question; the clock carries on from where it stopped. */
    private void onBackToQuestion() {
        if (revealed && !timedOut && !busy) {
            revealed = false;
            shownAt = now() - thinkMs;
            web.run("showQuestion(" + thinkMs + ")");
        }
    }

    private void onSkip(String action) {
        if (!busy && !timedOut) {
            busy = true;
            listener.onSkip(action, revealed ? thinkMs : elapsed());
        }
    }

    private void onUndoSkip() {
        if (!busy && !revealed) {
            busy = true;
            listener.onUndoSkip();
        }
    }

    private void onGrade(int ease) {
        if (busy) {
            return;
        }
        onReveal();
        long total = now() - shownAt;
        Listener done = listener;
        close();
        done.onGraded(timedOut ? 1 : ease, thinkMs, total, timedOut);
    }

    /** What the page calls this key, or null if it has no use for it. */
    private static String hotkey(int keycode) {
        switch (keycode) {
            case Keys.SPACE:
            case Keys.ENTER:
            case Keys.NUMPAD_ENTER:
                return " ";
            case Keys.NUM_1:
            case Keys.NUMPAD_1:
                return "1";
            case Keys.NUM_2:
            case Keys.NUMPAD_2:
                return "2";
            case Keys.NUM_3:
            case Keys.NUMPAD_3:
                return "3";
            case Keys.NUM_4:
            case Keys.NUMPAD_4:
                return "4";
            default:
                return null;
        }
    }

    /**
     * Keeps the mouse and keys from the game while a card is up. Only what was already held down
     * when the card came still gets its release through, or the game would think it is held for good.
     */
    private class Input extends InputAdapter {

        private final Set<Integer> buttons = new HashSet<>();
        private final Set<Integer> keys = new HashSet<>();
        private int x, y;

        void reset() {
            buttons.clear();
            keys.clear();
        }

        @Override
        public boolean touchDown(int screenX, int screenY, int pointer, int button) {
            buttons.add(button);
            if (button == com.badlogic.gdx.Input.Buttons.LEFT) {
                web.mousePressed(screenX, screenY);
            }
            return true;
        }

        @Override
        public boolean touchUp(int screenX, int screenY, int pointer, int button) {
            if (!buttons.remove(button)) {
                return false;
            }
            if (button == com.badlogic.gdx.Input.Buttons.LEFT) {
                web.mouseReleased(screenX, screenY);
            }
            return true;
        }

        @Override
        public boolean touchDragged(int screenX, int screenY, int pointer) {
            return mouseMoved(screenX, screenY);
        }

        @Override
        public boolean mouseMoved(int screenX, int screenY) {
            x = screenX;
            y = screenY;
            web.mouseMoved(x, y);
            return true;
        }

        @Override
        public boolean scrolled(float amountX, float amountY) {
            web.scrolled(x, y, amountY);
            return true;
        }

        @Override
        public boolean keyDown(int keycode) {
            keys.add(keycode);
            String key = hotkey(keycode);
            // the page can't take any before it is there
            if (key != null && !loading && !UIUtils.ctrl() && !UIUtils.alt()) {
                web.run("hotkey('" + key + "')");
            }
            return true;
        }

        @Override
        public boolean keyUp(int keycode) {
            return keys.remove(keycode);
        }

        @Override
        public boolean keyTyped(char character) {
            return true;
        }
    }
}
