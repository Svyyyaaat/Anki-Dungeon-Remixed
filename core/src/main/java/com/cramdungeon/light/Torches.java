package com.cramdungeon.light;

import com.watabou.glwrap.Blending;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.shatteredpixel.shatteredpixeldungeon.Assets;

import java.util.List;
import java.util.Random;

/** Torches on the walls. They are only a picture: nobody can take them, and nothing burns. */
class Torches extends Group {

    private static final int FRAMES = 24, WIDTH = 10, HEIGHT = 11;
    private static final float SPEED = 10; //pictures per second
    private static final int GLOW = 64;

    private final DungeonLight light;
    private final Torch[] torches;
    private float time;

    Torches(DungeonLight light, List<FloorLight.Lamp> lamps) {
        this.light = light;
        torches = new Torch[lamps.size()];
        Random random = new Random(lamps.size());
        for (int i = 0; i < torches.length; i++) torches[i] = new Torch(lamps.get(i), random.nextInt(FRAMES));
    }

    private class Torch {
        final Image holder = new Image(Assets.Environment.TORCH, 0, HEIGHT, 7, 9);
        final Image flame = new Image(Assets.Environment.TORCH, 0, 0, WIDTH, HEIGHT);
        final Image glow = new Image(Assets.Environment.TORCH_GLOW);
        final int channel, start, tileX, tileY;
        int frame = -1;

        Torch(FloorLight.Lamp lamp, int start) {
            this.start = start;
            channel = lamp.channel;
            tileX = (int) lamp.x;
            tileY = (int) lamp.z; //the floor in front of it: the wall can be seen from behind, and that would give it away
            float middle = lamp.x * FloorLight.SIZE, ground = (float) Math.floor(lamp.z) * FloorLight.SIZE;
            holder.x = middle - 3.5f - .5f;
            holder.y = ground - 14;
            flame.x = middle - WIDTH / 2f;
            flame.y = ground - 11 - HEIGHT;
            glow.x = middle - GLOW / 2f;
            glow.y = ground - 15 - GLOW / 2f;
            glow.hardlight(1, .56f, .2f);
        }

        boolean onScreen(Camera camera) {
            return glow.x < camera.scroll.x + camera.width + 16 && glow.x + GLOW > camera.scroll.x - 16
                    && glow.y < camera.scroll.y + camera.height + 16 && glow.y + GLOW > camera.scroll.y - 16;
        }

        void draw() {
            if (!light.known(tileX, tileY)) return;
            int now = ((int) (time * SPEED) + start) % FRAMES;
            if (now != frame) {
                frame = now;
                flame.frame(now * WIDTH, 0, WIDTH, HEIGHT);
            }
            holder.draw();
            flame.am = light.shine();
            flame.draw();
        }

        void drawFlame() {
            float seen = light.seen(tileX, tileY) * light.shine();
            if (seen <= 0 || !light.known(tileX, tileY)) return;
            flame.am = seen;
            flame.draw();
            Blending.setLightMode();
            float flicker = light.flicker(channel);
            glow.am = .34f * flicker * flicker * seen;
            glow.draw();
            Blending.setNormalMode();
        }
    }

    @Override
    public synchronized void update() {
        super.update();
        time += Game.elapsed;
        if (time > FRAMES / SPEED) time -= FRAMES / SPEED;
    }

    @Override
    public synchronized void draw() {
        if (!light.ready()) return;
        Camera camera = Camera.main;
        for (Torch torch : torches) {
            torch.holder.camera = torch.flame.camera = torch.glow.camera = camera;
            if (torch.onScreen(camera)) torch.draw();
        }
    }

    void drawFlames() {
        for (Torch torch : torches) {
            if (torch.onScreen(Camera.main)) torch.drawFlame();
        }
    }

    @Override
    public synchronized void destroy() {
        super.destroy();
        for (Torch torch : torches) {
            torch.holder.destroy();
            torch.flame.destroy();
            torch.glow.destroy();
        }
    }
}
