package com.cramdungeon.light;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.utils.BufferUtils;
import com.cramdungeon.Txt;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTerrainTilemap;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Quad;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.watabou.noosa.NoosaScript;
import com.watabou.noosa.Visual;
import com.watabou.utils.GameSettings;
import com.watabou.utils.RectF;

import java.nio.Buffer;
import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Lights the dungeon: torches on the walls, shadows, a lamp that goes with the hero, and characters that are
 * lit from the side the light comes from.
 *
 * <p>The game draws all it always did, in the same places. It only uses other scripts for it, which look up
 * how much light falls there: {@link LitScript} for tiles, {@link LitSpriteScript} for whoever stands on
 * them. {@link GameScene} says which parts are lit. The light itself comes from {@link FloorLight}, and what
 * changes all the time is added to it here, for the part of the map that is on the screen.
 *
 * <p>All of this only looks at the level. Without it the game plays the same, see {@link #enabled()}.
 */
public final class DungeonLight {

    private static final String KEY = "dungeon_light";
    private static final int SIZE = FloorLight.SIZE;

    /** Everyone can be made out, even in the darkest corner. */
    private static final float DARKEST = .07f;

    /** Below this many frames per second it does less, and then nothing. */
    private static final float SLOW = 24;
    private static int slow;

    private static final ThreadFactory THREADS = r -> {
        Thread thread = new Thread(r, "light");
        thread.setDaemon(true);
        return thread;
    };
    private static ExecutorService helpers, worker;

    //so that it isn't worked out again for a window or a turned screen
    private static FloorLight lastFloor;
    private static Level lastLevel;
    private static Future<?> lastWork;

    /** So long a floor may take to load because of the light, in milliseconds. If it isn't done, the torches come later. */
    private static final int PATIENCE = 250;

    private final Level level;
    private final RegionLight region;
    private final DungeonTerrainTilemap tiles;
    private final FloorLight floor;

    private final Pixmap baked, kinds, seen;
    private final com.badlogic.gdx.graphics.Texture bakedTexture, kindsTexture, seenTexture;
    private FrameBuffer light, mask;

    private volatile boolean changed;
    private volatile boolean working;
    private Future<?> work; //the light of the whole floor, until it's done
    private float shine; //0 to 1, when it comes later
    private int[] update; //part of the map that has to go to the graphics chip

    private final FloatBuffer quad = Quad.create();
    private final float[] corners = new float[16];
    private int viewX, viewY, viewWidth, viewHeight;
    private boolean ready;

    private float flickerA = 1, flickerB = 1;
    private float heroX, heroZ, lampReach;
    private float time, slowTime;
    private int slowFrames;

    public static boolean enabled() {
        return GameSettings.getBoolean(KEY, true);
    }

    public static void enabled(boolean value) {
        GameSettings.put(KEY, value);
        slow = 0;
    }

    /** The light of that level, or null if it is turned off, or there is none for this part of the dungeon. */
    public static DungeonLight of(Level level, DungeonTerrainTilemap tiles) {
        RegionLight region = RegionLight.of(level);
        if (region == null || !enabled() || slow > 1 || !precise()) return null;
        try {
            return new DungeonLight(level, tiles, region);
        } catch (RuntimeException e) {
            Game.reportException(e);
            slow = 2;
            return null;
        }
    }

    /** A few old phones can't tell places on the map apart well enough. */
    private static boolean precise() {
        if (Gdx.app.getType() != Application.ApplicationType.Android) return true;
        IntBuffer range = BufferUtils.newIntBuffer(2), precision = BufferUtils.newIntBuffer(1);
        Gdx.gl.glGetShaderPrecisionFormat(GL20.GL_FRAGMENT_SHADER, GL20.GL_HIGH_FLOAT, range, precision);
        return precision.get(0) > 0;
    }

    private DungeonLight(Level level, DungeonTerrainTilemap tiles, RegionLight region) {
        this.level = level;
        this.tiles = tiles;
        this.region = region;
        if (helpers == null) {
            helpers = Executors.newFixedThreadPool(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors())), THREADS);
            worker = Executors.newSingleThreadExecutor(THREADS);
        }
        if (lastLevel == level && lastFloor != null) {
            floor = lastFloor;
            changed = true;
        } else {
            PixelRelief relief = new PixelRelief(TextureCache.get(level.tilesTex()).bitmap);
            boolean torchlit = level.feeling != Level.Feeling.DARK && level.viewDistance > 4;
            floor = new FloorLight(level.width(), level.height(), level.map.clone(), visuals(), relief, region, Dungeon.seedCurDepth(), torchlit);
            floor.darken();
            lastFloor = floor;
            lastLevel = level;
            lastWork = worker.submit(() -> floor.bake(helpers));
        }
        work = lastWork;
        try {
            work.get(PATIENCE, TimeUnit.MILLISECONDS);
            work = null;
            shine = 1;
        } catch (TimeoutException e) {
            //it goes on in the background
        } catch (InterruptedException | ExecutionException e) {
            lastLevel = null;
            throw new RuntimeException(e);
        }

        int width = level.width(), height = level.height();
        baked = new Pixmap(width * SIZE, height * SIZE, Pixmap.Format.RGBA8888);
        kinds = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        seen = new Pixmap(width, height, Pixmap.Format.RGBA8888);
        copy(0, height);
        fill(kinds, floor.kinds());
        bakedTexture = texture(baked, com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest);
        kindsTexture = texture(kinds, com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest);
        seenTexture = texture(seen, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        Texture.clear();
    }

    private static com.badlogic.gdx.graphics.Texture texture(Pixmap pixmap, com.badlogic.gdx.graphics.Texture.TextureFilter filter) {
        //it is loaded again from the pixmap if the phone throws it away
        com.badlogic.gdx.graphics.Texture texture = new com.badlogic.gdx.graphics.Texture(new PixmapTextureData(pixmap, null, false, false, true));
        texture.setFilter(filter, filter);
        return texture;
    }

    private int[] visuals() {
        int[] visuals = new int[level.length()];
        for (int i = 0; i < visuals.length; i++) visuals[i] = tiles.visual(i);
        return visuals;
    }

    public void destroy() {
        ready = false;
        bakedTexture.dispose();
        kindsTexture.dispose();
        seenTexture.dispose();
        baked.dispose();
        kinds.dispose();
        seen.dispose();
        if (light != null) light.dispose();
        if (mask != null) mask.dispose();
        Texture.clear();
    }

    // --- changes of the map

    /** Something on the map isn't what it was. This may come from any thread. */
    public void mapChanged() {
        changed = true;
    }

    private void followChanges() {
        if (work != null) {
            if (!work.isDone()) return;
            work = null;
            synchronized (this) {
                update = new int[]{0, 0, level.width(), level.height()};
            }
        }
        int[] area;
        synchronized (this) {
            area = update;
            update = null;
        }
        if (area != null) {
            copy(area[1], area[3]);
            ByteBuffer pixels = baked.getPixels();
            ((Buffer) pixels).position(area[1] * SIZE * baked.getWidth() * 4);
            bakedTexture.bind();
            Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 4);
            Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, area[1] * SIZE, baked.getWidth(), (area[3] - area[1]) * SIZE,
                    GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
            ((Buffer) pixels).position(0);
            fill(kinds, floor.kinds());
            upload(kindsTexture, kinds);
        }
        synchronized (this) {
            if (!changed || working) return;
            changed = false;
            working = true;
        }
        int[] map = level.map.clone(), visuals = visuals();
        worker.execute(() -> {
            int[] touched = null;
            try {
                touched = floor.change(map, visuals, helpers);
            } catch (RuntimeException e) {
                Game.reportException(e);
            } finally {
                synchronized (this) {
                    working = false;
                    if (touched != null) {
                        if (update != null) {
                            touched[1] = Math.min(touched[1], update[1]);
                            touched[3] = Math.max(touched[3], update[3]);
                        }
                        update = touched;
                    }
                }
            }
        });
    }

    private void copy(int top, int bottom) {
        int row = baked.getWidth() * SIZE * 4;
        ByteBuffer pixels = baked.getPixels();
        ((Buffer) pixels).position(top * row);
        pixels.put(floor.picture, top * row, (bottom - top) * row);
        ((Buffer) pixels).position(0);
    }

    private static void fill(Pixmap pixmap, byte[] values) {
        ByteBuffer pixels = pixmap.getPixels();
        for (int i = 0; i < values.length; i++) pixels.put(i * 4, values[i]);
    }

    private static void upload(com.badlogic.gdx.graphics.Texture texture, Pixmap pixmap) {
        texture.bind();
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 4);
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, pixmap.getWidth(), pixmap.getHeight(), GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixmap.getPixels());
    }

    /** What the hero sees, which fades in and out a little. */
    private void followSight() {
        boolean[] sight = level.heroFOV;
        ByteBuffer pixels = seen.getPixels();
        int step = Math.max(1, Math.round(Game.elapsed * 255 / .16f));
        boolean moved = false;
        for (int i = 0; i < sight.length && i < level.length(); i++) {
            int now = pixels.get(i * 4) & 0xFF, to = sight[i] ? 255 : 0;
            if (now == to) continue;
            now = now < to ? Math.min(to, now + step) : Math.max(to, now - step);
            pixels.put(i * 4, (byte) now);
            moved = true;
        }
        if (moved) upload(seenTexture, seen);
    }

    // --- each frame

    /** Gets the light ready for what is on the screen. This has to be done before anything else is drawn. */
    public void prepare(Group characters) {
        if (slow > 1) {
            ready = false;
            return;
        }
        watchSpeed();
        followChanges();
        followSight();

        time += Game.elapsed;
        if (work == null && shine < 1) shine = Math.min(1, shine + Game.elapsed * 1.2f);
        flickerA = (.9f + .1f * wobble(time * 1.7f)) * shine;
        flickerB = (.9f + .1f * wobble(time * 1.5f + 40)) * shine;

        float[] m = Camera.main.matrix;
        int mapWidth = baked.getWidth(), mapHeight = baked.getHeight();
        viewX = Math.max(0, (int) Math.floor((-1 - m[12]) / m[0]) - 1);
        viewY = Math.max(0, (int) Math.floor((1 - m[13]) / m[5]) - 1);
        viewWidth = Math.min(mapWidth, (int) Math.ceil((1 - m[12]) / m[0]) + 1) - viewX;
        viewHeight = Math.min(mapHeight, (int) Math.ceil((-1 - m[13]) / m[5]) + 1) - viewY;
        if (viewWidth <= 0 || viewHeight <= 0) {
            viewX = viewY = 0;
            viewWidth = viewHeight = 1;
        }
        light = fit(light);
        mask = fit(mask);

        lampReach = Math.max(1.8f, Math.min(5.2f, Dungeon.hero.viewDistance * .65f));
        if (Dungeon.hero.sprite != null) {
            heroX = feetX(Dungeon.hero.sprite);
            heroZ = feetZ(Dungeon.hero.sprite);
        }

        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        drawShadows(characters);
        mix();
        Blending.useDefault();

        light.getColorBufferTexture().bind(1);
        Texture.activate(0);
        Texture.clear();
        lit(LitScript.class);
        ((LitScript) NoosaScript.get()).view(viewX, viewY, light.getWidth(), light.getHeight(), region);
        lit(LitSpriteScript.class);
        ((LitSpriteScript) NoosaScript.get()).region(region);
        lit(null);
        ready = true;
    }

    private static float wobble(float t) {
        return (float) (Math.sin(t * 2.1) * .5 + Math.sin(t * 3.7 + 1.3) * .3 + Math.sin(t * 7.9 + .4) * .2);
    }

    /** A picture that is big enough for what is on the screen now. */
    private FrameBuffer fit(FrameBuffer old) {
        if (old != null && old.getWidth() >= viewWidth && old.getHeight() >= viewHeight) return old;
        int width = (viewWidth + 63) / 64 * 64, height = (viewHeight + 63) / 64 * 64;
        if (old != null) {
            width = Math.max(width, old.getWidth());
            height = Math.max(height, old.getHeight());
            old.dispose();
        }
        FrameBuffer buffer = new FrameBuffer(Pixmap.Format.RGBA8888, width, height, false);
        buffer.getColorBufferTexture().setFilter(com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest, com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest);
        return buffer;
    }

    private static void lit(Class<? extends NoosaScript> script) {
        NoosaScript.lit = script;
        NoosaScript.get().resetCamera();
    }

    private void quad(NoosaScript script, float left, float top, float right, float bottom, float u, float v) {
        Quad.fill(corners, left, right, top, bottom, 0, u, 0, v);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
    }

    private void mix() {
        light.begin();
        Gdx.gl.glViewport(0, 0, viewWidth, viewHeight);
        Blending.disable();
        lit(ComposeScript.class);
        ComposeScript script = (ComposeScript) NoosaScript.get();
        bakedTexture.bind(0);
        kindsTexture.bind(1);
        seenTexture.bind(2);
        mask.getColorBufferTexture().bind(3);
        script.uBaked.value1i(0);
        script.uKinds.value1i(1);
        script.uSeen.value1i(2);
        script.uMask.value1i(3);
        script.uOrigin.value2f(viewX, viewY);
        script.uSize.value2f(level.width(), level.height());
        script.uHero.value4f(heroX, .85f, heroZ + .3f, lampReach);
        color(script.uSky, region.sky, 1);
        color(script.uFill, region.sky, .55f);
        color(script.uTorchA, region.torch, flickerA);
        color(script.uTorchB, region.torch, flickerB);
        color(script.uGrate, region.grate, shine);
        color(script.uLamp, region.lamp, 1);
        quad(script, -1, -1, 1, 1, viewWidth / (float) mask.getWidth(), viewHeight / (float) mask.getHeight());
        light.end();
    }

    private static void color(com.watabou.glwrap.Uniform uniform, float[] color, float strength) {
        uniform.value3f(color[0] * strength, color[1] * strength, color[2] * strength);
    }

    // --- characters

    private final FloorLight.Ray[] rays = {new FloorLight.Ray(), new FloorLight.Ray()};

    static float feetX(Visual visual) {
        return (visual.x + visual.width() / 2) / SIZE;
    }

    static float feetZ(Visual visual) {
        return (visual.y + visual.height()) / SIZE;
    }

    private void drawShadows(Group characters) {
        mask.begin();
        Gdx.gl.glViewport(0, 0, viewWidth, viewHeight);
        Gdx.gl.glClearColor(0, 0, 0, 0);
        Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
        if (slow == 0) {
            Blending.enable();
            Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
            lit(ShadowScript.class);
            ShadowScript script = (ShadowScript) NoosaScript.get();
            kindsTexture.bind(2);
            Texture.activate(0);
            Texture.clear();
            script.uTex.value1i(0);
            script.uKinds.value1i(2);
            script.uOrigin.value2f(viewX, viewY);
            script.uSize.value2f(level.width(), level.height());
            script.uView.value4f(viewX, viewY, 1f / viewWidth, 1f / viewHeight);
            for (Gizmo g : LitGroup.members(characters)) {
                if (g instanceof CharSprite && g.exists && g.isVisible()) drawShadow(script, (CharSprite) g);
            }
        }
        Gdx.gl.glClearColor(0, 0, 0, 1);
        mask.end();
    }

    private void drawShadow(ShadowScript script, CharSprite sprite) {
        float x = feetX(sprite), z = feetZ(sprite);
        if (sprite.alpha() < .5f || (x + 3) * SIZE < viewX || (z + 3) * SIZE < viewY
                || (x - 3) * SIZE > viewX + viewWidth || (z - 3) * SIZE > viewY + viewHeight) return;
        int count = floor.rays(x, .4f, z, rays);
        script.uFeet.value2f(x, z);
        for (int i = 0; i < count; i++) {
            FloorLight.Ray ray = rays[i];
            FloorLight.Lamp lamp = ray.lamp;
            boolean grate = lamp.channel == FloorLight.GRATE;
            //how much of the light that is there comes from this one
            float share = grate ? 1 : .92f * Math.min(1, ray.ground / Math.max(.01f, floor.light(x, z, lamp.channel)));
            if (share < .1f) continue;
            if (grate) {
                script.uFrom.value4f(ray.x, ray.y, ray.z, 1);
            } else {
                script.uFrom.value4f(lamp.x, lamp.y, lamp.z, 0);
            }
            script.uChannel.value4f(lamp.channel == FloorLight.TORCH_A ? share : 0, lamp.channel == FloorLight.TORCH_B ? share : 0, grate ? share : 0, 0);
            for (Image part : sprite.outline()) {
                if (part == null || part.texture == null) continue;
                RectF frame = part.frame();
                part.texture.bind();
                script.uBox.value4f(part.x - x * SIZE, z * SIZE - part.y - part.height(), part.width(), part.height());
                script.uFrame.value4f(part.flipHorizontal ? frame.right : frame.left, frame.top, part.flipHorizontal ? frame.left : frame.right, frame.bottom);
                quad(script, (x - 3) * SIZE, (z - 3) * SIZE, (x + 3) * SIZE, (z + 3) * SIZE, 1, 1);
            }
        }
    }

    private final float[] soft = new float[3];
    private final float[][] ways = new float[2][3], lamps = new float[2][3];

    /** What is drawn next stands there. */
    void stand(Visual visual) {
        float x = feetX(visual), z = feetZ(visual);
        int count = floor.rays(x, .4f, z, rays);
        for (int i = 0; i < 2; i++) {
            boolean used = i < count;
            boolean grate = used && rays[i].lamp.channel == FloorLight.GRATE;
            float strength = !used ? 0 : grate ? rays[i].light * .42f * shine
                    : rays[i].light * 1.05f * (rays[i].lamp.channel == FloorLight.TORCH_A ? flickerA : flickerB);
            float[] color = grate ? region.grate : region.torch;
            for (int c = 0; c < 3; c++) lamps[i][c] = color[c] * strength;
            ways[i][0] = used ? rays[i].x : 0;
            ways[i][1] = used ? rays[i].y : 1;
            ways[i][2] = used ? rays[i].z : 0;
        }
        float dx = heroX - x, dz = heroZ + .3f - z, far = (float) Math.sqrt(dx * dx + .85f * .85f + dz * dz);
        float lamp = Math.max(0, 1 - far / lampReach);
        lamp *= lamp * (3 - 2 * lamp) * (.85f / far + .35f) / 1.35f * 1.5f;
        int cell = (int) x + (int) z * level.width();
        if (cell < 0 || cell >= level.length() || !level.heroFOV[cell]) lamp = 0;
        float torches = floor.light(x, z, FloorLight.TORCH_A) * flickerA + floor.light(x, z, FloorLight.TORCH_B) * flickerB;
        float grates = floor.light(x, z, FloorLight.GRATE) * shine, sky = floor.light(x, z, FloorLight.SKY);
        for (int c = 0; c < 3; c++) {
            soft[c] = DARKEST + (region.sky[c] * (sky + .8f) + region.grate[c] * grates) * .95f + (region.torch[c] * torches + region.lamp[c] * lamp) * .38f;
        }
        ((LitSpriteScript) NoosaScript.get()).light(soft, ways[0], lamps[0], ways[1], lamps[1]);
    }

    // --- what is drawn in this light

    boolean ready() {
        return ready;
    }

    void tiles() {
        lit(LitScript.class);
    }

    void sprites() {
        lit(LitSpriteScript.class);
    }

    void done() {
        lit(null);
    }

    /** From here on everything is lit, until {@link #end()}. */
    public Gizmo begin() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (ready) tiles();
            }
        };
    }

    public Gizmo end() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (ready) done();
            }
        };
    }

    private Torches torches;
    private Visual water;

    /** The torches on the walls. */
    public Group torches() {
        return torches = new Torches(this, floor.torches);
    }

    /** Their flames once more, for above the fog: the dark behind a wall doesn't cut them off. */
    public Gizmo flames() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (ready) torches.drawFlames();
            }
        };
    }

    /** Whether the hero has been in sight of that tile. */
    boolean known(int x, int y) {
        int cell = x + y * level.width();
        return level.visited[cell] || level.mapped[cell];
    }

    /** How well the hero sees a tile, 0 to 1. */
    float seen(int x, int y) {
        return (seen.getPixels().get((x + y * level.width()) * 4) & 0xFF) / 255f;
    }

    /** Water lets some of the light through, and has the color of the place. */
    public void water(Visual water) {
        this.water = water;
        water.hardlight(region.water[0], region.water[1], region.water[2]);
    }

    /** How bright the torches are, 0 to 1: they come on slowly. */
    float shine() {
        return shine;
    }

    float flicker(int channel) {
        return channel == FloorLight.TORCH_A ? flickerA : flickerB;
    }

    /** If this phone can't keep up, characters lose their long shadows first, and then the light goes. */
    private void watchSpeed() {
        float delta = Gdx.graphics.getDeltaTime();
        if (time < 2 || delta > .3f || working) return;
        slowTime += delta;
        //it takes twice as long to give up
        if (++slowFrames < (slow == 0 ? 90 : 180)) return;
        if (slowFrames / slowTime < SLOW) slow++;
        slowTime = 0;
        slowFrames = 0;
        if (slow > 1) {
            GameSettings.put(KEY, false);
            if (water != null) water.resetColor();
            GLog.w(Txt.get("light.slow"));
        }
    }

    /** False once the phone turned out to be too slow for it. */
    public boolean works() {
        return slow < 2;
    }
}
