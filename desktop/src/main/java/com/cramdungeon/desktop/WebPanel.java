package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.sun.javafx.cursor.CursorFrame;
import com.sun.javafx.embed.AbstractEvents;
import com.sun.javafx.embed.EmbeddedSceneInterface;
import com.sun.javafx.embed.EmbeddedStageInterface;
import com.sun.javafx.embed.HostInterface;
import com.sun.javafx.stage.EmbeddedWindow;
import com.watabou.gltextures.SmartTexture;
import com.watabou.glwrap.Blending;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Image;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.paint.Color;
import javafx.scene.web.WebView;

/**
 * A web page inside the game window. JavaFX draws it out of sight, the way it does for windows of
 * other toolkits; the picture is put over the game and the mouse is passed on to it.
 * Used from the render thread; JavaFX has its own.
 */
final class WebPanel {

    // the page is laid out for about this height and grows with bigger windows
    private static final float LAYOUT_HEIGHT = 720;
    private static final int GL_BGRA = 0x80E1;

    private final Consumer<String> onMessage;

    private volatile Throwable error;
    private boolean started;
    private volatile EmbeddedStageInterface stage;
    private volatile EmbeddedSceneInterface scene;
    // JavaFX thread only
    private WebView web;
    private EmbeddedWindow window;

    // size of the page, and how many pixels each of its units takes
    private int width, height;
    private float scale;

    private final Object pictureLock = new Object();
    private ByteBuffer picture;
    private int pictureWidth, pictureHeight;
    private boolean pictureNew;

    private PanelTexture texture;
    private Image image;
    private Camera camera;

    private boolean pressed;

    /** {@code onMessage} gets what the page passes to alert(), on the render thread. */
    WebPanel(Consumer<String> onMessage) {
        this.onMessage = onMessage;
        // drawn without the graphics card: that is the game's, and a card doesn't move much
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.lcdtext", "false");
        fitWindow();
        try {
            Platform.startup(this::create);
            started = true;
            Platform.setImplicitExit(false);
        } catch (Throwable e) {
            // no JavaFX for this system, or a library it needs is missing
            error = e;
        }
    }

    /** Why there are no web pages on this computer, or null. */
    Throwable error() {
        return error;
    }

    private void create() {
        try {
            CardFonts.add();
            web = new WebView();
            web.setPageFill(Color.TRANSPARENT);
            web.setContextMenuEnabled(false);
            web.getEngine().setOnAlert(e -> {
                String message = e.getData();
                Gdx.app.postRunnable(() -> onMessage.accept(message));
            });
            Scene content = new Scene(web);
            content.setFill(Color.TRANSPARENT);
            window = new EmbeddedWindow(new Host());
            window.setScene(content);
            window.show();
        } catch (Throwable e) {
            error = e;
        }
    }

    void load(String url) {
        onFx(() -> web.getEngine().load(url));
    }

    void run(String script) {
        onFx(() -> web.getEngine().executeScript(script));
    }

    private void onFx(Runnable r) {
        if (error == null) {
            Platform.runLater(() -> {
                if (error == null) {
                    r.run();
                }
            });
        }
    }

    void shutDown() {
        // waits forever if it never started
        if (started) {
            Platform.exit();
        }
    }

    // --- the picture

    private void fitWindow() {
        int pixelsX = Gdx.graphics.getBackBufferWidth(), pixelsY = Gdx.graphics.getBackBufferHeight();
        scale = Math.max(1f, Math.round(pixelsY / LAYOUT_HEIGHT * 4) / 4f);
        width = (int) Math.ceil(pixelsX / scale);
        height = (int) Math.ceil(pixelsY / scale);
        EmbeddedSceneInterface s = scene;
        EmbeddedStageInterface st = stage;
        if (s != null && st != null) {
            s.setPixelScaleFactors(scale, scale);
            st.setSize(width, height);
            s.setSize(width, height);
        }
    }

