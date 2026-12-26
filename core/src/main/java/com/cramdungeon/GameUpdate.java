package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.SPDSettings;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.AvailableUpdateData;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.UpdateService;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.Updates;
import com.shatteredpixel.shatteredpixeldungeon.services.updates.Versions;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndMessage;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.watabou.noosa.ColorBlock;
import com.watabou.noosa.Game;
import com.watabou.utils.DeviceCompat;
import com.watabou.utils.GameSettings;

import java.io.File;

/**
 * Newer versions of the game, from its releases on GitHub. It looks for them by itself on the title
 * screen, but nothing is ever downloaded before the player says so.
 */
public final class GameUpdate {

    // the version the player has already been asked about
    private static final String OFFERED = "update_offered";

    private GameUpdate() {
    }

    static String text(String key, Object... args) {
        return Messages.get(GameUpdate.class, key, args);
    }

    /** The version of this game as players should see it. */
    public static String version() {
        final String numbers = Versions.numbers(Game.version);
        return numbers == null ? Game.version : numbers;
    }

    public static boolean supported() {
        return Updates.supportsUpdatePrompts();
    }

    /** Asks about an update that the title screen found by itself. Only once for each version: the button stays. */
    public static boolean offerOnce() {
        final AvailableUpdateData update = Updates.updateData();
        if (update == null || update.versionName.equals(GameSettings.getString(OFFERED, ""))) return false;
        offer(update);
        return true;
    }

    /** The button. */
    public static void check() {
        if (Updates.updateAvailable()) {
            offer(Updates.updateData());
            return;
        }
        final Window searching = new WndMessage(text("searching"));
        show(searching);
        Updates.checkNow(new UpdateService.UpdateResultCallback() {
            @Override
            public void onUpdateAvailable(AvailableUpdateData update) {
                then(() -> offer(update));
            }

            @Override
            public void onNoUpdateFound() {
                then(() -> show(new WndMessage(text("newest", version()))));
            }

            @Override
            public void onConnectionFailed() {
                then(() -> show(new WndMessage(text("no_connection"))));
            }

            private void then(Runnable next) {
                Game.runOnRenderThread(() -> {
                    // closed in the meantime
                    if (searching.parent == null) return;
                    searching.hide();
                    next.run();
                });
            }
        });
    }

    private static void show(Window window) {
        Game.scene().addToFront(window);
    }

    private static void offer(AvailableUpdateData update) {
        GameSettings.put(OFFERED, update.versionName);
        final File folder = update.fileURL == null ? null : Game.platform.updateFolder();
        // where the game can't do it, the website can
        final String get = folder == null ? text("website") : text("download");
        final String question = folder == null ? text("offer_website") : text("offer", megabytes(update.fileSize));
        show(new WndOptions(text("available", update.versionName), question,
                get, text("whats_new"), text("later")) {
            @Override
            protected void onSelect(int index) {
                if (index == 0 && folder != null) {
                    download(update, folder);
                } else if (index <= 1) {
                    Game.platform.openURI(update.URL);
                }
            }
        });
    }

    private static int megabytes(long bytes) {
        return (int) Math.max(1, Math.round(bytes / 1e6));
    }

    private static void download(AvailableUpdateData update, File folder) {
        // CramDungeon-Android.apk -> CramDungeon-Android-4.1.0.apk
        final int end = update.fileName.indexOf('.');
        final File file = new File(folder, update.fileName.substring(0, end) + "-" + update.versionName
                + update.fileName.substring(end));
        final Download download = new Download(update.fileURL, file, update.fileSize, update.fileSHA256);
        show(new Progress(update, download, () -> ready(update, file), () -> failed(update, folder)));
        download.start();
    }

    private static void failed(AvailableUpdateData update, File folder) {
        show(new WndOptions(text("available", update.versionName), text("failed"),
                text("retry"), text("website"), text("later")) {
            @Override
            protected void onSelect(int index) {
                if (index == 0) {
                    download(update, folder);
                } else if (index == 1) {
                    Game.platform.openURI(update.URL);
                }
            }
        });
    }

    private static void ready(AvailableUpdateData update, File file) {
        if (DeviceCompat.isDesktop()) {
            show(new WndOptions(text("ready", update.versionName), text("ready_computer", file.getName()),
                    text("show_file"), text("ok")) {
                @Override
                protected void onSelect(int index) {
                    if (index == 0) open(update, file);
                }
            });
        } else {
            // Android asks before it installs anything, so there's no need to ask here as well
            install(update, file);
        }
    }

    private static void install(AvailableUpdateData update, File file) {
        // for when the player comes back without having installed it
        show(new WndOptions(text("ready", update.versionName), text("ready_phone"),
                text("install"), text("later")) {
            @Override
            protected void onSelect(int index) {
                if (index == 0) install(update, file);
            }
        });
        open(update, file);
    }

    private static void open(AvailableUpdateData update, File file) {
        if (!Game.platform.openUpdate(file)) Game.platform.openURI(update.URL);
    }

    /** How far the download is. */
    private static class Progress extends Window {

        private static final int WIDTH = 120;
        private static final int GAP = 4;
        private static final int BAR = 6;

        private final AvailableUpdateData update;
        private final Download download;
        private final Runnable onDone;
        private final Runnable onFailed;
        private final RenderedTextBlock label;
        private final ColorBlock bar;
        private int shown = -1;

        Progress(AvailableUpdateData update, Download download, Runnable onDone, Runnable onFailed) {
            this.update = update;
            this.download = download;
            this.onDone = onDone;
            this.onFailed = onFailed;

            label = PixelScene.renderTextBlock(6);
            label.maxWidth(WIDTH);
            add(label);
            showPercent();
            label.setPos(0, 0);

            final ColorBlock back = new ColorBlock(WIDTH, BAR, 0xFF222222);
            back.y = label.bottom() + GAP;
            add(back);
            bar = new ColorBlock(1, BAR, 0xFF44AA44);
            bar.y = back.y;
            add(bar);

            final RedButton cancel = new RedButton(text("cancel")) {
                @Override
                protected void onClick() {
                    hide();
                }
            };
            cancel.setRect(0, back.y + BAR + GAP, WIDTH, 18);
            add(cancel);
            resize(WIDTH, (int) cancel.bottom());
        }

        private void showPercent() {
            final int percent = download.percent();
            if (percent == shown) return;
            shown = percent;
            label.text(text("downloading", update.versionName, percent));
        }

        @Override
        public void update() {
            super.update();
            if (parent == null) return;
            showPercent();
            bar.size(Math.max(1, WIDTH * shown / 100f), BAR);
            if (download.finished() || download.failed()) {
                hide();
                (download.finished() ? onDone : onFailed).run();
            }
        }

        @Override
        public void onBackPressed() {
            // a tap next to the window shouldn't stop it, only the button
        }

        @Override
        public void destroy() {
            super.destroy();
            download.cancel();
        }
    }
}
