package com.cramdungeon.light;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalSpire;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM300;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DwarfKing;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Goo;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Tengu;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.YogDzewa;
import com.shatteredpixel.shatteredpixeldungeon.ui.BossHealthBar;

/**
 * When the fight with a boss starts, the torches burn low and the room lights up in the color of the boss, spreading
 * from where it stands. It gets calmer after that, and everything is as before once the boss is gone.
 */
final class BossLight {

    private static final float[] SLIME = {.17f, .40f, .13f}, BLOOD = {.52f, .17f, .15f}, FURNACE = {.95f, .50f, .13f},
            ALARM = {.95f, .20f, .10f}, GOLD = {1.05f, .55f, .16f}, EYES = {.58f, .10f, .08f}, ICE = {.20f, .34f, .46f}, EARTH = {.44f, .33f, .20f};

    /** The torches go down for so long before the light comes, and it gets so many tiles far each second. */
    private static final float WAITS = .55f, SPREADS = 8.5f;
    /** How long it takes until it is calm, and until it is gone after the fight. */
    private static final float CALMS = 4.5f, GOES = 2.4f;

    private Mob boss;
    private boolean known;
    private float age, power;

    final float[] color = {0, 0, 0};
    float x, z;

    void follow(boolean works, float delta) {
        delta = Math.min(.1f, delta);
        Mob now = works ? BossHealthBar.boss() : null;
        if (now != null && now != boss) {
            //whoever comes back in the middle of a fight finds the room like that
            age = known || power > 0 ? 0 : 60;
            boss = now;
            float[] first = look();
            if (power <= 0) {
                System.arraycopy(first, 0, color, 0, 3);
                x = Dungeon.hero.pos % Dungeon.level.width() + .5f;
                z = Dungeon.hero.pos / Dungeon.level.width() + .6f;
                if (seen()) {
                    x = DungeonLight.feetX(boss.sprite);
                    z = DungeonLight.feetZ(boss.sprite);
                }
            }
            power = 1;
        }
        known = true;
        if (now == null) {
            boss = null;
            power = Math.max(0, power - delta / GOES);
            return;
        }
        age += delta;
        float[] target = look();
        float some = 1 - (float) Math.exp(-delta * 2.2f);
        for (int c = 0; c < 3; c++) color[c] += (target[c] - color[c]) * some;
        //one can't tell from it where a boss is that nobody sees
        if (seen()) {
            x += (DungeonLight.feetX(boss.sprite) - x) * some;
            z += (DungeonLight.feetZ(boss.sprite) - z) * some;
        }
    }

    private boolean seen() {
        return boss.sprite != null && boss.sprite.visible && boss.pos >= 0 && boss.pos < Dungeon.level.length() && Dungeon.level.heroFOV[boss.pos];
    }

    private float[] look() {
        if (boss instanceof Goo) return SLIME;
        if (boss instanceof Tengu) return BLOOD;
        if (boss instanceof DM300) return ((DM300) boss).supercharged ? ALARM : FURNACE;
        if (boss instanceof DwarfKing) return GOLD;
        if (boss instanceof YogDzewa) return EYES;
        if (boss instanceof CrystalSpire) return ICE;
        return EARTH;
    }

    boolean shines() {
        return power > 0 && age > WAITS;
    }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** How strong it is. */
    float strength() {
        return smooth(power) * (.62f + .38f * smooth(1 - (age - 2) / (CALMS - 2)));
    }

    /** How far it has come, in tiles. */
    float front() {
        return Math.max(0, age - WAITS) * SPREADS;
    }

    /** How much is left of the light of all torches. */
    float torches() {
        float low = smooth(age / .7f) * (.30f + .28f * smooth(1 - (age - 1.4f) / (CALMS - 1.4f)));
        return 1 - low * smooth(power);
    }

    /** How much of it gets to a place, see ComposeScript. */
    float at(float x, float z) {
        if (!shines()) return 0;
        float far = (float) Math.sqrt((x - this.x) * (x - this.x) + (z - this.z) * (z - this.z));
        return strength() * smooth((front() - far) / 3.5f) * (.5f + .5f * smooth(1 - far / 9));
    }
}
