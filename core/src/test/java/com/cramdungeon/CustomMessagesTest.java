package com.cramdungeon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;

import org.junit.Test;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The texts of the Oni and the Kitsune are there in every language of the game, with the same placeholders. */
public class CustomMessagesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("%(?:(\\d+)\\$)?([ds%]?)");

    private static File file(String name, String language) {
        return new File("src/main/assets/messages/" + name + "/" + name + language + ".properties");
    }

    private static Properties load(String name, String language) throws IOException {
        File file = file(name, language);
        assertTrue(file + " is missing", file.exists());
        Properties texts = new Properties();
        try (Reader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            texts.load(reader);
        }
        return texts;
    }

    /** What each argument is used as, whatever order the text names them in. */
    private static Map<Integer, String> placeholders(String text) {
        Map<Integer, String> found = new TreeMap<>();
        Matcher matcher = PLACEHOLDER.matcher(text);
        int next = 1;
        while (matcher.find()) {
            String type = matcher.group(2);
            if (type.equals("%")) continue;
            found.put(matcher.group(1) != null ? Integer.parseInt(matcher.group(1)) : next++, type);
        }
        return found;
    }

    private static void sameKeys(String where, Properties english, Properties texts) {
        Set<String> missing = new TreeSet<>(english.stringPropertyNames());
        missing.removeAll(texts.stringPropertyNames());
        Set<String> unknown = new TreeSet<>(texts.stringPropertyNames());
        unknown.removeAll(english.stringPropertyNames());
        assertTrue(where + " lacks " + missing + ", has unknown " + unknown, missing.isEmpty() && unknown.isEmpty());
    }

    @Test
    public void everyLanguageHasEveryText() throws IOException {
        Properties english = load("custom", "");
        for (Languages language : Languages.values()) {
            if (language == Languages.ENGLISH) continue;
            Properties texts = load("custom", "_" + language.code());
            sameKeys(language.name(), english, texts);
            for (String key : english.stringPropertyNames()) {
                String where = language.name() + " " + key;
                assertEquals(where, placeholders(english.getProperty(key)), placeholders(texts.getProperty(key)));
                assertEquals(where + " highlights", 0, texts.getProperty(key).replaceAll("[^_]", "").length() % 2);
            }
        }
    }

    @Test
    public void flashcardTextsAreComplete() throws IOException {
        Properties english = load("cram", "");
        for (Languages language : Languages.values()) {
            // there's no Arabic translation of these
            if (language == Languages.ENGLISH || language == Languages.ARABIC) continue;
            sameKeys(language.name(), english, load("cram", "_" + language.code()));
        }
    }

    @Test
    public void textsWithoutCardsBelongToAnother() throws IOException {
        Properties english = load("custom", "");
        for (String key : english.stringPropertyNames()) {
            if (!key.endsWith(Txt.NO_CARDS)) continue;
            assertTrue(key, english.containsKey(key.substring(0, key.length() - Txt.NO_CARDS.length())));
            assertTrue(key, !english.getProperty(key).matches("(?i).*\\b(cards?|answers?)\\b.*"));
        }
    }
}
