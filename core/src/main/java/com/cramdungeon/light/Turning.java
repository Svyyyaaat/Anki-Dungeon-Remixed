package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** Lets a part of a picture turn into what it should be within a moment, like light that comes through an opening door. */
final class Turning {

    private static final float TIME = .20f;

    private int patch, frame;
    private int left, top, right, bottom;
    private float rest;
    private GLVersion context;
    private ByteBuffer pixels;

    private final FloatBuffer quad = Quad.create();
    private final float[] corners = new float[16];

    /** That part of the picture isn't what the graphics chip has. */
    void start(Pixmap picture, int left, int top, int right, int bottom) {
        if (rest > 0 && context == Gdx.graphics.getGLVersion()) {
            left = Math.min(left, this.left);
            top = Math.min(top, this.top);
            right = Math.max(right, this.right);
            bottom = Math.max(bottom, this.bottom);
        }
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        int width = right - left, height = bottom - top, row = width * 4;
        if (pixels == null || pixels.capacity() < row * height) {
            pixels = ByteBuffer.allocateDirect(row * height).order(ByteOrder.nativeOrder());
        }
        ((Buffer) pixels).clear();
        ByteBuffer all = picture.getPixels();
        for (int y = top; y < bottom; y++) {
            ((Buffer) all).limit((y * picture.getWidth() + right) * 4);
            ((Buffer) all).position((y * picture.getWidth() + left) * 4);
            pixels.put(all);
        }
        ((Buffer) all).clear();
        ((Buffer) pixels).flip();

        if (context != Gdx.graphics.getGLVersion()) {
            context = Gdx.graphics.getGLVersion();
            patch = Gdx.gl.glGenTexture();
            frame = Gdx.gl.glGenFramebuffer();
        }
        Texture.activate(0);
        Texture.clear();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, patch);
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
        Gdx.gl.glTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGBA, width, height, 0, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
        for (int kind : new int[]{GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_TEXTURE_MAG_FILTER}) Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, kind, GL20.GL_NEAREST);
        for (int kind : new int[]{GL20.GL_TEXTURE_WRAP_S, GL20.GL_TEXTURE_WRAP_T}) Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, kind, GL20.GL_CLAMP_TO_EDGE);
        rest = TIME;
    }

    /** Goes on a little. Has to be called before anything else is drawn. */
    void follow(com.badlogic.gdx.graphics.Texture picture, float delta) {
        if (rest <= 0) return;
        if (context != Gdx.graphics.getGLVersion()) {
            //the phone threw it away while the game was in the background, and the picture came back as it should be
            rest = 0;
            return;
        }
        float share = Math.min(1, delta / rest);
        rest = share == 1 ? 0 : rest - delta;
        Gdx.gl.glBindFramebuffer(GL20.GL_FRAMEBUFFER, frame);
        Gdx.gl.glFramebufferTexture2D(GL20.GL_FRAMEBUFFER, GL20.GL_COLOR_ATTACHMENT0, GL20.GL_TEXTURE_2D, picture.getTextureObjectHandle(), 0);
        Gdx.gl.glViewport(0, 0, picture.getWidth(), picture.getHeight());
        NoosaScript script = NoosaScript.get();
        Texture.activate(0);
        Texture.clear();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, patch);
        script.uTex.value1i(0);
        Blending.enable();
        Gdx.gl.glBlendColor(0, 0, 0, share);
        Gdx.gl.glBlendFunc(GL20.GL_CONSTANT_ALPHA, GL20.GL_ONE_MINUS_CONSTANT_ALPHA);
        float w = 2f / picture.getWidth(), h = 2f / picture.getHeight();
        Quad.fill(corners, left * w - 1, right * w - 1, top * h - 1, bottom * h - 1, 0, 1, 0, 1);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
        Texture.clear();
        Target.stop();
    }

    void dispose() {
        if (context == null || context != Gdx.graphics.getGLVersion()) return;
        Gdx.gl.glDeleteTexture(patch);
        Gdx.gl.glDeleteFramebuffer(frame);
        context = null;
    }
}
