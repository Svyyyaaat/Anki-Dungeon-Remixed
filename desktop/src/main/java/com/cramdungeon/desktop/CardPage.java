package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.cramdungeon.CardRequest;
import com.cramdungeon.Txt;

import org.json.JSONArray;
import org.json.JSONObject;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Fills in anki/card.html, the same page as on Android, for a card from the add-on. */
final class CardPage {

    /** What the page sends starts with this, so a card's own alert() isn't taken for it. */
    static final String MESSAGE = "cram:";

    private static final Pattern PLAY_TAG = Pattern.compile("\\[anki:play:[qa]:(\\d+)\\]");
    private static final Pattern SRC_ATTR = Pattern.compile("\\bsrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
            Pattern.CASE_INSENSITIVE);

    private static final String[] TEXTS = {
            "back", "bury", "suspend", "new_card", "honesty", "show_answer", "again", "again_sub", "hard",
            "good", "good_sub", "easy", "times_up", "continue", "continue_sub", "no_other", "image_missing",
            "media_missing", "check", "draw_correct", "draw_wrong", "disagree", "disagree_sub", "draw_accepted",
            "counts_good"};

    // The page's way back to the game; on Android that is an object of the web view. Goes in front of
    // the page's own script. "ready" tells the game that the clock starts now.
    private static final String BRIDGE = ";\n"
            + "function tellGame(what, value) { alert('" + MESSAGE + "' + JSON.stringify([what, value])); }\n"
            + "var AnkiBridge = {};\n"
            + "['reveal', 'grade', 'back', 'undoSkip', 'play', 'stopAudio', 'skip'].forEach(function (what) {\n"
            + "    AnkiBridge[what] = function (value) { tellGame(what, value === undefined ? null : value); };\n"
            + "});\n"
            + "tellGame('ready', null)";

    private CardPage() {
    }

    static String build(JSONObject card, CardRequest request, long limitMs, long startElapsedMs, boolean canUndo,
                        Predicate<String> hasMedia) {
        String question = card.getString("question");
        String answer = card.getString("answer");
        JSONArray questionAudio = card.getJSONArray("questionAudio");
        JSONArray answerAudio = card.getJSONArray("answerAudio");

        JSONObject text = new JSONObject();
        for (String key : TEXTS) {
            text.put(key, Txt.get("card." + key));
        }
        JSONObject config = new JSONObject()
                .put("title", request.title)
                .put("thinkMs", limitMs)
                .put("simple", request.simpleGrading)
                .put("startElapsedMs", startElapsedMs)
                .put("canUndo", canUndo)
                .put("missingMedia", missingMedia(hasMedia, question + answer, questionAudio, answerAudio))
                .put("newCard", card.getBoolean("isNew"))
                .put("text", text);

        return Gdx.files.internal("anki/card.html").readString("UTF-8")
                // "</" would end the script early
                .replace("%%CONFIG%%", config.toString().replace("</", "<\\/") + BRIDGE)
                .replace("%%CSS%%", card.getString("css"))
                .replace("%%QUESTION%%", withButtons(question, questionAudio))
                .replace("%%ANSWER%%", withButtons(answer, answerAudio));
    }

    /** Sound references become play buttons; the page plays them by itself. */
    private static String withButtons(String html, JSONArray audio) {
        Matcher m = PLAY_TAG.matcher(html);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            JSONObject clip = audio.optJSONObject(Integer.parseInt(m.group(1)));
            String button = "";
            // text to speech has no "file": there are no voices here yet, so no button either
            if (clip != null && clip.has("file")) {
                String name = escape(clip.getString("file"));
                button = "<button class=\"snd\" data-snd=\"" + name + "\" title=\"" + name + "\">\u25B6</button>";
            }
            m.appendReplacement(out, Matcher.quoteReplacement(button));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static int missingMedia(Predicate<String> hasMedia, String html, JSONArray... audio) {
        Set<String> names = new HashSet<>();
        Matcher src = SRC_ATTR.matcher(html);
        while (src.find()) {
            String value = (src.group(1) != null ? src.group(1) : src.group(2)).trim();
            // remote images and inline data aren't card media
            if (!value.isEmpty() && !value.contains("/") && !value.contains(":")) {
                names.add(decode(value));
            }
        }
        for (JSONArray side : audio) {
            for (int i = 0; i < side.length(); i++) {
                if (side.getJSONObject(i).has("file")) {
                    names.add(side.getJSONObject(i).getString("file"));
                }
            }
        }
        names.removeIf(hasMedia);
        return names.size();
    }

    private static String decode(String url) {
        String s = url.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'");
        try {
            return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return s;
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
