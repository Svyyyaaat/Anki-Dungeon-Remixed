package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AllyBuff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.NPC;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.GhoulSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.SkeletonSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.WraithSprite;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;

/**
 * Someone a Kitsune called as a necromancer or a ghoul. It wanders around on its own and
 * fights, like a mirror image. There's only ever one of them.
 */
public abstract class Friend extends NPC {

    {
        alignment = Alignment.ALLY;
        state = HUNTING;

        //before other mobs
        actPriority = MOB_PRIO + 1;

        properties.add(Property.UNDEAD);

        immunities.add(AllyBuff.class);
    }

    static void call(Hero hero, Power trick, int cell) {
        for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
            if (mob instanceof Friend) mob.die(null);
        }
        final Friend friend = trick == Power.WRAITH ? new Ghost() : trick == Power.GHOUL ? new Bro() : new Bones();
        friend.pos = cell;
        GameScene.add(friend);
        ScrollOfTeleportation.appear(friend, cell);
        CellEmitter.get(cell).burst(Speck.factory(Speck.WOOL), 4);
        Sample.INSTANCE.play(Assets.Sounds.BONES);
        Dungeon.level.occupyCell(friend);
    }

    @Override
    public int attackProc(Char enemy, int damage) {
        if (enemy instanceof Mob) ((Mob) enemy).aggro(this);
        return super.attackProc(enemy, damage);
    }

    @Override
    public boolean reset() {
        return true;
    }

    public static class Bones extends Friend {
        {
            spriteClass = SkeletonSprite.class;
            HP = HT = 12;
            defenseSkill = 9;
            properties.add(Property.INORGANIC);
        }

        @Override
        public int damageRoll() {
            return Random.NormalIntRange(2, 10);
        }

        @Override
        public int attackSkill(Char target) {
            return 12;
        }

        @Override
        public int drRoll() {
            return super.drRoll() + Random.NormalIntRange(0, 5);
        }
    }

    /** One hit and it's gone, but it's hard to hit. */
    public static class Ghost extends Friend {

        private int level = Dungeon.hero == null ? 1 : Dungeon.scalingDepth();

        {
            spriteClass = WraithSprite.class;
            HP = HT = 1;
            defenseSkill = 5 * (10 + level);
            flying = true;
            properties.add(Property.INORGANIC);
        }

        @Override
        public int damageRoll() {
            return Random.NormalIntRange(1 + level / 2, 2 + level);
        }

        @Override
        public int attackSkill(Char target) {
            return 10 + level;
        }

        private static final String LEVEL = "level";

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put(LEVEL, level);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            level = bundle.getInt(LEVEL);
            defenseSkill = 5 * (10 + level);
        }
    }

    public static class Bro extends Friend {
        {
            spriteClass = GhoulSprite.class;
            HP = HT = 22;
            defenseSkill = 20;
        }

        @Override
        public int damageRoll() {
            return Random.NormalIntRange(16, 22);
        }

        @Override
        public int attackSkill(Char target) {
            return 24;
        }

        @Override
        public int drRoll() {
            return super.drRoll() + Random.NormalIntRange(0, 4);
        }
    }
}
