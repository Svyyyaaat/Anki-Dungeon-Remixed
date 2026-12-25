package com.cramdungeon.light;

import com.watabou.glwrap.Blending;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Game;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Group;
import com.watabou.noosa.Image;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;

import java.util.List;
import java.util.Random;

/** Torches on the walls. They are only a picture: nobody can take them, and nothing burns. */
class Torches extends Group {

    private static final int FRAMES = 24, WIDTH = 10, HEIGHT = 11;
    private static final float SPEED = 10; //pictures per second
    private static final int GLOW = 64;

    private final DungeonLight light;
    private Torch[] torches;
    private float time;

    /** The two torches that flicker the most because someone ran past: x and z in tiles, and how much light is gone. */
    final float[] gusts = new float[6];
    /** How near someone has to be, in tiles, and how fast a flame bends and gets up again. */
    private static final float NEAR = 1.75f, BENDS = 11, RISES = 1.9f;

    Torches(DungeonLight light, List<FloorLight.Lamp> lamps) {
        this.light = light;
        hang(lamps);
    }

    void hang(List<FloorLight.Lamp> lamps) {
        if (torches != null) forget();
        torches = new Torch[lamps.size()];
        Random random = new Random(lamps.size());
        for (int i = 0; i < torches.length; i++) torches[i] = new Torch(lamps.get(i), random.nextInt(FRAMES));
    }

    private class Torch {
        final Image holder;
        final Image flame = new Image(Assets.Environment.TORCH, 0, 0, WIDTH, HEIGHT);
        final Image glow = new Image(Assets.Environment.TORCH_GLOW);
        final FloorLight.Lamp lamp;
        /** Crystals and mushrooms have no flame. */
        final boolean crystal;
        final int channel, start, tileX, tileY;
        int frame = -1;
        float stir, way;
        boolean stirred;

        Torch(FloorLight.Lamp lamp, int start) {
            this.start = start;
            channel = lamp.channel;
            tileX = (int) lamp.x;
            tileY = (int) lamp.z; //the floor in front of it: the wall can be seen from behind, and that would give it away
            float middle = lamp.x * FloorLight.SIZE, ground = (float) Math.floor(lamp.z) * FloorLight.SIZE;
            this.lamp = lamp;
            boolean mushroom = lamp.look == RegionLight.MUSHROOM;
            crystal = lamp.look == RegionLight.CRYSTAL || mushroom;
            if (mushroom) {
                holder = new Image(Assets.Environment.LAMPS, 80 + start % 2 * 16, 0, 16, 12);
                holder.x = middle - 8;
                holder.y = ground - 12;
            } else if (crystal) {
                holder = new Image(Assets.Environment.TERRAIN_FEATURES, start % 2 * 16 + 32, 208, 16, 16);
                holder.x = middle - 8;
                holder.y = ground - 13;
                holder.flipHorizontal = start % 4 < 2;
                holder.frame(holder.frame());
            } else {
                holder = new Image(Assets.Environment.TORCH, 0, HEIGHT, 7, 9);
                holder.x = middle - 3.5f - .5f;
                holder.y = ground - 14;
            }
            if (lamp.look == RegionLight.RED_TORCH) flame.hardlight(1, .72f, .62f);
            flame.x = middle - WIDTH / 2f;
            flame.y = ground - 11 - HEIGHT;
            glow.x = middle - GLOW / 2f;
            glow.y = ground - (mushroom ? 7 : 15) - GLOW / 2f;
            if (mushroom) glow.hardlight(.2f, .85f, .7f);
            else if (crystal) glow.hardlight(.2f, .8f, .9f);
            else if (lamp.look == RegionLight.RED_TORCH) glow.hardlight(1, .47f, .23f);
            else glow.hardlight(1, .62f, .31f);
        }

        boolean onScreen(Camera camera) {
            return lamp.on && glow.x < camera.scroll.x + camera.width + 16 && glow.x + GLOW > camera.scroll.x - 16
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
            if (crystal) return;
            //nobody remembers a fire that moves
            flame.am = light.seen(tileX, tileY) * light.strength();
            if (flame.am > 0) flame();
        }

        /** The flame, which bends if someone runs past: the higher up, the further. */
        private void flame() {
            int bent = Math.round(way * stir * 2.4f);
            if (bent == 0) {
                flame.draw();
                return;
            }
            float x = flame.x, y = flame.y;
            int left = Math.max(0, frame) * WIDTH;
            for (int part = 0; part < PARTS.length; part++) {
                int top = part == 0 ? 0 : PARTS[part - 1];
                flame.frame(left, top, WIDTH, PARTS[part] - top);
                flame.x = x + Math.round(bent * (1 - part / (PARTS.length - 1f)));
                flame.y = y + top;
                flame.draw();
            }
            flame.x = x;
            flame.y = y;
            flame.frame(left, 0, WIDTH, HEIGHT);
        }