    /** Over everything the game has drawn. */
    void draw() {
        int w = (int) Math.ceil(Gdx.graphics.getBackBufferWidth() / scale);
        int h = (int) Math.ceil(Gdx.graphics.getBackBufferHeight() / scale);
        if (w != width || h != height) {
            fitWindow();
        }

        synchronized (pictureLock) {
            if (pictureNew) {
                pictureNew = false;
                if (texture == null) {
                    texture = new PanelTexture();
                }
                if (texture.upload(picture, pictureWidth, pictureHeight)) {
                    if (image != null) {
                        image.destroy();
                    }
                    image = new Image(texture);
                }
            }
        }
        if (image == null) {
            return;
        }
        if (camera == null || camera.width != Game.width || camera.height != Game.height) {
            camera = new Camera(0, 0, Game.width, Game.height, 1);
            camera.fullScreen = true;
        }
        image.camera = camera;
        camera.update();
        // the game counts in window units, which can be bigger than pixels
        image.scale.set(Game.width / (float) Gdx.graphics.getBackBufferWidth());

        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_ALPHA);
        image.update();
        image.draw();
        Blending.setNormalMode();
    }

    /** Forgets the picture, so that the next page doesn't start with the last one. */
    void clear() {
        synchronized (pictureLock) {
            pictureNew = false;
        }
        if (image != null) {
            image.destroy();
            image = null;
        }
        if (texture != null) {
            texture.delete();
            texture = null;
        }
        pressed = false;
    }

    private static class PanelTexture extends SmartTexture {

        PanelTexture() {
            super(new Pixmap(1, 1, Pixmap.Format.RGBA8888), LINEAR, CLAMP, true);
        }

        /** Returns whether the size changed. */
        boolean upload(ByteBuffer pixels, int w, int h) {
            bind();
            Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 4);
            pixels.position(0);
            if (w == width && h == height) {
                Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, w, h,
                        GL_BGRA, GL20.GL_UNSIGNED_BYTE, pixels);
                return false;
            }
            Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGBA, w, h, 0,
                    GL_BGRA, GL20.GL_UNSIGNED_BYTE, pixels);
            width = w;
            height = h;
            return true;
        }
    }

    /** What JavaFX sees as the window its scene is in. */
    private class Host implements HostInterface {

        @Override
        public void setEmbeddedStage(EmbeddedStageInterface s) {
            stage = s;
            if (s != null) {
                s.setSize(width, height);
                s.setFocused(true, AbstractEvents.FOCUSEVENT_ACTIVATED);
            }
        }

        @Override
        public void setEmbeddedScene(EmbeddedSceneInterface s) {
            scene = s;
            if (s != null) {
                s.setPixelScaleFactors(scale, scale);
                s.setSize(width, height);
            }
        }

        @Override
        public void repaint() {
            EmbeddedSceneInterface s = scene;
            if (s == null) {
                return;
            }
            // whole pixels JavaFX draws for this size, which can be a few more than the window has
            int w = (int) Math.ceil(width * scale), h = (int) Math.ceil(height * scale);
            synchronized (pictureLock) {
                if (picture == null || picture.capacity() != w * h * 4) {
                    picture = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.LITTLE_ENDIAN);
                }
                picture.position(0);
                if (s.getPixels(picture.asIntBuffer(), w, h)) {
                    pictureWidth = w;
                    pictureHeight = h;
                    pictureNew = true;
                }
            }
        }

        @Override
        public boolean requestFocus() {
            return true;
        }

        @Override
        public boolean traverseFocusOut(boolean forward) {
            return false;
        }

        @Override
        public void setPreferredSize(int w, int h) {
        }

        @Override
        public void setEnabled(boolean enabled) {
        }

        @Override
        public void setCursor(CursorFrame cursor) {
        }

        @Override
        public boolean grabFocus() {
            return true;
        }

        @Override
        public void ungrabFocus() {
        }
    }

    // --- the mouse, in the game's coordinates

    void mouseMoved(int x, int y) {
        mouse(pressed ? AbstractEvents.MOUSEEVENT_DRAGGED : AbstractEvents.MOUSEEVENT_MOVED, x, y);
    }

    void mousePressed(int x, int y) {
        mouse(AbstractEvents.MOUSEEVENT_MOVED, x, y);
        pressed = true;
        mouse(AbstractEvents.MOUSEEVENT_PRESSED, x, y);
    }

    void mouseReleased(int x, int y) {
        pressed = false;
        mouse(AbstractEvents.MOUSEEVENT_RELEASED, x, y);
    }

    private int pageX(int x) {
        return Math.round(x * (float) width / Game.width);
    }

    private int pageY(int y) {
        return Math.round(y * (float) height / Game.height);
    }

    private void mouse(int type, int x, int y) {
        EmbeddedSceneInterface s = scene;
        if (s == null) {
            return;
        }
        int button = type == AbstractEvents.MOUSEEVENT_MOVED
                ? AbstractEvents.MOUSEEVENT_NONE_BUTTON : AbstractEvents.MOUSEEVENT_PRIMARY_BUTTON;
        int px = pageX(x), py = pageY(y);
        s.mouseEvent(type, button, pressed, false, false, false, false,
                px, py, px, py, false, false, false, false, false);
    }

    /** {@code notches} of the wheel, down is positive. */
    void scrolled(int x, int y, float notches) {
        EmbeddedSceneInterface s = scene;
        if (s != null) {
            int px = pageX(x), py = pageY(y);
            s.scrollEvent(AbstractEvents.SCROLLEVENT_SCROLL, 0, -notches, 0, 0, 40, 40,
                    px, py, px, py, false, false, false, false, false);
        }
    }
}
