package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.GLVersion;

/** A picture that is drawn anew for each frame. It grows with what has to fit in. */
final class Target {

    private static final int STEP = 64;

    private final Texture.TextureFilter filter;
    private FrameBuffer buffer;
    private GLVersion context;

    Target(boolean smooth) {
        filter = smooth ? Texture.TextureFilter.Linear : Texture.TextureFilter.Nearest;
    }

    /** From here on everything is drawn into this picture. It is empty at first. */
    void start(int width, int height) {
        //the phone may have thrown everything away while the game was in the background
        if (!isThere()) buffer = null;
        if (buffer == null || buffer.getWidth() < width || buffer.getHeight() < height) {
            int w = (width + STEP - 1) / STEP * STEP, h = (height + STEP - 1) / STEP * STEP;
            if (buffer != null) {
                w = Math.max(w, buffer.getWidth());
                h = Math.max(h, buffer.getHeight());
                buffer.dispose();
            }
            buffer = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
            buffer.getColorBufferTexture().setFilter(filter, filter);
            context = Gdx.graphics.getGLVersion();
            //libGDX would want to bring it back itself then, but never gets done with it
            FrameBuffer.clearAllFrameBuffers(Gdx.app);
        }
        buffer.bind();
        Gdx.gl.glViewport(0, 0, width, height);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
    }

    /** From here on everything is drawn to the screen again. */
    static void stop() {
        FrameBuffer.unbind();
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
    }

    /** Whether what was drawn last is still there. */
    boolean isThere() {
        return buffer != null && context == Gdx.graphics.getGLVersion();
    }

    int width() {
        return buffer.getWidth();
    }

    int height() {
        return buffer.getHeight();
    }

    void bind(int unit) {
        buffer.getColorBufferTexture().bind(unit);
    }

    void dispose() {
        if (isThere()) buffer.dispose();
        buffer = null;
    }
}