        /** How much of its light is left. */
        float left() {
            return stir <= 0 ? 1 : 1 - stir * (.30f + .10f * (float) Math.sin(time * 17 + start));
        }

        void drawFlame() {
            float seen = light.seen(tileX, tileY) * light.strength();
            if (seen <= 0 || !light.known(tileX, tileY)) return;
            if (!crystal) {
                flame.am = seen;
                flame();
            }
            Blending.setLightMode();
            float flicker = light.flicker(channel) * left();
            glow.am = .34f * flicker * flicker * seen;
            glow.draw();
            Blending.setNormalMode();
        }
    }

    private static final int[] PARTS = {3, 5, 8, HEIGHT};

    /** Whoever goes past a torch stirs the air. */
    void stir(Group characters, float delta) {
        for (Torch torch : torches) torch.stirred = false;
        for (Gizmo g : LitGroup.members(characters)) {
            if (!(g instanceof CharSprite) || !g.exists || !g.isVisible()) continue;
            CharSprite sprite = (CharSprite) g;
            float dx = sprite.poise().movesX, dy = sprite.poise().movesY;
            if (dx * dx + dy * dy < .04f) continue;
            float x = DungeonLight.feetX(sprite), z = DungeonLight.feetZ(sprite);
            for (Torch torch : torches) {
                if (torch.crystal || !torch.lamp.on) continue;
                float farX = torch.lamp.x - x, farZ = torch.lamp.z - z;
                if (farX * farX + farZ * farZ > NEAR * NEAR) continue;
                torch.stirred = true;
                //it goes along with them, or away from who comes straight at it
                if (Math.abs(dx) > .1f) torch.way = Math.signum(dx);
                else if (torch.stir == 0) torch.way = farX < 0 ? -1 : 1;
            }
        }
        for (int i = 0; i < gusts.length; i++) gusts[i] = 0;
        for (Torch torch : torches) {
            if (torch.stirred) torch.stir += (1 - torch.stir) * Math.min(1, delta * BENDS);
            else torch.stir = Math.max(0, torch.stir - delta * RISES);
            if (torch.stir == 0 || !torch.onScreen(Camera.main)) continue;
            float gone = 1 - torch.left();
            int at = gusts[2] <= gusts[5] ? 0 : 3;
            if (gone <= gusts[at + 2]) continue;
            gusts[at] = torch.lamp.x;
            gusts[at + 1] = torch.lamp.z;
            gusts[at + 2] = gone;
        }
    }

    /** How much light of the torches is left there. */
    float gust(float x, float z) {
        float left = 1;
        for (int i = 0; i < gusts.length; i += 3) {
            if (gusts[i + 2] <= 0) continue;
            float dx = x - gusts[i], dz = z - gusts[i + 1];
            left *= 1 - gusts[i + 2] * FloorLight.smooth(5, 1, (float) Math.sqrt(dx * dx + dz * dz));
        }
        return left;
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

    /** Upside down in the water below them. */
    void mirror(MirrorScript script) {
        for (Torch torch : torches) {
            if (torch.frame < 0 && !torch.crystal || !torch.onScreen(Camera.main) || !light.known(torch.tileX, torch.tileY) || !light.water(torch.tileX, torch.tileY)) continue;
            light.mirror(script, torch.crystal ? torch.holder : torch.flame, torch.tileY * FloorLight.SIZE, .9f * light.strength());
        }
    }

    /** Now and then one rises from a flame. */
    void sparks(Air air, float time) {
        for (int i = 0; i < torches.length; i++) {
            Torch torch = torches[i];
            if (torch.crystal || !torch.onScreen(Camera.main) || !light.known(torch.tileX, torch.tileY)) continue;
            float seen = light.seen(torch.tileX, torch.tileY) * light.strength();
            if (seen <= 0) continue;
            for (int k = 0; k < 4; k++) {
                float each = 2.6f + k * .7f, all = time / each + Air.hash(i * 9 + k);
                int turn = (int) all;
                float age = (all - turn) / .45f;
                if (age >= 1) continue;
                float a = Air.hash(turn * 31 + i * 7 + k), b = Air.hash(turn * 17 + i * 5 + k + 90);
                float x = torch.flame.x + WIDTH / 2f + (a - .5f) * 5 + (float) Math.sin(age * 5 + b * 6) * 2.5f * age;
                float y = torch.flame.y + 5 - age * (12 + 10 * b);
                air.mote(x, y, (1 - age) * (1 - age * .5f) * seen, 1);
            }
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
        forget();
    }

    private void forget() {
        for (Torch torch : torches) {
            torch.holder.destroy();
            torch.flame.destroy();
            torch.glow.destroy();
        }
    }
}
