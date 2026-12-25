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

    private static final int LONGEST_WAIT_MS = 700;

    private static final Pattern PLAY_TAG = Pattern.compile("\\[anki:play:[qa]:(\\d+)\\]");
    private static final Pattern SRC_ATTR = Pattern.compile("\\bsrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')",
            Pattern.CASE_INSENSITIVE);

    private static final String[] TEXTS = {
            "back", "bury", "suspend", "new_card", "honesty", "show_answer", "again", "again_sub", "hard",
            "good", "good_sub", "easy", "times_up", "continue", "continue_sub", "no_other", "image_missing",
            "media_missing", "check", "draw_correct", "draw_wrong", "disagree", "disagree_sub", "draw_accepted",
            "counts_good"};

    // The page's way back to the game; on Android that is an object of the web view. Goes in front of
    // the page's own script. A card and each of its sides are shown once their fonts and pictures are
    // there, not piece by piece. "ready" tells the game that the clock starts now; what the page has to
    // say before that waits for it.
    private static final String BRIDGE = ";\n"
            + "var AnkiBridge = {};\n"
            // a card's scripts have names of their own
            + "(function () {\n"
            // not location.href: a card can change that
            + "    var early = [], changes = 0, hidden = true, address = '" + PageServer.ADDRESS + "';\n"
            + "    function send(m) { alert('" + MESSAGE + "' + JSON.stringify(m)); }\n"
            + "    function hold() { changes++; hidden = true; alert('" + WebPanel.HOLD + "' + address); }\n"
            + "    function show(color) { alert('" + WebPanel.SHOW + "' + color + ' ' + address); }\n"
            // outside the body, which has the card's styles
            + "    var mark = document.documentElement.appendChild(document.createElement('div'));\n"
            + "    ['reveal', 'grade', 'back', 'undoSkip', 'play', 'stopAudio', 'skip'].forEach(function (what) {\n"
            + "        AnkiBridge[what] = function (value) {\n"
            + "            var m = [what, value === undefined ? null : value];\n"
            + "            if (early) { early.push(m); return; }\n"
            // the page has already dropped its buttons, and is gone in a moment
            + "            if (what === 'grade') { hold(); }\n"
            + "            send(m);\n"
            + "        };\n"
            + "    });\n"
            + "    function showWhenComplete(then) {\n"
            + "        var change = ++changes, complete = false;\n"
            + "        function frames(n) {\n"
            + "            if (n > 0) { requestAnimationFrame(function () { frames(n - 1); }); return; }\n"
            + "            if (change !== changes) { return; }\n"
            + "            hidden = false;\n"
            + "            var color = 1 + Math.floor(Math.random() * 0xFFFFFE);\n"
            + "            mark.style.cssText = 'all: initial; position: fixed; left: 0; top: 0; width: 1px;'\n"
            + "                + 'height: 1px; z-index: 2147483647; pointer-events: none; background: #'\n"
            + "                + ('00000' + color.toString(16)).slice(-6);\n"
            + "            show(color);\n"
            // should a card's styles have changed the mark after all
            + "            setTimeout(function () { if (change === changes) { show(0); } }, 300);\n"
            + "            lock();\n"
            + "            if (then) { then(); }\n"
            + "        }\n"
            // a page isn't always drawn at once
            + "        function done() { if (!complete) { complete = true; frames(3); } }\n"
            // fonts are only fetched once something is laid out with them
            + "        document.body.offsetWidth;\n"
            + "        var parts = [document.fonts ? document.fonts.ready : null];\n"
            + "        Array.prototype.forEach.call(document.images, function (img) {\n"
            + "            if (img.complete) { return; }\n"
            + "            parts.push(new Promise(function (loaded) {\n"
            + "                img.addEventListener('load', loaded);\n"
            + "                img.addEventListener('error', loaded);\n"
            + "            }));\n"
            + "        });\n"
            + "        Promise.all(parts).then(done);\n"
            // a picture from the internet can take its time
            + "        setTimeout(done, " + LONGEST_WAIT_MS + ");\n"
            + "    }\n"
            + "    function steady(swap) {\n"
            + "        return function () { hold(); swap(); showWhenComplete(); };\n"
            + "    }\n"
            // no clicks on buttons nobody can see yet
            + "    var locked = isLocked;\n"
            + "    isLocked = function () { return hidden || locked(); };\n"
            + "    swapToAnswer = steady(swapToAnswer);\n"
            + "    swapToQuestion = steady(swapToQuestion);\n"
            // the next card is there in a moment, usually: no need to show this one without its buttons
            + "    var setBusy = busy, waiting;\n"
            + "    busy = function () {\n"
            + "        hold();\n"
            + "        setBusy();\n"
            + "        waiting = setTimeout(showWhenComplete, " + LONGEST_WAIT_MS + ");\n"
            + "    };\n"
            + "    var noOthers = noOtherCards;\n"
            + "    noOtherCards = steady(function () { clearTimeout(waiting); noOthers(); });\n"
            // after the page's own script
            + "    setTimeout(function () {\n"
            + "        showWhenComplete(function () {\n"
            + "            var held = early;\n"
            + "            early = null;\n"
            + "            send(['ready', address]);\n"
            + "            runClock(CONFIG.startElapsedMs);\n"
            + "            held.forEach(send);\n"
            + "        });\n"
            + "    }, 0);\n"
            + "})()";

    // the browser smooths small pictures it enlarges, so the borders come enlarged: see PageServer
    private static final Pattern BORDER = Pattern.compile("(border-image: url\\(\"_cram/\\w+\\.png\"\\)) (\\d+) fill");
    // on a phone there are none
    private static final String SCROLLBARS = "<style>\n"
            + "#content::-webkit-scrollbar, #content ::-webkit-scrollbar { width: 10px; height: 10px; }\n"
            + "::-webkit-scrollbar-track, ::-webkit-scrollbar-corner { background: #1d1e1a; }\n"
            + "::-webkit-scrollbar-thumb { background: #7b8073; }\n"
            + "</style>\n</head>";

    private CardPage() {
    }

    /** A card with nothing to ask. */
    static String blank() {
        JSONObject card = new JSONObject().put("css", "").put("question", "<b>a\u3042\u4e9c</b>a\u3042\u4e9c")
                .put("answer", "").put("questionAudio", new JSONArray()).put("answerAudio", new JSONArray()).put("isNew", false);
        return build(card, new CardRequest("", 1000, true), 1000, 0, false, name -> true);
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

        String page = Gdx.files.internal("anki/card.html").readString("UTF-8")
                .replace("</head>", SCROLLBARS);
        return BORDER.matcher(page)
                .replaceAll(m -> m.group(1) + " " + Integer.parseInt(m.group(2)) * PageServer.ENLARGED + " fill")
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
