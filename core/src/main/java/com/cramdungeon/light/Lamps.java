package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.watabou.glwrap.Blending;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Image;

import java.util.List;

/**
 * What hangs or floats above the floor and shines: lanterns, and stones that dwarves have made. Like
 * {@link Torches} they are only a picture. If someone or something is behind one, it can be seen through.
 */
final class Lamps {

    private static final int SIZE = FloorLight.SIZE, GLOW = 64, LINKS = 3;
    /** How much wider the shine around a lantern is than its picture. */
    private static final float HALO = 1.6f;

    private final DungeonLight light;
    private final RegionLight region;
    private Lamp[] lamps;
    private float time;

    Lamps(DungeonLight light, List<FloorLight.Lamp> above, RegionLight region) {
        this.light = light;
        this.region = region;
        hang(above);
    }

    void hang(List<FloorLight.Lamp> above) {
        if (lamps != null) destroy();
        boolean any = region.above == RegionLight.LANTERN || region.above == RegionLight.STONE;
        lamps = new Lamp[any ? above.size() : 0];
        for (int i = 0; i < lamps.length; i++) lamps[i] = new Lamp(above.get(i));
    }

    private class Lamp {
        final FloorLight.Lamp lamp;
        final Image body, glow = new Image(Assets.Environment.TORCH_GLOW);
        final Image[] chain;
        final int tileX, tileY, from, to;
        final float x, y;
        float solid = 1;

        Lamp(FloorLight.Lamp lamp) {
            this.lamp = lamp;
            tileX = (int) lamp.x;
            tileY = (int) lamp.z;
            x = lamp.x * SIZE;
            y = lamp.z * SIZE - lamp.y * Air.UP;
            int width = Dungeon.level.width();
            from = tileX + (int) ((y - 9) / SIZE) * width;
            to = tileX + (int) ((y + 6) / SIZE) * width;
            if (region.above == RegionLight.LANTERN) {
                body = new Image(Assets.Environment.LAMPS, 0, 0, 9, 12);
                chain = new Image[LINKS];
                for (int i = 0; i < LINKS; i++) chain[i] = new Image(Assets.Environment.LAMPS, 10, 0, 3, 8);
                glow.hardlight(1, .73f, .40f);
                glow.scale.set(HALO);
            } else {
                body = new Image(Assets.Environment.LAMPS, 16, 0, 7, 10);
                chain = new Image[0];
                glow.hardlight(.80f, .58f, 1);
            }
        }

        boolean place(Camera camera) {
            if (!light.known(tileX, tileY)) return false;
            if (x + GLOW < camera.scroll.x || x - GLOW > camera.scroll.x + camera.width || y + GLOW < camera.scroll.y || y - GLOW > camera.scroll.y + camera.height) return false;
            if (region.above == RegionLight.LANTERN) {
                float swing = light.swing(lamp);
                body.x = Math.round(x - 4.5f + swing);
                body.y = Math.round(y - 9);
                for (int i = 0; i < LINKS; i++) {
                    chain[i].x = Math.round(x - 1.5f + swing * (LINKS - i) / (LINKS + 1f));
                    chain[i].y = body.y - 8 * (i + 1);
                }
            } else {
                body.frame(16 + (int) (time * 5 + lamp.phase * 8) % 8 * 8, 0, 7, 10);
                body.x = Math.round(x - 3.5f);
                body.y = Math.round(y - 5 + (float) Math.sin(time * .9f + lamp.phase * 6.28f) * 2);
            }
            glow.x = body.x + body.width / 2 - glow.width() / 2;
            glow.y = body.y + (region.above == RegionLight.LANTERN ? 8 : 5) - glow.height() / 2;
            body.camera = glow.camera = camera;
            for (Image link : chain) link.camera = camera;
            return true;
        }

        private boolean something(int cell) {
            Level level = Dungeon.level;
            return Actor.findChar(cell) != null || level.heaps.get(cell) != null || level.plants.get(cell) != null;
        }

        void draw() {
            boolean hides = something(from) || something(to);
            solid += Math.max(-1, Math.min(1, (hides ? .28f : 1) - solid)) * Math.min(1, Game.elapsed * 5);
            float seen = light.seen(tileX, tileY), bright = .3f + .7f * seen;
            body.am = solid;
            body.rm = body.gm = body.bm = bright;
            body.draw();
            for (int i = 0; i < chain.length; i++) {
                chain[i].am = solid * (1 - (i + .6f) / LINKS);
                chain[i].rm = chain[i].gm = chain[i].bm = bright;
                chain[i].draw();
            }
            if (seen <= 0) return;
            Blending.setLightMode();
            glow.am = .30f * light.flicker(FloorLight.ABOVE) * seen;
            glow.draw();
            Blending.setNormalMode();
        }
    }

    void draw() {
        time = (time + Game.elapsed) % 6283;
        for (Lamp lamp : lamps) {
            if (lamp.place(Camera.main)) lamp.draw();
        }
    }

    /** Upside down in the water below them. */
    void mirror(MirrorScript script) {
        for (Lamp lamp : lamps) {
            if (light.water(lamp.tileX, lamp.tileY + 1) && lamp.place(Camera.main)) light.mirror(script, lamp.body, (lamp.tileY + .5f) * SIZE, light.strength());
        }
    }

    void destroy() {
        for (Lamp lamp : lamps) {
            lamp.body.destroy();
            lamp.glow.destroy();
            for (Image link : lamp.chain) link.destroy();
        }
    }
}
