package com.cramdungeon.light;

import com.badlogic.gdx.Application;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.utils.BufferUtils;
import com.cramdungeon.Txt;
import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.LastLevel;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.tiles.CustomTilemap;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTerrainTilemap;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTileSheet;
import com.shatteredpixel.shatteredpixeldungeon.tiles.FogOfWar;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Matrix;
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
 * <p>The game draws all it always did, in the same places. But the tiles, see {@link LitLayer}, go into a small
 * picture first that has one point for each of their pixels. There the light is put on them, by
 * {@link DevelopScript}, and the result is shown on the screen as big as it always was. So light, shadows and
 * water have the same pixels as everything else, and all of it is a lot less work than on the whole screen.
 * Who stands on the tiles is drawn right on the screen, with {@link LitSpriteScript}.
 *
 * <p>The light itself comes from {@link FloorLight}, and what changes all the time is added to it here, for the
 * part of the map that is on the screen. {@link Air} draws what can be seen between the viewer and the floor.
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
    private static volatile FloorLight lastFloor;
    private static Level lastLevel;
    private static Future<?> lastWork;

    /** So long a floor may take to load because of the light, in milliseconds. If it isn't done, the torches come later. */
    private static final int PATIENCE = 250;

    private final Level level;
    private final RegionLight region;
    private final DungeonTerrainTilemap tiles;
    private FloorLight floor;
    private FloorLight next; //if the whole map is another one all of a sudden

    private final Pixmap baked, kinds, seen;
    private final com.badlogic.gdx.graphics.Texture bakedTexture, kindsTexture, seenTexture, noise;

    /**
     * What is drawn for each frame, one point for each pixel of the map: shadows of the characters, all the
     * light, the ground (and above it on the same picture the walls) as the game draws it, and each of them in this light.
     */
    private final Target mask = new Target(false), light = new Target(false), layers = new Target(false),
            picture = new Target(false), raisedPicture = new Target(false);
    /** Fire, spells and all else that shines, and the soft light around it, four times smaller. */
    private final Target shine = new Target(true), small = new Target(true), across = new Target(true);
    private Target glow = new Target(true), lastGlow = new Target(true);
    private boolean glows, glowing;
    private float glowTime;
    private int glowX, glowY;
    static final int GLOW = 4;

    private volatile boolean changed, replaced;
    private volatile boolean working;
    private Future<?> work; //the light of the whole floor, until it's done
    private boolean misty;
    private float strength; //0 to 1, when it comes later
    private int[] update; //part of the map that has to go to the graphics chip

    private final FloatBuffer quad = Quad.create();
    private final float[] corners = new float[16];
    private final View view = new View();
    private boolean ready;

    private final Torches torches;
    private Air air;
    private final Lamps lamps;
    private final Doors doors;
    private final Grit grit;
    private final Turning turning = new Turning();
    private final Breeze breeze = new Breeze();
    private final Life life;
    private final BossLight boss = new BossLight();

    private float flickerA = 1, flickerB = 1, above = 1;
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
        if (Math.max(level.width(), level.height()) * SIZE > largest()) return null;
        try {
            return current = new DungeonLight(level, tiles, region);
        } catch (RuntimeException | Error e) {
            //too little memory, or a phone that doesn't understand it: the game looks like it did without it
            Game.reportException(e);
            current = null;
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

    /** How big a picture may be for this phone. */
    private static int largest() {
        IntBuffer size = BufferUtils.newIntBuffer(16);
        Gdx.gl.glGetIntegerv(GL20.GL_MAX_TEXTURE_SIZE, size);
        return size.get(0);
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
            //the hero sees less and less far in the halls, and there are fewer torches too
            boolean dark = level instanceof LastLevel || level.feeling == Level.Feeling.DARK || Dungeon.isChallenged(Challenges.DARKNESS) || (level.viewDistance <= 4 && !region.lava);
            float every = dark ? 0 : region.every * (1 + .22f * Math.max(0, 5 - level.viewDistance));
            floor = new FloorLight(level.width(), level.height(), level.map.clone(), visuals(), relief, Places.of(level), region, Dungeon.seedCurDepth(), every);
            floor.darken();
            lastFloor = floor;
            lastLevel = level;
            lastWork = worker.submit(() -> floor.bake(helpers));
        }
        work = lastWork;
        try {
            work.get(PATIENCE, TimeUnit.MILLISECONDS);
            work = null;
            strength = 1;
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
        fillKinds();
        bakedTexture = texture(baked, com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest);
        kindsTexture = texture(kinds, com.badlogic.gdx.graphics.Texture.TextureFilter.Nearest);
        seenTexture = texture(seen, com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        noise = texture(Noise.create(), com.badlogic.gdx.graphics.Texture.TextureFilter.Linear);
        noise.setWrap(com.badlogic.gdx.graphics.Texture.TextureWrap.Repeat, com.badlogic.gdx.graphics.Texture.TextureWrap.Repeat);
        torches = new Torches(this, floor.torches);
        air = new Air(this, floor.above, region);
        lamps = new Lamps(this, floor.above, region);
        doors = new Doors(level, view, region.hinge);
        grit = new Grit(level, tiles);
        life = new Life(this, region, level, view);
        life.hang(floor.torches);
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
        for (int i = 0; i < visuals.length; i++) {
            //a door that is just closing still looks open
            visuals[i] = level.map[i] == Terrain.DOOR && i >= level.width() ? DungeonTileSheet.getRaisedDoorTile(Terrain.DOOR, level.map[i - level.width()]) : tiles.visual(i);
        }
        return visuals;
    }

    public void destroy() {
        ready = false;
        if (current == this) current = null;
        for (Target target : new Target[]{mask, light, layers, picture, raisedPicture, shine, small, across, glow, lastGlow}) target.dispose();
        air.dispose();
        turning.dispose();
        lamps.destroy();
        noise.dispose();
        bakedTexture.dispose();
        kindsTexture.dispose();
        seenTexture.dispose();
        baked.dispose();
        kinds.dispose();
        seen.dispose();
        Texture.clear();
    }

    // --- changes of the map

    /** Something on the map isn't what it was. This may come from any thread. */
    public void mapChanged() {
        changed = true;
    }

    /** The same if nothing is what it was. */
    public void mapReplaced() {
        replaced = true;
        changed = true;
    }

    private void followChanges() {
        boolean atOnce = work != null || next != null;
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
            replace();
            copy(area[1], area[3]);
            if (atOnce) {
                ByteBuffer pixels = baked.getPixels();
                ((Buffer) pixels).position(area[1] * SIZE * baked.getWidth() * 4);
                bakedTexture.bind();
                Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
                Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, area[1] * SIZE, baked.getWidth(), (area[3] - area[1]) * SIZE,
                        GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixels);
                ((Buffer) pixels).position(0);
            } else {
                turning.start(baked, area[0] * SIZE, area[1] * SIZE, area[2] * SIZE, area[3] * SIZE);
            }
            fillKinds();
            upload(kindsTexture, kinds);
        }
        synchronized (this) {
            if (!changed || working) return;
            changed = false;
            working = true;
        }
        int[] map = level.map.clone(), visuals = visuals();
        boolean isNew = replaced;
        replaced = false;
        worker.execute(() -> {
            int[] touched = null;
            try {
                if (isNew) {
                    FloorLight another = floor.another(map, visuals);
                    another.bake(helpers);
                    if (lastLevel == level) lastFloor = another;
                    synchronized (this) {
                        next = another;
                    }
                    touched = new int[]{0, 0, level.width(), level.height()};
                } else {
                    touched = floor.change(map, visuals, helpers);
                }
            } catch (RuntimeException e) {
                Game.reportException(e);
            } finally {
                synchronized (this) {
                    working = false;
                    if (touched != null) {
                        if (update != null) {
                            touched[0] = Math.min(touched[0], update[0]);
                            touched[1] = Math.min(touched[1], update[1]);
                            touched[2] = Math.max(touched[2], update[2]);
                            touched[3] = Math.max(touched[3], update[3]);
                        }
                        update = touched;
                    }
                }
            }
        });
    }

    /** Takes down all lamps, and hangs up those of the new map. */
    private void replace() {
        synchronized (this) {
            if (next == null) return;
            floor = next;
            next = null;
        }
        torches.hang(floor.torches);
        life.hang(floor.torches);
        lamps.hang(floor.above);
        air.dispose();
        air = new Air(this, floor.above, region);
        Texture.clear();
    }

    private void copy(int top, int bottom) {
        int row = baked.getWidth() * SIZE * 4;
        ByteBuffer pixels = baked.getPixels();
        ((Buffer) pixels).position(top * row);
        pixels.put(floor.picture, top * row, (bottom - top) * row);
        ((Buffer) pixels).position(0);
    }

    /** What each tile is: walls in the first channel, what is deep in the second, and gold that glows in the third. */
    private void fillKinds() {
        byte[] walls = floor.kinds();
        ByteBuffer pixels = kinds.getPixels();
        misty = false;
        for (int i = 0; i < walls.length; i++) {
            boolean deep = level.map[i] == Terrain.CHASM || (region.niches && level.map[i] == Terrain.REGION_DECO_ALT);
            misty |= deep;
            pixels.put(i * 4, walls[i]);
            pixels.put(i * 4 + 1, (byte) (deep ? 255 : 0));
            pixels.put(i * 4 + 2, (byte) (region.gold && level.map[i] == Terrain.WALL_DECO ? 255 : 0));
        }
    }

    /** They are only on the pictures of a few special rooms, so that's where they are looked for. */
    private void findCandles() {
        boolean[] candles = new boolean[level.length()];
        boolean any = false;
        for (CustomTilemap custom : level.customTiles) {
            for (int y = 0; y < custom.tileH; y++) {
                for (int x = 0; x < custom.tileW; x++) {
                    int cell = custom.tileX + x + (custom.tileY + y) * level.width();
                    Image image = cell < 0 || cell >= candles.length ? null : custom.image(x, y);
                    if (image == null || image.texture.bitmap == null) continue;
                    RectF frame = image.frame();
                    int left = Math.round(frame.left * image.texture.width), top = Math.round(frame.top * image.texture.height), bright = 0;
                    for (int i = 0; i < SIZE * SIZE; i++) {
                        int color = image.texture.bitmap.getPixel(left + i % SIZE, top + i / SIZE);
                        if ((color >>> 24) > 230 && (color >> 16 & 255) > 217) bright++;
                    }
                    any |= candles[cell] = bright > 1;
                }
            }
        }
        if (!any) return;
        floor.candles(candles);
        mapChanged();
    }

    private static void upload(com.badlogic.gdx.graphics.Texture texture, Pixmap pixmap) {
        texture.bind();
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 1);
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, 0, pixmap.getWidth(), pixmap.getHeight(), GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, pixmap.getPixels());
    }

    /** What the hero sees, as soon as the fog is gone there. */
    private void followSight() {
        boolean[] sight = level.heroFOV;
        ByteBuffer pixels = seen.getPixels();
        int width = level.width(), hero = Dungeon.hero.pos;
        float back = SoftFog.share(false, 0);
        boolean moved = false;
        for (int i = 0; i < sight.length && i < level.length(); i++) {
            int now = pixels.get(i * 4) & 0xFF, to = sight[i] ? 255 : 0;
            if (now == to) continue;
            int dx = i % width - hero % width, dy = i / width - hero / width;
            pixels.put(i * 4, (byte) SoftFog.closer(now, to, to == 0 ? back : SoftFog.share(true, (float) Math.sqrt(dx * dx + dy * dy))));
            moved = true;
        }
        if (moved) upload(seenTexture, seen);
    }

    // --- each frame

    /**
     * Gets everything ready for what is on the screen. This has to be done before anything else is drawn.
     *
     * @param fog       what hides the places nobody sees
     * @param ground    the floor and all that lies on it
     * @param raised    what hides the characters
     * @param shining   where things may be that shine
     */
    public void prepare(FogOfWar fog, Group characters, LitLayer ground, LitLayer raised, Group... shining) {
        if (slow > 1) {
            ready = false;
            return;
        }
        try {
            draw(fog, characters, ground, raised, shining);
        } catch (RuntimeException | Error e) {
            giveUp(e);
        }
    }

    /** Something went wrong. That is no reason to end the game, it can go on without the light. */
    private void giveUp(Throwable reason) {
        Game.reportException(reason);
        slow = 2;
        ready = gathers = drawing = false;
        Target.stop();
        Blending.only(Blending.ALL);
        Blending.useDefault();
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Texture.activate(0);
        Texture.clear();
        lit(null);
    }

    private void draw(FogOfWar fog, Group characters, LitLayer ground, LitLayer raised, Group... shining) {
        watchSpeed();
        followChanges();
        followSight();

        time += Game.elapsed;
        if (work == null && strength < 1) strength = Math.min(1, strength + Game.elapsed * 1.2f);
        flickerA = (.9f + .1f * wobble(time * 1.7f)) * strength;
        //crystals don't flicker, they breathe
        flickerB = (region.secondLook == RegionLight.CRYSTAL ? .92f + .08f * (float) Math.sin(time * .8f) : .9f + .1f * wobble(time * 1.5f + 40)) * strength;

        //lanterns are quiet, stones and glowworms get a little brighter and darker, and cracks do it like something that breathes
        above = strength * (region.cracks ? .8f + .2f * (float) Math.sin(time * 1.1f) : region.above == RegionLight.LANTERN ? .95f + .05f * wobble(time * .9f + 80)
                : region.above > RegionLight.LANTERN ? .92f + .08f * (float) Math.sin(time * .6f + 2) : 1);

        boss.follow(slow == 0, Game.elapsed);
        flickerA *= boss.torches();
        flickerB *= boss.torches();
        //the sun doesn't care
        if (region.above != RegionLight.DAYLIGHT) above *= boss.torches();

        if (!ready && region.lava) findCandles();
        view.follow(Camera.main, baked.getWidth(), baked.getHeight());
        CanvasScript.view(view);
        float steps = (float) Math.floor(time % 640 * 5) / 5;
        if (slow == 0) {
            breeze.follow(characters, view, level.width(), Game.elapsed);
            torches.stir(characters, Game.elapsed);
            life.swing(characters, time, Game.elapsed);
            life.time(time);
        }
        SwayScript.time(time % 6283, slow == 0 ? breeze : null);
        MirrorScript.time(steps);

        lampReach = Math.max(1.8f, Math.min(5.2f, Dungeon.hero.viewDistance * .65f));
        if (Dungeon.hero.sprite != null) {
            heroX = feetX(Dungeon.hero.sprite);
            heroZ = feetZ(Dungeon.hero.sprite);
        }

        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        Gdx.gl.glClearColor(0, 0, 0, 0);
        lit(TurnScript.class);
        turning.follow(bakedTexture, Game.elapsed);
        this.characters = characters;
        this.fog = fog;
        boolean shines = slow == 0 && gather(shining);
        glowTime = shines ? .7f : glowTime - Game.elapsed;
        glows = slow == 0 && glowTime > 0;
        if (glows) soften(shines);
        else glowing = false;
        drawShadows(characters);
        mix();
        drawLayers(ground, raised);
        develop(steps);
        Target.stop();
        Gdx.gl.glClearColor(0, 0, 0, 1);
        Blending.useDefault();

        if (glows) glow.bind(1);
        Texture.activate(0);
        Texture.clear();
        lit(LitSpriteScript.class);
        ((LitSpriteScript) NoosaScript.get()).region(region);
        lit(null);
        ready = true;
    }

    private static float wobble(float t) {
        return (float) (Math.sin(t * 2.1) * .5 + Math.sin(t * 3.7 + 1.3) * .3 + Math.sin(t * 7.9 + .4) * .2);
    }

    static NoosaScript lit(Class<? extends NoosaScript> script) {
        NoosaScript.lit = script;
        NoosaScript.get().resetCamera();
        return NoosaScript.get();
    }

    private void quad(NoosaScript script, float left, float top, float right, float bottom, float u, float v) {
        Quad.fill(corners, left, right, top, bottom, 0, u, 0, v);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
    }

    private static void color(com.watabou.glwrap.Uniform uniform, float[] color, float strength) {
        uniform.value3f(color[0] * strength, color[1] * strength, color[2] * strength);
    }

    /** Draws whatever shines, and nothing else. Returns false if there is no such thing. */
    private boolean gather(Group[] shining) {
        shine.start(view.width, view.height);
        lit(CanvasScript.class);
        Blending.enable();
        Blending.only(Blending.SHINING);
        gathers = true;
        for (Group group : shining) {
            if (group == null || !group.exists || !group.isVisible()) continue;
            if (group instanceof LitGroup) ((LitGroup) group).drawShining();
            else group.draw();
        }
        if (characters instanceof LitGroup) ((LitGroup) characters).drawShining();
        drawWakes(1.8f);
        drawGold();
        gathers = false;
        return Blending.only(Blending.ALL);
    }

    /** Spreads it, and lets it fade in and out: the light of a fire shouldn't jump about as its sparks do. */
    private void soften(boolean shines) {
        Blending.disable();
        SpreadScript script = (SpreadScript) lit(SpreadScript.class);
        script.uTex.value1i(0);
        script.uBefore.value1i(1);
        int width = (view.width + GLOW - 1) / GLOW, height = (view.height + GLOW - 1) / GLOW;
        small.start(width, height);
        if (shines) {
            shine.bind(0);
            script.uMode.value1f(0);
            script.uStep.value2f(1f / shine.width(), 1f / shine.height());
            quad(script, -1, -1, 1, 1, width * GLOW / (float) shine.width(), height * GLOW / (float) shine.height());
        }
        script.uMode.value1f(1);
        across.start(width, height);
        small.bind(0);
        script.uStep.value2f(1f / small.width(), 0);
        quad(script, -1, -1, 1, 1, width / (float) small.width(), height / (float) small.height());
        Target before = glow;
        glowing &= before.isThere();
        glow = lastGlow;
        lastGlow = before;
        glow.start(width, height);
        across.bind(0);
        script.uMode.value1f(2);
        if (glowing) {
            before.bind(1);
            script.uShift.value4f((view.x - glowX) / (float) GLOW, (view.y - glowY) / (float) GLOW, 1f / before.width(), 1f / before.height());
        }
        script.uLeft.value1f(glowing ? (float) Math.exp(-Game.elapsed * (region.algae[1] > 0 ? 4 : 9)) : 0);
        script.uStep.value2f(0, 1f / across.height());
        quad(script, -1, -1, 1, 1, width / (float) across.width(), height / (float) across.height());
        glowX = view.x;
        glowY = view.y;
        glowing = true;
    }

    /** Adds up all the light. */
    private void mix() {
        light.start(view.width, view.height);
        Blending.disable();
        ComposeScript script = (ComposeScript) lit(ComposeScript.class);
        bakedTexture.bind(0);
        kindsTexture.bind(1);
        seenTexture.bind(2);
        mask.bind(3);
        script.uBaked.value1i(0);
        script.uKinds.value1i(1);
        script.uSeen.value1i(2);
        script.uMask.value1i(3);
        script.uGlow.value1i(4);
        if (glows) glow.bind(4);
        script.uFog.value1i(5);
        Texture.activate(5);
        Gdx.gl.glBindTexture(GL20.GL_TEXTURE_2D, fog.texture.id);
        Texture.activate(0);
        script.uFogSize.value2f(1 / fog.width(), 1 / fog.height());
        script.uPast.value1f(1 / fog.remembered());
        script.uGlowing.value3f(glows ? GLOWING : 0, glows ? 1f / GLOW / glow.width() : 0, glows ? 1f / GLOW / glow.height() : 0);
        script.uOrigin.value2f(view.x, view.y);
        script.uSize.value2f(level.width(), level.height());
        script.uHero.value4f(heroX, .85f, heroZ + .3f, lampReach);
        color(script.uSky, region.sky, 1);
        color(script.uFill, region.sky, .55f);
        script.uLeast.value4f(region.least(0), region.least(1), region.least(2), RegionLight.LEAST);
        script.uDeep.value1f(DEEP);
        color(script.uTorchA, region.first, flickerA);
        color(script.uTorchB, region.second, flickerB);
        color(script.uAbove, region.fall, above);
        script.uGustA.value3f(torches.gusts[0], torches.gusts[1], torches.gusts[2]);
        script.uGustB.value3f(torches.gusts[3], torches.gusts[4], torches.gusts[5]);
        color(script.uBoss, boss.color, boss.strength());
        script.uBossAt.value3f(boss.x, boss.z, boss.shines() ? boss.front() : 0);
        color(script.uLamp, region.lamp, 1);
        quad(script, -1, -1, 1, 1, view.width / (float) mask.width(), view.height / (float) mask.height());
    }

    /** How much is left of the light in dark places. Whoever stands there is as bright as ever, see {@link RegionLight#needed}. */
    private static final float DEEP = .55f;

    /** How much light comes from what shines. */
    private static final float GLOWING = 34;

    private Group characters;
    private FogOfWar fog;
    private boolean drawing;

    private void drawLayers(LitLayer ground, LitLayer raised) {
        layers.start(view.width, view.height * 2);
        Texture.activate(0);
        Texture.clear();
        drawing = true;
        Blending.enable();
        Blending.only(Blending.REST);
        lit(CanvasScript.class);
        Gdx.gl.glViewport(0, 0, view.width, view.height);
        //water leaves this part of the picture empty, so that it can be told from the ground
        Gdx.gl.glColorMask(true, true, true, false);
        ground.drawAll();
        Gdx.gl.glColorMask(true, true, true, true);
        Gdx.gl.glViewport(0, view.height, view.width, view.height);
        Blending.setNormalMode();
        lit(CanvasScript.class);
        raised.drawAll();
        Blending.only(Blending.ALL);
        drawing = false;
    }

    /** Puts the light on both. */
    private void develop(float steps) {
        picture.start(view.width, view.height);
        Blending.disable();
        layers.bind(0);
        light.bind(1);
        kindsTexture.bind(2);
        noise.bind(3);
        DevelopScript ground = (DevelopScript) lit(DevelopScript.class);
        ground.uLayers.value1i(0);
        ground.uLight.value1i(1);
        ground.uKinds.value1i(2);
        ground.uNoise.value1i(3);
        ground.uPixel.value4f(1f / layers.width(), 1f / layers.height(), 1f / light.width(), 1f / light.height());
        ground.uView.value4f(view.x, view.y, 0, 0);
        ground.uSize.value2f(level.width(), level.height());
        ground.uTime.value1f(steps);
        color(ground.uShade, region.shade, 1);
        color(ground.uBright, region.bright, 1);
        color(ground.uWater, region.water, 1);
        color(ground.uDeep, region.deep, 1);
        color(ground.uHaze, region.haze, 1);
        color(ground.uAlgae, region.algae, 1);
        ground.uPast.value3f(region.least(0) * RegionLight.PAST, region.least(1) * RegionLight.PAST, region.least(2) * RegionLight.PAST);
        ground.uReal.value1f(slow == 0 ? 1 : 0);
        ground.uWhat.value4f(misty ? 1 : 0, region.lava ? 1 : 0, region.cracks ? above : 0, 0);
        ground.uGold.value1f(region.gold ? GOLD * strength : 0);
        quad(ground, -1, -1, 1, 1, view.width, view.height);
        raisedPicture.start(view.width, view.height);
        noise.bind(3); //a new picture may have taken its place
        RaisedScript raised = (RaisedScript) lit(RaisedScript.class);
        raised.uLayers.value1i(0);
        raised.uLight.value1i(1);
        raised.uPixel.value4f(1f / layers.width(), 1f / layers.height(), 1f / light.width(), 1f / light.height());
        raised.uOffset.value1f(view.height);
        raised.uKinds.value1i(2);
        raised.uNoise.value1i(3);
        raised.uView.value4f(view.x, view.y, 0, 0);
        raised.uSize.value2f(level.width(), level.height());
        raised.uTime.value1f(steps);
        raised.uGold.value1f(region.gold ? GOLD * strength : 0);
        color(raised.uShade, region.shade, 1);
        color(raised.uBright, region.bright, 1);
        raised.uPast.value3f(region.least(0) * RegionLight.PAST, region.least(1) * RegionLight.PAST, region.least(2) * RegionLight.PAST);
        quad(raised, -1, -1, 1, 1, view.width, view.height);
    }

    static final float[] IDENTITY = new float[16];

    static {
        Matrix.setIdentity(IDENTITY);
    }

    /** Shows the ground or what is raised, finished, in place of its tiles. */
    void show(boolean isRaised) {
        NoosaScript script = NoosaScript.get();
        //each has a picture of its own, and is at the same place in it: phones round that place, which is different at
        // every height of a picture. The ground and what stands on it were a pixel of the screen apart then
        Target shown = isRaised ? raisedPicture : picture;
        shown.bind(0);
        Texture.clear();
        script.uModel.valueM4(IDENTITY);
        script.lighting(1, 1, 1, 1, 0, 0, 0, 0);
        script.camera(null);
        Quad.fill(corners, view.x, view.x + view.width, view.y, view.y + view.height,
                0, view.width / (float) shown.width(), 0, view.height / (float) shown.height());
        ((Buffer) quad).position(0);
        quad.put(corners);
        if (!isRaised) Blending.disable();
        script.drawQuad(quad);
        if (!isRaised) Blending.enable();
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
        mask.start(view.width, view.height);
        if (slow > 0) return;
        Blending.enable();
        Gdx.gl.glBlendFunc(GL20.GL_ONE, GL20.GL_ONE);
        ShadowScript script = (ShadowScript) lit(ShadowScript.class);
        kindsTexture.bind(2);
        Texture.activate(0);
        Texture.clear();
        script.uTex.value1i(0);
        script.uKinds.value1i(2);
        script.uOrigin.value2f(view.x, view.y);
        script.uSize.value2f(level.width(), level.height());
        script.uView.value4f(view.x, view.y, 1f / view.width, 1f / view.height);
        for (Gizmo g : LitGroup.members(characters)) {
            if (g instanceof CharSprite && g.exists && g.isVisible()) drawShadow(script, (CharSprite) g);
        }
    }

    private void drawShadow(ShadowScript script, CharSprite sprite) {
        float x = feetX(sprite), z = feetZ(sprite), solid = sprite.solid();
        if (solid <= 0 || !view.shows((x - 3) * SIZE, (z - 3) * SIZE, (x + 3) * SIZE, (z + 3) * SIZE)) return;
        int count = floor.rays(x, .4f, z, rays);
        float bodyX = x, bodyZ = z;
        x += sprite.poise().x / SIZE;
        z += sprite.poise().y / SIZE;
        script.uFeet.value2f(x, z);
        for (int i = 0; i < count; i++) {
            FloorLight.Ray ray = rays[i];
            FloorLight.Lamp lamp = ray.lamp;
            boolean fromAbove = lamp.channel == FloorLight.ABOVE;
            //how much of the light that is there comes from this one
            float share = fromAbove ? 1 : .92f * Math.min(1, ray.ground / Math.max(.01f, floor.light(x, z, lamp.channel)));
            if (share < .1f) continue;
            share *= solid;
            if (fromAbove && !floor.hung()) {
                script.uFrom.value4f(ray.x, ray.y, ray.z, 1);
            } else if (fromAbove) {
                //the shadows swing with it
                float lampX = lamp.x + swing(lamp) / SIZE, lampZ = lamp.z;
                if (Math.abs(lampX - x) + Math.abs(lampZ - z) < .3f) lampZ = z - .3f;
                script.uFrom.value4f(lampX, lamp.y, lampZ, 0);
            } else {
                script.uFrom.value4f(lamp.x, lamp.y, lamp.z, 0);
            }
            script.uChannel.value4f(lamp.channel == FloorLight.TORCH_A ? share : 0, lamp.channel == FloorLight.TORCH_B ? share : 0, fromAbove ? share : 0, 0);
            for (Image part : sprite.outline()) {
                if (part == null || part.texture == null) continue;
                RectF frame = part.frame();
                part.texture.bind();
                script.uBox.value4f(part.x - bodyX * SIZE, bodyZ * SIZE - part.y - part.height(), part.width(), part.height());
                script.uFrame.value4f(part.flipHorizontal ? frame.right : frame.left, frame.top, part.flipHorizontal ? frame.left : frame.right, frame.bottom);
                quad(script, (x - 3) * SIZE, (z - 3) * SIZE, (x + 3) * SIZE, (z + 3) * SIZE, 1, 1);
            }
        }
    }

    boolean water(int x, int y) {
        return level.map[x + y * level.width()] == Terrain.WATER;
    }

    private boolean water(float x, float y) {
        int cell = (int) (x / SIZE) + (int) (y / SIZE) * level.width();
        return x >= 0 && y >= 0 && x < level.width() * SIZE && cell < level.length() && level.map[cell] == Terrain.WATER;
    }

    /** Whoever stands at the water, and the torches above it, upside down in it. */
    private void drawMirrored() {
        MirrorScript script = (MirrorScript) lit(MirrorScript.class);
        noise.bind(3);
        Texture.activate(0);
        Texture.clear();
        script.camera(null);
        script.uModel.valueM4(IDENTITY);
        for (Gizmo g : LitGroup.members(characters)) {
            if (!(g instanceof CharSprite) || !g.exists || !g.isVisible()) continue;
            CharSprite sprite = (CharSprite) g;
            float x = feetX(sprite) * SIZE, line = Math.round(feetZ(sprite) * SIZE);
            if (sprite.alpha() < .5f || !(water(x, line + 1) || water(x, line + 6) || water(x - 7, line + 3) || water(x + 7, line + 3))) continue;
            if (!view.shows(x - 20, line - 4, x + 20, line + 30)) continue;
            for (Image part : sprite.outline()) {
                if (part != null && part.texture != null) mirror(script, part, line - 1, .5f, sprite.poise().x, sprite.poise().y + sprite.poise().up);
            }
        }
        torches.mirror(script);
        lamps.mirror(script);
    }

    void mirror(MirrorScript script, Image image, float line, float share) {
        mirror(script, image, line, share, 0, 0);
    }

    private void mirror(MirrorScript script, Image image, float line, float share, float dx, float dy) {
        RectF frame = image.frame();
        image.texture.bind();
        script.mirror(frame, line, share, 1f / image.texture.width);
        script.lighting(image.rm, image.gm, image.bm, image.am, 0, 0, 0, 0);
        float left = image.x + dx, top = line + line - image.y - image.height() + dy;
        Quad.fill(corners, left, left + image.width(), top, top + image.height(),
                image.flipHorizontal ? frame.right : frame.left, image.flipHorizontal ? frame.left : frame.right, frame.bottom, frame.top);
        ((Buffer) quad).position(0);
        quad.put(corners);
        script.drawQuad(quad);
    }

    private final float[] soft = new float[3];
    private final float[][] ways = new float[2][3], colors = new float[2][3];

    /** What is drawn next stands there. */
    void stand(Visual visual) {
        stand(feetX(visual), feetZ(visual));
    }

    void stand(float x, float z) {
        int count = floor.rays(x, .4f, z, rays);
        float flickerA = this.flickerA * torches.gust(x, z), flickerB = this.flickerB * torches.gust(x, z);
        for (int i = 0; i < 2; i++) {
            boolean used = i < count;
            boolean fromAbove = used && rays[i].lamp.channel == FloorLight.ABOVE;
            float bright = !used ? 0 : fromAbove ? rays[i].light * .42f * above
                    : rays[i].light * 1.05f * (rays[i].lamp.channel == FloorLight.TORCH_A ? flickerA : flickerB);
            float[] color = fromAbove ? region.fall : !used || rays[i].lamp.channel == FloorLight.TORCH_A ? region.first : region.second;
            for (int c = 0; c < 3; c++) colors[i][c] = color[c] * bright;
            ways[i][0] = used ? rays[i].x : 0;
            ways[i][1] = used ? rays[i].y : 1;
            ways[i][2] = used ? rays[i].z : 0;
        }
        float dx = heroX - x, dz = heroZ + .3f - z, far = (float) Math.sqrt(dx * dx + .85f * .85f + dz * dz);
        float lamp = Math.max(0, 1 - far / lampReach);
        lamp *= lamp * (3 - 2 * lamp) * (.85f / far + .35f) / 1.35f * 1.5f;
        int cell = (int) x + (int) z * level.width();
        if (cell < 0 || cell >= level.length() || !level.heroFOV[cell]) lamp = 0;
        float first = floor.light(x, z, FloorLight.TORCH_A) * flickerA, second = floor.light(x, z, FloorLight.TORCH_B) * flickerB;
        float fall = floor.light(x, z, FloorLight.ABOVE) * above, sky = floor.light(x, z, FloorLight.SKY);
        for (int c = 0; c < 3; c++) {
            soft[c] = DARKEST + region.sky[c] * (sky + .8f) * .95f + region.fall[c] * fall * .75f + (region.first[c] * first + region.second[c] * second + region.lamp[c] * lamp) * .38f;
        }
        float shine = boss.at(x, z);
        for (int c = 0; c < 3; c++) soft[c] += boss.color[c] * (sky + .4f) * .8f * shine;
        float needed = RegionLight.needed(soft[0] * .3f + soft[1] * .55f + soft[2] * .15f);
        for (int c = 0; c < 3; c++) soft[c] += region.least(c) * needed;
        //what lies in places out of sight is as the hero remembers it, see ComposeScript
        float now = cell < 0 || cell >= level.length() ? 1 : seen(cell % level.width(), cell / level.width());
        if (now < 1) {
            float was = soft[0] * .3f + soft[1] * .55f + soft[2] * .15f;
            was = (.85f + .95f * was / (1 + was * .4f)) * RegionLight.PAST;
            for (int c = 0; c < 3; c++) {
                soft[c] = was * region.least(c) * (1 - now) + soft[c] * now;
                colors[0][c] *= now;
                colors[1][c] *= now;
            }
        }
        LitSpriteScript script = (LitSpriteScript) NoosaScript.get();
        script.light(soft, ways[0], colors[0], ways[1], colors[1]);
        if (glows) {
            script.glow((x * SIZE - view.x) / GLOW / glow.width(), (z * SIZE - 4 - view.y) / GLOW / glow.height(), GLOWING, 5f / glow.width());
        } else {
            script.glow(0, 0, 0, 0);
        }
    }

    // --- what is drawn in this light

    boolean ready() {
        return ready;
    }

    /** Whether the phone is fast enough for all of it. */
    boolean extras() {
        return ready && slow == 0;
    }

    void sprites() {
        lit(LitSpriteScript.class);
    }

    void done() {
        lit(null);
    }

    private Group ripples;

    /** Where someone moves in water full of tiny creatures, they shine. */
    /** How much light gold gives to itself, and to what is around it. */
    private static final float GOLD = .42f;
    private static final float[] GOLDEN = {.125f, .085f, .028f};

    /** The soft light around the gold that is in sight. Each vein gets a little brighter and darker on its own. */
    private void drawGold() {
        if (!region.gold) return;
        NoosaScript script = NoosaScript.get();
        boolean any = false;
        int width = level.width(), right = Math.min(width, (view.x + view.width) / SIZE + 1), bottom = Math.min(level.height(), (view.y + view.height) / SIZE + 1);
        for (int y = view.y / SIZE; y < bottom; y++) {
            for (int x = view.x / SIZE; x < right; x++) {
                int cell = x + y * width;
                if (level.map[cell] != Terrain.WALL_DECO) continue;
                float much = seen(x, y) * strength * (.85f + .15f * (float) Math.sin(time * 1.1f + cell * 2.4f));
                if (much < .02f) continue;
                if (!any) {
                    any = true;
                    Blending.setLightMode();
                    TextureCache.createSolid(0xFFFFFFFF).bind();
                    script.camera(null);
                    script.uModel.valueM4(IDENTITY);
                }
                script.lighting(GOLDEN[0] * much, GOLDEN[1] * much, GOLDEN[2] * much, 1, 0, 0, 0, 0);
                //from the side of the rock that can be seen
                float midX = x * SIZE + 8 + (rock(x - 1, y) ? 5 : 0) - (rock(x + 1, y) ? 5 : 0);
                float midY = y * SIZE + (rock(x, y + 1) ? rock(x, y - 1) ? 8 : 0 : 6);
                Quad.fill(corners, midX - 6, midX + 6, midY - 6, midY + 6, .5f, .5f, .5f, .5f);
                ((Buffer) quad).position(0);
                quad.put(corners);
                script.drawQuad(quad);
            }
        }
        if (any) Blending.setNormalMode();
    }

    private boolean rock(int x, int y) {
        return x < 0 || y < 0 || x >= level.width() || y >= level.height() || floor.at(x, y) == FloorLight.WALL;
    }

    private void drawWakes(float strength) {
        if (ripples == null || region.algae[1] == 0) return;
        boolean any = false;
        for (Gizmo g : LitGroup.members(ripples)) {
            if (!g.exists || !g.isVisible()) continue;
            Image ripple = (Image) g;
            if (!any) Blending.setLightMode();
            any = true;
            float am = ripple.am;
            ripple.hardlight(region.algae[0] * strength, region.algae[1] * strength, region.algae[2] * strength);
            ripple.am = Math.min(1, am * 1.6f);
            ripple.draw();
            ripple.resetColor();
            ripple.am = am;
        }
        if (any) Blending.setNormalMode();
    }

    public Gizmo wakes() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (ready) drawWakes(1);
            }
        };
    }

    /** Has to come after the water: all from here on is ground, and covers it. */
    public Gizmo shore(Group ripples) {
        this.ripples = ripples;
        return new Gizmo() {
            @Override
            public void draw() {
                if (!drawing) return;
                if (slow == 0) drawMirrored();
                lit(CanvasScript.class);
                Gdx.gl.glColorMask(true, true, true, true);
            }
        };
    }

    /** What shines is not part of the ground: it is drawn on it, as bright as always. */
    public Gizmo shining(Group visuals) {
        return new Gizmo() {
            @Override
            public void draw() {
                if (!ready || !visuals.exists || !visuals.isVisible()) return;
                Blending.only(Blending.SHINING);
                visuals.draw();
                Blending.only(Blending.ALL);
            }
        };
    }

    public static final int NONE = SwayScript.NONE, FEATURES = SwayScript.FEATURES, RAISED = SwayScript.RAISED, WALLS = SwayScript.WALLS;

    /** What hangs on the walls. */
    public Gizmo onWalls() {
        return life.onWalls();
    }

    /** What lies around for a moment. */
    public Gizmo litter() {
        return life.onGround();
    }

    static final int NOTHING = 0, FLOOR = 1, WATER = 2, LAVA = 3;

    /** What someone would land on who falls down there. */
    int ground(float x, float y) {
        int tileX = (int) Math.floor(x / SIZE), tileY = (int) Math.floor(y / SIZE), cell = tileX + tileY * level.width();
        if (tileX < 0 || tileY < 0 || tileX >= level.width() || tileY >= level.height() || level.solid[cell] || level.pit[cell]) return NOTHING;
        return level.map[cell] != Terrain.WATER ? FLOOR : region.lava ? LAVA : WATER;
    }

    /** What comes next are plants, among other things: see {@link SwayScript}. */
    public Gizmo sway(int kind) {
        return new Gizmo() {
            @Override
            public void draw() {
                if (!drawing) return;
                if (kind == SwayScript.NONE) {
                    lit(CanvasScript.class);
                } else {
                    ((SwayScript) lit(SwayScript.class)).sheet(kind);
                }
            }
        };
    }

    /** The torches on the walls. */
    public Group torches() {
        return torches;
    }

    /** What is in the air, for above the fog: flames, beams of light, and dust. */
    public Gizmo air() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (!ready) return;
                if (glows) showGlow();
                lamps.draw();
                life.draw();
                air.draw(time, view, torches, noise);
                torches.drawFlames();
            }
        };
    }

    private void showGlow() {
        BloomScript script = (BloomScript) lit(BloomScript.class);
        glow.bind(0);
        Texture.clear();
        script.camera(null);
        script.uTex.value1i(0);
        script.uStrength.value1f(BLOOM);
        Quad.fill(corners, view.x, view.x + view.width, view.y, view.y + view.height,
                0, view.width / (float) GLOW / glow.width(), 0, view.height / (float) GLOW / glow.height());
        ((Buffer) quad).position(0);
        quad.put(corners);
        Blending.setLightMode();
        script.drawQuad(quad);
        Blending.setNormalMode();
        lit(null);
    }

    private static final float BLOOM = 3.5f;

    /** Whether the hero has been in sight of that tile. */
    boolean known(int x, int y) {
        int cell = x + y * level.width();
        return level.visited[cell] || level.mapped[cell];
    }

    /** How well the hero sees a tile, 0 to 1. */
    float seen(int x, int y) {
        return (seen.getPixels().get((x + y * level.width()) * 4) & 0xFF) / 255f;
    }

    /** The same for a place on the map in pixels. */
    float inSight(float x, float y) {
        int tileX = (int) Math.floor(x / SIZE), tileY = (int) Math.floor(y / SIZE);
        return tileX < 0 || tileY < 0 || tileX >= level.width() || tileY >= level.height() || floor.at(tileX, tileY) == FloorLight.WALL ? 0 : seen(tileX, tileY) * strength;
    }

    /** How bright all lamps are, 0 to 1: they come on slowly. */
    float strength() {
        return strength;
    }

    float flicker(int channel) {
        return channel == FloorLight.TORCH_A ? flickerA : channel == FloorLight.TORCH_B ? flickerB : above;
    }

    /** How far a lamp on a chain has swung, in pixels. */
    float swing(FloorLight.Lamp lamp) {
        return region.swing == 0 ? 0 : region.swing * (float) Math.sin((time * region.swingSpeed) % (Math.PI * 2) + lamp.phase * Math.PI * 2);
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
            GLog.w(Txt.get("light.slow"));
        }
    }

    private static DungeonLight current;
    private static boolean gathers;

    /** Whether things are drawn right now only to find out how much light they give. */
    public static boolean gathers() {
        return gathers;
    }

    /** The light of the level that is played now, or null if it is turned off. */
    static DungeonLight current() {
        return current;
    }

    public Doors doors() {
        return doors;
    }

    public Grit grit() {
        return grit;
    }

    /** Whether the level that is played now has this light. */
    public static boolean isOn() {
        return current != null && current.ready;
    }

    /** False once the phone turned out to be too slow for it. */
    public boolean works() {
        return slow < 2;
    }
}
