package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.cramdungeon.AnkiCheck;
import com.cramdungeon.AnkiPlatform;
import com.cramdungeon.CardOutcome;
import com.cramdungeon.CardRequest;
import com.shatteredpixel.shatteredpixeldungeon.desktop.DesktopLauncher;
import com.sun.net.httpserver.HttpServer;

import org.json.JSONArray;
import org.json.JSONObject;
import org.lwjgl.glfw.GLFW;

import java.io.File;
import java.io.PrintStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Starts the real game with a stand-in for Anki, answers one card with the mouse and checks that
 * "Anki" got the answer. Leaves screenshots and a log in the folder given as the first argument.
 * See desktop/check-package.sh, which runs it in the packaged game.
 */
public final class CardCheck {

    private static final long CARD = 42;
    // of the picture on the answer side
    private static final int CYAN = 0x00FFFFFF;
    // marks that the card's script saw a difference between two characters: empty boxes look the same
    private static final int MAGENTA = 0xFF00FFFF;
    private static final int CARD_BACKGROUND = 0x2B2C27FF;
    private static final String COMPARE = "<script>(function () {"
            + "function draw(c, weight) {"
            + "  var canvas = document.createElement('canvas'), x = canvas.getContext('2d');"
            + "  canvas.width = canvas.height = 40; x.font = weight + ' 32px sans-serif'; x.fillText(c, 2, 34);"
            + "  return canvas.toDataURL(); }"
            + "if (draw('太', 'normal') !== draw('陽', 'normal') && draw('太', 'bold') !== draw('陽', 'bold')"
            + "    && draw('汉', 'normal') !== draw('한', 'normal')"
            // not on Windows: JavaFX finds no bold Japanese font there
            + "    && (navigator.platform.indexOf('Win') === 0 || draw('太', 'normal') !== draw('太', 'bold')"
            + "        && draw('a', 'normal') !== draw('a', 'bold')))"
            + "  document.write('<div style=\"width:60px;height:20px;background:#f0f\"></div>');"
            + "})()</script>";

    private static final CompletableFuture<JSONObject> finished = new CompletableFuture<>();
    private static final CompletableFuture<CardOutcome> outcome = new CompletableFuture<>();
    private static File out, media;
    private static volatile String failure = "the game closed too early";

    private CardCheck() {
    }

    public static void main(String[] args) throws Exception {
        out = new File(args[0]).getAbsoluteFile();
        out.mkdirs();
        media = Files.createTempDirectory("cram-media").toFile();
        // the packaged game has no console on Windows
        PrintStream log = new PrintStream(new File(out, "log.txt"), "UTF-8");
        System.setOut(log);
        System.setErr(log);

        HttpServer anki = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        anki.createContext("/", x -> {
            try (x) {
                JSONObject request = new JSONObject(
                        new String(AnkiClient.readAll(x.getRequestBody()), StandardCharsets.UTF_8));
                byte[] reply = new JSONObject().put("result", reply(request)).toString()
                        .getBytes(StandardCharsets.UTF_8);
                x.sendResponseHeaders(200, reply.length);
                x.getResponseBody().write(reply);
            }
        });
        anki.start();
        System.setProperty("cram.anki.port", String.valueOf(anki.getAddress().getPort()));

        Thread player = new Thread(() -> {
            try {
                play();
                failure = null;
            } catch (Throwable e) {
                failure = String.valueOf(e);
                e.printStackTrace();
            }
            Gdx.app.exit();
        }, "player");
        player.setDaemon(true);
        player.start();

        DesktopLauncher.main(new String[0]);

        // from here on the program has to end by itself
        anki.stop(0);
        System.out.println(failure == null ? "PASSED" : "FAILED: " + failure);
        if (failure != null) {
            System.exit(1);
        }
    }

    private static Object reply(JSONObject request) {
        switch (request.getString("action")) {
            case "status":
                return new JSONObject().put("ready", true).put("media", media.getPath());
            case "next":
                return new JSONObject().put("id", CARD).put("isNew", true).put("css", ".card { font-size: 28px; }")
                        .put("question", "<ruby>太陽<rt>たいよう</rt></ruby> <b>太陽 bold</b> 直 汉 한" + COMPARE)
                        .put("answer", "<ruby>太陽<rt>たいよう</rt></ruby> sun<br><img src=\"sun%20日.png\">")
                        .put("questionAudio", new JSONArray()).put("answerAudio", new JSONArray());
            case "stay":
                return true;
            case "finish":
                finished.complete(request.getJSONObject("params"));
                return new JSONObject().put("saved", true);
            default:
                throw new IllegalArgumentException(request.toString());
        }
    }

