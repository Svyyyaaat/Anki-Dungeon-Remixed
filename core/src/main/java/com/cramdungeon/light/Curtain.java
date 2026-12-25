package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.glutils.GLVersion;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.FloatBuffer;

/**
 * On the way to another floor the darkness closes in on the hero's lamp, and opens again down there.
 * The next floor is made in the meantime: this doesn't take any longer than without it.
 */
public final class Curtain extends Gizmo {

    /** How long it closes, how soon one sees the picture of the place after that, and how long it opens, in seconds. */
    private static final float CLOSES = .42f, SHOWS = .22f, OPENS = .85f;
    /** The light of the lamp alone, and how wide each step at its edge is, in pixels of the map. */
    private static final float LAMP = 19, STEP = 5;

    //what was on the screen when the hero left
    private static int picture;
    private static GLVersion context;
    private static float leftX, leftY, leftZoom;
    private static boolean arrives;

    private final boolean opens, closes = picture != 0;
    private final FloatBuffer quad = Quad.create();
    private float age, dim;

    private Curtain(boolean opens) {
        this.opens = opens;
    }

    /** Called when the hero leaves a floor, before anything of it is gone. */
    public static void leave() {
        forget();
        if (!DungeonLight.isOn()) return;
        place();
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
        picture = id[0];
        context = Gdx.graphics.getGLVersion();
        Texture.clear();
    }

    /** Where on the screen the hero is, and how big the pixels are. */
    private static void place() {
        Camera camera = Camera.main;
        CharSprite hero = Dungeon.hero == null ? null : Dungeon.hero.sprite;
        leftZoom = camera.zoom;
        leftX = Game.width / 2f;
        leftY = Game.height / 2f;
        if (hero == null) return;
        float x = hero.x + hero.width() / 2, y = hero.y + hero.height() / 2;
        leftX = (camera.matrix[0] * x + camera.matrix[12] + 1) / 2 * Game.width;
        leftY = (camera.matrix[5] * y + camera.matrix[13] + 1) / 2 * Game.height;
    }

    /** What is shown on top while the next floor is made. Null if the light is turned off. */
    public static Curtain closing() {
        return DungeonLight.enabled() ? new Curtain(false) : null;
    }

    /** Called right before the next floor is shown. */
    public static void arrive() {
        arrives = DungeonLight.enabled();
    }

    /** What is shown on top of the next floor. Null if nobody arrives there right now. */
    public static Curtain opening() {
        boolean now = arrives && DungeonLight.enabled();
        arrives = false;
        return now ? new Curtain(true) : null;
    }

    /** Gets dark again before the next floor is shown. */
    public void dim(float dark) {
        dim = Math.max(0, Math.min(1, dark));
    }

    @Override
    public void update() {
        //whatever takes long at the start of a scene shouldn't cut this short
        age += Math.min(.04f, Game.elapsed);
        if (!opens && age > CLOSES) forget();
        if (opens && age > OPENS) killAndErase();
    }

    @Override
    public void draw() {
        if (opens) {
            place();
            float most = most(), first = age / .2f, then = Math.max(0, age - .2f) / (OPENS - .2f);
            show(first < 1 ? mix(-4 * STEP, LAMP, smooth(first)) : mix(LAMP, most, then * then * (2 - then)), false);
        } else if (picture != 0 && context == Gdx.graphics.getGLVersion() && age < CLOSES) {
            float first = age / (CLOSES - .1f), then = (age - CLOSES + .1f) / .1f;
            show(first < 1 ? mix(most(), LAMP, smooth(first)) : mix(LAMP, -4 * STEP, then), true);
        } else {
            float dark = Math.max(dim, closes ? Math.min(1, 1 - (age - CLOSES) / SHOWS) : 0);
            if (dark > 0) black(dark);
        }
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** So big that nothing gets dark. */
    private static float most() {
        float x = Math.max(leftX, Game.width - leftX), y = Math.max(leftY, Game.height - leftY);
        return (float) Math.sqrt(x * x + y * y) / leftZoom + 1;
    }

    private void show(float radius, boolean withPicture) {
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        CurtainScript script = (CurtainScript) DungeonLight.lit(CurtainScript.class);
        if (withPicture) {
            Texture.activate(0);
            Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, picture);
            Texture.clear();
        }
        script.uTex.value1i(0);
        script.uSize.value2f(Game.width / leftZoom, Game.height / leftZoom);
        script.uMiddle.value2f(leftX / leftZoom, leftY / leftZoom);
        script.uCircle.value2f(radius, STEP);
        script.uPicture.value1f(withPicture ? 1 : 0);
        float[] corners = new float[16];
        Quad.fill(corners, -1, 1, -1, 1, 0, 1, 0, 1);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
        NoosaScript.lit = null;
        NoosaScript.get().resetCamera();
    }

    private final com.watabou.noosa.ColorBlock block = new com.watabou.noosa.ColorBlock(1, 1, 0xFF000000);

    private void black(float dark) {
        Camera camera = camera();
        block.camera = camera;
        block.x = camera.scroll.x - 1;
        block.y = camera.scroll.y - 1;
        block.size(camera.width + 2, camera.height + 2);
        block.alpha(dark);
        block.draw();
    }

    private static void forget() {
        //if the phone has thrown everything away in the meantime, the number belongs to something else now
        if (picture != 0 && context == Gdx.graphics.getGLVersion()) Gdx.gl.glDeleteTexture(picture);
        picture = 0;
        context = null;
    }

    @Override
    public void destroy() {
        super.destroy();
        if (!opens) forget();
    }
}
