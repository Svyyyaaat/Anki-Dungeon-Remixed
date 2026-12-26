package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AllyBuff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.NPC;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Pushing;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.BeeSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.GhoulSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.SkeletonSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.SwarmSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.WraithSprite;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;

/**
 * Someone a Kitsune called as a necromancer, a ghoul or a bee. It wanders around on its own and
 * fights, like a mirror image. There's only ever one of them, other than the flies.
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

    /** It's gone when she can't do this anymore. If it's null, it stays. */
    Power onlyWith;

    static void call(Hero hero, Power trick, int cell) {
        for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
            if (mob instanceof Friend && !(mob instanceof Fly)) mob.die(null);
        }
        final Friend friend = trick == Power.WRAITH ? new Ghost() : trick == Power.GHOUL ? new Bro()
                : trick == Power.BEE ? new Bee() : new Bones();
        friend.pos = cell;
        GameScene.add(friend);
        ScrollOfTeleportation.appear(friend, cell);
        CellEmitter.get(cell).burst(Speck.factory(Speck.WOOL), 4);
        Sample.INSTANCE.play(trick == Power.BEE ? Assets.Sounds.BEE : Assets.Sounds.BONES);
        Dungeon.level.occupyCell(friend);
    }

    /** One more fly for her swarm, right next to her. */
    static void fly(Hero hero) {
        if (!Shifted.can(hero, Power.FLIES)) return;
        final ArrayList<Integer> cells = new ArrayList<>();
        for (int i : PathFinder.NEIGHBOURS8) {
            final int cell = hero.pos + i;
            if (!Dungeon.level.solid[cell] && (Dungeon.level.passable[cell] || Dungeon.level.avoid[cell])
                    && Actor.findChar(cell) == null) {
                cells.add(cell);
            }
        }
        if (cells.isEmpty()) return;
        final Fly fly = new Fly();
        fly.pos = Random.element(cells);
        GameScene.add(fly, 1f);
        Actor.add(new Pushing(fly, hero.pos, fly.pos));
        Dungeon.level.occupyCell(fly);
    }

    @Override
    protected boolean act() {
        if (onlyWith != null && !Shifted.can(Dungeon.hero, onlyWith)) {
            if (sprite != null && sprite.visible) CellEmitter.get(pos).burst(Speck.factory(Speck.WOOL), 3);
            destroy();
            if (sprite != null) sprite.killAndErase();
            return true;
        }
        return super.act();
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

    /** Comes when the Kitsune is hurt as a swarm of flies, and is gone when she isn't one anymore. */
    public static class Fly extends Friend {
        {
            spriteClass = SwarmSprite.class;
            HP = HT = 1;
            defenseSkill = 5;
            flying = true;
            onlyWith = Power.FLIES;
            properties.remove(Property.UNDEAD);
        }

        @Override
        public int damageRoll() {
            return Random.NormalIntRange(1, 4);
        }

        @Override
        public int attackSkill(Char target) {
            return 10;
        }
    }

    /** As strong as one from a honeypot, and gone when the Kitsune isn't a bee anymore. */
    public static class Bee extends Friend {

        private int level = Dungeon.hero == null ? 1 : Dungeon.scalingDepth();

        {
            spriteClass = BeeSprite.class;
            HP = HT = (2 + level) * 4;
            defenseSkill = 9 + level;
            flying = true;
            onlyWith = Power.BEE;
            properties.remove(Property.UNDEAD);
        }

        @Override
        protected Char chooseEnemy() {
            final Char enemy = super.chooseEnemy();
            return enemy instanceof com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Bee ? null : enemy;
        }

        @Override
        public int damageRoll() {
            return Random.NormalIntRange(HT / 10, HT / 4);
        }

        @Override
        public int attackSkill(Char target) {
            return defenseSkill;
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
            defenseSkill = 9 + level;
        }
    }
}
