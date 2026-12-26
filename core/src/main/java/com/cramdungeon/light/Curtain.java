package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.FloatBuffer;

/**
 * On the way to another floor the last picture fades to black, and later the next floor fades in.
 * Whatever makes the game stand still belongs in between, where nothing on the screen moves.
 */
public final class Curtain extends Gizmo {

    /** How long the old floor takes to go and the new one to come, in seconds. */
    private static final float CLOSES = .22f, OPENS = .4f;
    /** The first frames of a floor take long. It comes after a few of them, once one was quick, or after this time. */
    private static final int FRAMES = 3;
    private static final float QUICK = .05f, PATIENCE = .7f;

    //what was on the screen before the scene changed, until a curtain takes it
    private static int kept;
    private static GLVersion keptIn;
    private static boolean arrives;

    private final boolean opens;
    private final int picture = kept;
    private final GLVersion context = keptIn;
    private final FloatBuffer quad = Quad.create();
    private float age, waited, dark;
    private int frames;

    private Curtain(boolean opens) {
        this.opens = opens;
        kept = 0;
        keptIn = null;
    }

    /** Called right before the scene changes. */
    public static void leave(boolean arriving) {
        delete(kept, keptIn);
        arrives = arriving;
        int[] id = {Gdx.gl.glGenTexture()};
        Texture.activate(0);
        Texture.clear();
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, id[0]);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MIN_FILTER, GL20.GL_NEAREST);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_MAG_FILTER, GL20.GL_NEAREST);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_S, GL20.GL_CLAMP_TO_EDGE);
        Gdx.gl.glTexParameteri(GL20.GL_TEXTURE_2D, GL20.GL_TEXTURE_WRAP_T, GL20.GL_CLAMP_TO_EDGE);
        //the last frame is still there, it is only shown after this
        Gdx.gl.glCopyTexImage2D(GL20.GL_TEXTURE_2D, 0, GL20.GL_RGB, 0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight(), 0);
        kept = id[0];
        keptIn = Gdx.graphics.getGLVersion();
        Texture.clear();
    }

    /** What is shown on top of the loading screen: the picture from before, until it is gone. */
    public static Curtain closing() {
        return new Curtain(false);
    }

    /** What is shown on top of the next floor. Null if nobody arrives there right now. */
    public static Curtain opening() {
        boolean now = arrives;
        arrives = false;
        return now ? new Curtain(true) : null;
    }

    /** Whether the picture from before is gone. */
    public boolean closed() {
        return age >= CLOSES || !hasPicture();
    }

    /** How dark the loading screen itself is, from 0 to 1. */
    public void dim(float dark) {
        this.dark = Math.max(0, Math.min(1, dark));
    }

    private boolean hasPicture() {
        //if the phone has thrown everything away in the meantime, the number belongs to something else now
        return picture != 0 && context == Gdx.graphics.getGLVersion();
    }

    @Override
    public void update() {
        if (opens && age == 0 && waited < PATIENCE && (++frames <= FRAMES || Game.elapsed > QUICK)) {
            waited += Math.min(.1f, Game.elapsed);
            return;
        }
        //a single long frame shouldn't cut this short
        age += Math.min(.04f, Game.elapsed);
        if (opens && age >= OPENS) {
            killAndErase();
            destroy();
        }
    }

    @Override
    public void draw() {
        if (opens) {
            show(hasPicture(), 1 - smooth(age / OPENS));
        } else if (!closed()) {
            show(false, 1);
            show(true, 1 - smooth(age / CLOSES));
        } else if (dark > 0) {
            show(false, dark);
        }
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Covers the screen with the picture, or with black. */
    private void show(boolean withPicture, float alpha) {
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        CurtainScript script = (CurtainScript) DungeonLight.lit(CurtainScript.class);
        if (withPicture) {
            Texture.activate(0);
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, picture);
            Texture.clear();
        }
        script.uTex.value1i(0);
        script.uCover.value2f(withPicture ? 1 : 0, alpha);
        float[] corners = new float[16];
        Quad.fill(corners, -1, 1, -1, 1, 0, 1, 0, 1);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
        NoosaScript.lit = null;
        NoosaScript.get().resetCamera();
    }

    private static void delete(int picture, GLVersion context) {
        if (picture != 0 && context == Gdx.graphics.getGLVersion()) Gdx.gl.glDeleteTexture(picture);
    }

    @Override
    public void destroy() {
        super.destroy();
        delete(picture, context);
    }
}
