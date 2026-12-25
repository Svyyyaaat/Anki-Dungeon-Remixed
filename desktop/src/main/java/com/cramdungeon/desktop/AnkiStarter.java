package com.cramdungeon.desktop;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Finds the Anki that has the add-on, and opens it without its window (see anki-addon/cram_dungeon/background.py). */
final class AnkiStarter {

    private static final String BACKGROUND = "CRAM_DUNGEON_BACKGROUND";
    private static final String LIBRARIES = "LD_LIBRARY_PATH";
    private static final String FLATPAK = "net.ankiweb.Anki";

    private AnkiStarter() {
    }

    /** What opens Anki, or null if there is none with the add-on. With several, it's the one used last. */
    static List<String> command() {
        List<String> found = null;
        long lastUsed = -1;
        for (Install i : installs()) {
            // without the add-on the game couldn't talk to it
            if (!new File(i.data, "addons21/cram_dungeon").isDirectory()) {
                continue;
            }
            long used = new File(i.data, "prefs21.db").lastModified();
            if (used > lastUsed) {
                lastUsed = used;
                found = i.command;
            }
        }
        return found;
    }

    static Process start(List<String> command) throws IOException {
        ProcessBuilder b = new ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        Map<String, String> env = b.environment();
        env.put(BACKGROUND, "1");
        // the packaged game's launcher adds the game's own folder at the end, which is no business of Anki's
        String libraries = env.get(LIBRARIES);
        if (libraries != null && env.containsKey("_JPACKAGE_LAUNCHER")) {
            String before = libraries.substring(0, Math.max(0, libraries.lastIndexOf(':')));
            if (before.isEmpty()) {
                env.remove(LIBRARIES);
            } else {
                env.put(LIBRARIES, before);
            }
        }
        return b.start();
    }

    private static List<Install> installs() {
        List<Install> all = new ArrayList<>();
        String home = System.getProperty("user.home");
        if (System.getProperty("os.name").startsWith("Windows")) {
            File data = new File(env("APPDATA", home + "/AppData/Roaming"), "Anki2");
            // installed for this user, or for everyone
            addIfThere(all, data, new File(env("LOCALAPPDATA", home + "/AppData/Local"), "Programs/Anki/anki.exe"));
            addIfThere(all, data, new File(env("ProgramFiles", "C:/Program Files"), "Anki/anki.exe"));
            return all;
        }
        File data = new File(env("XDG_DATA_HOME", home + "/.local/share"), "Anki2");
        for (String dir : env("PATH", "/usr/local/bin:/usr/bin").split(File.pathSeparator)) {
            addIfThere(all, data, new File(dir, "anki"));
        }
        if (new File("/var/lib/flatpak/app/" + FLATPAK).isDirectory()
                || new File(home, ".local/share/flatpak/app/" + FLATPAK).isDirectory()) {
            all.add(new Install(new File(home, ".var/app/" + FLATPAK + "/data/Anki2"),
                    List.of("flatpak", "run", "--env=" + BACKGROUND + "=1", FLATPAK)));
        }
        return all;
    }

    private static void addIfThere(List<Install> all, File data, File program) {
        if (program.isFile()) {
            all.add(new Install(data, List.of(program.getPath())));
        }
    }

    private static String env(String name, String otherwise) {
        String value = System.getenv(name);
        return value == null || value.isEmpty() ? otherwise : value;
    }

    private record Install(File data, List<String> command) {
    }
}
