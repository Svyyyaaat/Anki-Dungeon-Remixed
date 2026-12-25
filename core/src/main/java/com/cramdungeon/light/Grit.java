package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.watabou.gltextures.SmartTexture;
import com.watabou.gltextures.TextureCache;
import com.watabou.glwrap.Blending;
import com.watabou.glwrap.Quad;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.NoosaScript;

import java.nio.Buffer;
import java.nio.FloatBuffer;
import java.util.Random;

/** Dust under someone's feet, and sparks if a blow lands. All of it are single pixels of the map. */
public final class Grit {

    private static final int SIZE = FloorLight.SIZE, MOST = 40;

    private final Level level;
    private final DungeonTilemap tiles;
    private final SmartTexture sheet;
    //not the dice of the game: these must not change what happens in it
    private final Random random = new Random();

    private final Bits dust = new Bits(), sparks = new Bits();
    private final FloatBuffer quads = Quad.createSet(MOST);
    private final float[] corners = new float[16];

    /** A few of them, the oldest make room for new ones. */
    private static final class Bits {
        final float[] x = new float[MOST], y = new float[MOST], speedX = new float[MOST], speedY = new float[MOST],
                age = new float[MOST], life = new float[MOST], u = new float[MOST], v = new float[MOST];
        int next;
        boolean any;

        synchronized int add(float x, float y, float speedX, float speedY, float life) {
            int i = next;
            next = (next + 1) % MOST;
            this.x[i] = x;
            this.y[i] = y;
            this.speedX[i] = speedX;
            this.speedY[i] = speedY;
            this.life[i] = life;
            age[i] = 0;
            any = true;
            return i;
        }

        synchronized void move(float delta, float falls, float slows) {
            if (!any) return;
            any = false;
            float keep = (float) Math.exp(-slows * delta);
            for (int i = 0; i < MOST; i++) {
                if (age[i] >= life[i]) continue;
                age[i] += delta;
                x[i] += speedX[i] * delta;
                y[i] += speedY[i] * delta;
                speedX[i] *= keep;
                speedY[i] = speedY[i] * keep + falls * delta;
                any = true;
            }
        }
    }

    Grit(Level level, DungeonTilemap tiles) {
        this.level = level;
        this.tiles = tiles;
        sheet = TextureCache.get(level.tilesTex());
    }

    private float between(float least, float most) {
        return least + (most - least) * random.nextFloat();
    }

    /** Someone who walks that way sets their foot down here. */
    void dust(float x, float y, float dx, float dy, int amount) {
        int tileX = (int) (x / SIZE), tileY = (int) ((y - 1) / SIZE), cell = tileX + tileY * level.width();
        if (x < 0 || y < 1 || tileX >= level.width() || cell >= level.length() || level.water[cell]) return;
        int kind = level.map[cell], visual = tiles.visual(cell);
        if (visual < 0 || kind == Terrain.CHASM || kind == Terrain.OPEN_DOOR) return;
        float way = (float) Math.sqrt(dx * dx + dy * dy);
        if (way > 0) {
            dx /= way;
            dy /= way;
        }
        for (int i = 0; i < amount; i++) {
            int bit = dust.add(x - dx * 3 + between(-4, 4), y - 1 - dy * 2 + between(-1.5f, .5f),
                    -dx * between(4, 16) + between(-7, 7), -dy * between(2, 8) - between(5, 12), between(.24f, .44f));
            //it is what the ground is made of
            dust.u[bit] = (visual % 16 * SIZE + 2 + random.nextInt(12) + .5f) / sheet.width;
            dust.v[bit] = (visual / 16 * SIZE + 2 + random.nextInt(12) + .5f) / sheet.height;
        }
    }

    /** Something hit this place from one side, and they fly on to the other. */
    void sparks(float x, float y, float dx, float dy, int amount) {
        for (int i = 0; i < amount; i++) {
            float turn = between(-1.1f, 1.1f), speed = between(35, 95);
            float cos = (float) Math.cos(turn), sin = (float) Math.sin(turn);
            sparks.add(x + between(-1, 1), y + between(-1, 1), (dx * cos - dy * sin) * speed, (dx * sin + dy * cos) * speed - 18, between(.13f, .3f));
        }
    }

    /** Lies on the ground, which gets its light later on. */
    public Gizmo onGround() {
        return new Gizmo() {
            @Override
            public void update() {
                dust.move(Game.elapsed, -4, 5);
                sparks.move(Game.elapsed, 190, 3);
            }

            @Override
            public void draw() {
                if (!dust.any) return;
                int count = 0;
                for (int i = 0; i < MOST; i++) {
                    float age = dust.age[i] / dust.life[i];
                    if (!(age < 1)) continue;
                    add(dust, i, age < .5f ? 2 : 1, dust.u[i], dust.v[i]);
                    count++;
                }
                show(this, count, sheet, 1.25f, 1.22f, 1.2f, .8f);
            }
        };
    }

    /** These are light themselves. */
    public Gizmo inAir() {
        return new Gizmo() {
            @Override
            public void draw() {
                if (!sparks.any) return;
                Blending.setLightMode();
                for (int hot = 0; hot < 2; hot++) {
                    int count = 0;
                    for (int i = 0; i < MOST; i++) {
                        float age = sparks.age[i] / sparks.life[i];
                        if (!(age < 1) || (age < .45f) != (hot == 1)) continue;
                        add(sparks, i, 1, .5f, .5f);
                        count++;
                    }
                    SmartTexture white = TextureCache.createSolid(0xFFFFFFFF);
                    if (hot == 1) show(this, count, white, 1, .86f, .56f, .95f);
                    else show(this, count, white, .95f, .5f, .18f, .7f);
                }
                Blending.setNormalMode();
            }
        };
    }

    private void add(Bits bits, int i, int size, float u, float v) {
        float x = (float) Math.floor(bits.x[i]), y = (float) Math.floor(bits.y[i]);
        Quad.fill(corners, x, x + size, y, y + size, u, u, v, v);
        quads.put(corners);
    }

    private void show(Gizmo gizmo, int count, SmartTexture texture, float r, float g, float b, float a) {
        ((Buffer) quads).position(0);
        if (count == 0) return;
        NoosaScript script = NoosaScript.get();
        texture.bind();
        script.camera(gizmo.camera());
        script.uModel.valueM4(DungeonLight.IDENTITY);
        script.lighting(r, g, b, a, 0, 0, 0, 0);
        script.drawQuadSet(quads, count);
        ((Buffer) quads).position(0);
    }
}
