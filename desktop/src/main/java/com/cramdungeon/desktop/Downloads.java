package com.cramdungeon.desktop;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** The player's folder for downloads. */
public final class Downloads {

    private static final boolean WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("windows");

    private Downloads() {
    }

    public static File folder() {
        final File home = new File(System.getProperty("user.home"));
        if (!WINDOWS) {
            // it has another name in other languages
            final String told = ask("xdg-user-dir", "DOWNLOAD");
            if (told != null && new File(told).isDirectory()) return new File(told);
        }
        final File usual = new File(home, "Downloads");
        return usual.isDirectory() ? usual : home;
    }

    /** Opens the folder of {@code file}, on Windows with the file selected. */
    public static boolean show(File file) {
        try {
            if (WINDOWS) {
                // explorer wants its quotes in the middle, which a list of arguments wouldn't leave there
                Runtime.getRuntime().exec("explorer.exe /select,\"" + file.getAbsolutePath() + "\"");
            } else {
                new ProcessBuilder("xdg-open", file.getParent())
                        .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
            }
            return true;
        } catch (IOException e) {
            System.err.println("[update] can't show " + file + ": " + e);
            return false;
        }
    }

    private static String ask(String... command) {
        try {
            final Process process = new ProcessBuilder(command)
                    .redirectError(ProcessBuilder.Redirect.DISCARD).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                final String line = reader.readLine();
                process.waitFor(2, TimeUnit.SECONDS);
                return line == null || line.isEmpty() ? null : line;
            }
        } catch (IOException e) {
            return null; // not there
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
