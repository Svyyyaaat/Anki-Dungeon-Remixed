package com.cramdungeon;

import com.watabou.utils.GameSettings;

public final class AnkiPrefs {
    public static final String ENABLED = "anki_enabled";
    public static final String DECK_ID = "anki_deck_id";
    public static final String DECK_NAME = "anki_deck_name";
    public static final String THINK_TIME = "anki_think_time";
    public static final String SIMPLE_GRADING = "anki_simple_grading";
    public static final String TTS = "anki_tts";
    public static final String AUTOSTART = "anki_autostart";
    public static final String CARD_VOLUME = "anki_card_volume";
    public static final String CARD_MUTE = "anki_card_mute";
    public static final String FREQUENCY = "anki_frequency";
    public static final String SOFT_START = "anki_soft_start";
    public static final String KANJI_MODE = "anki_kanji_mode";
    public static final String KANJI_ASKED = "anki_kanji_asked";
    public static final String KANJI_DECK = "anki_kanji_deck";
    public static final String DRAW_TIME = "anki_draw_time";

    public static final String TRIGGER_COMBAT = "anki_trigger_combat";
    public static final String TRIGGER_ITEMS = "anki_trigger_items";
    public static final String TRIGGER_PICKUP = "anki_trigger_pickup";
    public static final String TRIGGER_SNEAK = "anki_trigger_sneak";
    public static final String TRIGGER_SEARCH = "anki_trigger_search";

    public static final int MIN_THINK_TIME = 5;
    public static final int MAX_THINK_TIME = 60;
    public static final int DEFAULT_THINK_TIME = 20;
    public static final int MIN_DRAW_TIME = 10;
    public static final int MAX_DRAW_TIME = 120;
    public static final int DEFAULT_DRAW_TIME = 45;

    private AnkiPrefs() {
    }

    public static boolean enabled() {
        return GameSettings.getBoolean(ENABLED, true);
    }

    public static void enabled(boolean value) {
        GameSettings.put(ENABLED, value);
    }

    public static long deckId() {
        return GameSettings.getLong(DECK_ID, -1);
    }

    public static String deckName() {
        return GameSettings.getString(DECK_NAME, "");
    }

    public static void deck(long id, String name) {
        GameSettings.put(DECK_ID, id);
        GameSettings.put(DECK_NAME, name);
    }

    public static boolean hasDeck() {
        return deckId() != -1;
    }

    public static int thinkTimeSeconds() {
        return GameSettings.getInt(THINK_TIME, DEFAULT_THINK_TIME, MIN_THINK_TIME, MAX_THINK_TIME);
    }

    public static void thinkTimeSeconds(int value) {
        GameSettings.put(THINK_TIME, value);
    }

    public static boolean simpleGrading() {
        return GameSettings.getBoolean(SIMPLE_GRADING, true);
    }

    public static void simpleGrading(boolean value) {
        GameSettings.put(SIMPLE_GRADING, value);
    }

    /** Read {{tts}} fields aloud with the device's text-to-speech. */
    public static boolean tts() {
        return GameSettings.getBoolean(TTS, true);
    }

    public static void tts(boolean value) {
        GameSettings.put(TTS, value);
    }

    /** On a computer: open Anki along with the game. */
    public static boolean autostart() {
        return GameSettings.getBoolean(AUTOSTART, true);
    }

    public static void autostart(boolean value) {
        GameSettings.put(AUTOSTART, value);
    }

    /** Card audio volume, 0..10 like the game's music and sound sliders. */
    public static int cardVolume() {
        return GameSettings.getInt(CARD_VOLUME, 10, 0, 10);
    }

    public static void cardVolume(int value) {
        GameSettings.put(CARD_VOLUME, value);
    }

    public static boolean cardMuted() {
        return GameSettings.getBoolean(CARD_MUTE, false);
    }

    public static void cardMuted(boolean value) {
        GameSettings.put(CARD_MUTE, value);
    }

    /** The same curve the game uses for its own volume sliders. */
    public static float cardVolumeLevel() {
        if (cardMuted()) {
            return 0f;
        }
        int v = cardVolume();
        return v * v / 100f;
    }

    public static AnkiMomentum.Frequency frequency() {
        String name = GameSettings.getString(FREQUENCY, AnkiMomentum.Frequency.OFTEN.name());
        for (AnkiMomentum.Frequency f : AnkiMomentum.Frequency.values()) {
            if (f.name().equals(name)) {
                return f;
            }
        }
        return AnkiMomentum.Frequency.OFTEN;
    }

    public static void frequency(AnkiMomentum.Frequency value) {
        GameSettings.put(FREQUENCY, value.name());
    }

    /** Answer writing cards that carry stroke data by drawing the kanji. */
    public static boolean drawKanji() {
        return kanjiMode() != KanjiSetup.Mode.OFF;
    }

    public static KanjiSetup.Mode kanjiMode() {
        String name = GameSettings.getString(KANJI_MODE, KanjiSetup.Mode.OFF.name());
        for (KanjiSetup.Mode m : KanjiSetup.Mode.values()) {
            if (m.name().equals(name)) {
                return m;
            }
        }
        return KanjiSetup.Mode.OFF;
    }

    public static void kanjiMode(KanjiSetup.Mode value) {
        if (value != kanjiMode()) {
            kanjiDeck(-1);
        }
        GameSettings.put(KANJI_MODE, value.name());
    }

    /** The kanji deck of the current mode, studied once the main deck is done; -1 if not known yet. */
    public static long kanjiDeck() {
        return GameSettings.getLong(KANJI_DECK, -1);
    }

    public static void kanjiDeck(long id) {
        GameSettings.put(KANJI_DECK, id);
    }

    /** Whether the player was asked which kanji practice they want. */
    public static boolean kanjiAsked() {
        return GameSettings.getBoolean(KANJI_ASKED, false);
    }

    public static void kanjiAsked(boolean value) {
        GameSettings.put(KANJI_ASKED, value);
    }

    public static int drawTimeSeconds() {
        return GameSettings.getInt(DRAW_TIME, DEFAULT_DRAW_TIME, MIN_DRAW_TIME, MAX_DRAW_TIME);
    }

    public static void drawTimeSeconds(int value) {
        GameSettings.put(DRAW_TIME, value);
    }

    /** No cards for the first few checks after starting or loading a game. */
    public static boolean softStart() {
        return GameSettings.getBoolean(SOFT_START, false);
    }

    public static void softStart(boolean value) {
        GameSettings.put(SOFT_START, value);
    }

    public static boolean trigger(String key) {
        return GameSettings.getBoolean(key, true);
    }

    public static void trigger(String key, boolean value) {
        GameSettings.put(key, value);
    }
}