    private static void play() throws Exception {
        for (int i = 0; Gdx.app == null || AnkiCheck.platform() == null
                || AnkiCheck.platform().status() != AnkiPlatform.Status.READY; i++) {
            give(i < 600, "the game found Anki");
            Thread.sleep(100);
        }
        System.out.println("ok: the game found Anki");
        // past the fade into the first screen
        Thread.sleep(2000);
        // as big as it gets: the card is enlarged in a big window
        onGame(() -> Gdx.graphics.setWindowedMode(Gdx.graphics.getDisplayMode().width,
                Gdx.graphics.getDisplayMode().height));
        Thread.sleep(1000);
        String sizes = onGame(() -> {
            Pixmap picture = new Pixmap(120, 80, Pixmap.Format.RGBA8888);
            picture.setColor(CYAN);
            picture.fill();
            PixmapIO.writePNG(new FileHandle(new File(media, "sun 日.png")), picture);
            picture.dispose();
            AnkiCheck.platform().presentCard(1, new CardRequest("Checking", 60_000, true), outcome::complete);
            return Gdx.graphics.getWidth() + "x" + Gdx.graphics.getHeight() + " window, "
                    + Gdx.graphics.getBackBufferWidth() + "x" + Gdx.graphics.getBackBufferHeight() + " pixels, "
                    + Gdx.gl.glGetString(GL20.GL_RENDERER) + (GLFW.glfwGetPlatform() == GLFW.GLFW_PLATFORM_WAYLAND
                    ? ", Wayland" : "");
        });
        System.out.println(sizes);

        Shot question = waitForButtons("question");
        require(question.count(CYAN) == 0, "the answer is hidden at first");
        require(question.count(MAGENTA) > 500, "the characters on the card have a font, and bold ones too");
        require(question.isSharp(MAGENTA), "the card isn't blurred");
        click((question.left + question.right) / 2, question.middle());
        Thread.sleep(2000);

        Shot answer = waitForButtons("answer");
        require(answer.count(CYAN) > 1000, "the picture on the answer side is there");
        // the last button is Good
        click(answer.right - (answer.right - answer.left) / 10, answer.middle());

        JSONObject graded = finished.get(10, TimeUnit.SECONDS).getJSONObject("answer");
        System.out.println("Anki got " + graded);
        require(graded.getLong("id") == CARD && graded.getInt("ease") == 3, "Anki got Good for this card");
        require(outcome.get(5, TimeUnit.SECONDS) != null, "the game goes on");
        Thread.sleep(500);
        new Shot("afterwards");
    }

    private static void give(boolean moreTime, String what) {
        if (!moreTime) {
            throw new AssertionError("still not true: " + what);
        }
    }

    private static void require(boolean ok, String what) {
        if (!ok) {
            throw new AssertionError("not true: " + what);
        }
        System.out.println("ok: " + what);
    }

    private static <T> T onGame(Callable<T> task) throws Exception {
        CompletableFuture<T> done = new CompletableFuture<>();
        Gdx.app.postRunnable(() -> {
            try {
                done.complete(task.call());
            } catch (Throwable e) {
                done.completeExceptionally(e);
            }
        });
        return done.get(30, TimeUnit.SECONDS);
    }

    private static Shot waitForButtons(String name) throws Exception {
        for (int i = 0; ; i++) {
            Shot shot = new Shot(name);
            if (shot.right > shot.left) {
                // they ignore clicks for a moment
                Thread.sleep(1000);
                System.out.println("ok: the " + name + " side is there");
                return shot;
            }
            give(i < 40, "the " + name + " side has buttons");
            Thread.sleep(500);
        }
    }

    /** In pixels, from the top left. */
    private static void click(int px, int py) throws Exception {
        int x = px * Gdx.graphics.getWidth() / Gdx.graphics.getBackBufferWidth();
        int y = py * Gdx.graphics.getHeight() / Gdx.graphics.getBackBufferHeight();
        onGame(() -> Gdx.input.getInputProcessor().mouseMoved(x, y));
        onGame(() -> Gdx.input.getInputProcessor().touchDown(x, y, 0, 0));
        Thread.sleep(80);
        onGame(() -> Gdx.input.getInputProcessor().touchUp(x, y, 0, 0));
    }

    /** A screenshot, and where its red buttons are. */
    private static class Shot {
        final int[] pixels;
        int left = Integer.MAX_VALUE, right, top = Integer.MAX_VALUE, bottom;

        Shot(String name) throws Exception {
            pixels = onGame(() -> {
                int w = Gdx.graphics.getBackBufferWidth(), h = Gdx.graphics.getBackBufferHeight();
                Pixmap shot = Pixmap.createFromFrameBuffer(0, 0, w, h);
                PixmapIO.writePNG(new FileHandle(new File(out, name + ".png")), shot, -1, true);
                int[] all = new int[w * h];
                for (int y = 0; y < h; y++) {
                    int inRow = 0, first = -1, last = 0;
                    for (int x = 0; x < w; x++) {
                        int c = shot.getPixel(x, h - 1 - y) | 0xFF;
                        all[y * w + x] = c;
                        if ((c >>> 24) > 140 && (c >> 16 & 0xFF) < 70 && (c >> 8 & 0xFF) < 70) {
                            inRow++;
                            first = first < 0 ? x : first;
                            last = x;
                        }
                    }
                    // the buttons go across most of the card
                    if (inRow > w / 6) {
                        left = Math.min(left, first);
                        right = Math.max(right, last);
                        top = Math.min(top, y);
                        bottom = y;
                    }
                }
                shot.dispose();
                return all;
            });
        }

        int middle() {
            return (top + bottom) / 2;
        }

        /** Whether areas of this colour end right where the card's background starts. */
        boolean isSharp(int color) {
            for (int i = 1; i < pixels.length - 1; i++) {
                if (pixels[i] == color && (pixels[i - 1] != color && pixels[i - 1] != CARD_BACKGROUND
                        || pixels[i + 1] != color && pixels[i + 1] != CARD_BACKGROUND)) {
                    return false;
                }
            }
            return true;
        }

        int count(int color) {
            int n = 0;
            for (int c : pixels) {
                n += c == color ? 1 : 0;
            }
            return n;
        }
    }
}
