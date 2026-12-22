package com.cramdungeon.oni;

import com.cramdungeon.AnkiCombat;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AllyBuff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Burning;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Corruption;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.NPC;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.LeafParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShadowParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.items.stones.StoneOfAggression;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MobSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.TextureFilm;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;

/** A doll of an enemy. Every monster that sees it attacks it, and the enemy feels every hit. */
public class StrawDoll extends ArmorAbility {

    static final int HITS = 4;

    {
        baseChargeUse = 35f;
    }

    @Override
    public String targetingPrompt() {
        return Messages.get(this, "prompt");
    }

    @Override
    public int targetedPos(Char user, int dst) {
        return dst;
    }

    @Override
    protected void activate(ClassArmor armor, Hero hero, Integer target) {
        if (target == null) return;

        Char enemy = Actor.findChar(target);
        if (!BallCurse.canHit(enemy) || !Dungeon.level.heroFOV[target]) {
            GLog.w(Messages.get(this, "no_target"));
            return;
        }
        Integer cell = place(enemy, hero);
        if (cell == null) {
            GLog.w(Messages.get(this, "no_space"));
            return;
        }

        hero.busy();
        armor.charge -= chargeUse(hero);
        armor.updateQuickslot();

        //only one at a time
        for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
            if (mob instanceof Doll) mob.die(null);
        }

        Doll doll = new Doll();
        doll.of(enemy, HITS + hero.pointsInTalent(Talent.MORE_STRAW));
        doll.pos = cell;
        GameScene.add(doll);
        ScrollOfTeleportation.appear(doll, cell);
        doll.lure();

        CellEmitter.get(target).burst(ShadowParticle.CURSE, 6);
        Sample.INSTANCE.play(Assets.Sounds.CURSED);
        hero.sprite.zap(target);
        Invisibility.dispel();
        hero.spendAndNext(Actor.TICK);
    }

    /** Next to the enemy, on the side away from her if possible. */
    private static Integer place(Char enemy, Hero hero) {
        ArrayList<Integer> cells = BallCurse.freeCells(enemy.pos, false);
        if (cells.isEmpty()) {
            for (int i : PathFinder.NEIGHBOURS8) {
                int cell = enemy.pos + i;
                if (Dungeon.level.insideMap(cell) && Dungeon.level.passable[cell]) {
                    cells.addAll(BallCurse.freeCells(cell, false));
                }
            }
        }
        Integer best = null;
        float far = -1;
        Random.shuffle(cells);
        for (int cell : cells) {
            float distance = Dungeon.level.trueDistance(cell, hero.pos);
            if (distance > far) {
                far = distance;
                best = cell;
            }
        }
        return best;
    }

    @Override
    public int icon() {
        return HeroIcon.STRAW_DOLL;
    }

    @Override
    public Talent[] talents() {
        return new Talent[]{Talent.MORE_STRAW, Talent.NAILS, Talent.YOURE_NEXT, Talent.HEROIC_ENERGY};
    }

    public static class Doll extends NPC {

        private int enemy;
        private int hits;
        /** It already turned into someone else once. */
        private boolean turned;

        {
            spriteClass = DollSprite.class;

            HP = HT = 1;
            defenseSkill = 0;
            alignment = Alignment.ALLY;
            state = PASSIVE;

            properties.add(Property.INORGANIC);
            properties.add(Property.IMMOVABLE);

            immunities.add(Burning.class);
            immunities.add(Terror.class);
            immunities.add(Dread.class);
            immunities.add(Charm.class);
            immunities.add(Corruption.class);
            immunities.add(AllyBuff.class);
        }

        void of(Char enemy, int hits) {
            this.enemy = enemy.id();
            this.hits = hits;
        }

        /** Null if it's dead, or on her side by now. */
        private Char enemy() {
            Actor actor = Actor.findById(enemy);
            return actor instanceof Char && BallCurse.canHit((Char) actor) ? (Char) actor : null;
        }

        /** Makes everyone go for it. */
        void lure() {
            Buff.prolong(this, StoneOfAggression.Aggression.class, 3f);
        }

        @Override
        protected boolean act() {
            if (enemy() == null && !turnInto()) {
                die(null);
                return true;
            }
            lure();
            spend(TICK);
            return true;
        }

        /** You're next: the doll turns into the healthiest enemy around. */
        private boolean turnInto() {
            final int more = Dungeon.hero.pointsInTalent(Talent.YOURE_NEXT);
            if (turned || more == 0) return false;
            turned = true;
            Char next = null;
            for (Mob mob : Dungeon.level.mobs) {
                if (BallCurse.canFind(mob) && (Dungeon.level.heroFOV[mob.pos] || Dungeon.level.distance(pos, mob.pos) <= 4)
                        && (next == null || mob.HP > next.HP)) {
                    next = mob;
                }
            }
            if (next == null) return false;
            of(next, hits + more);
            sprite.emitter().burst(ShadowParticle.CURSE, 6);
            next.sprite.emitter().burst(ShadowParticle.CURSE, 6);
            sprite.showStatus(CharSprite.WARNING, Messages.get(this, "next"));
            Sample.INSTANCE.play(Assets.Sounds.CURSED);
            return true;
        }

        @Override
        public int defenseSkill(Char enemy) {
            return 0;
        }

        @Override
        public void damage(int dmg, Object src) {
            //only blows count, not what's in the air or on the floor
            if (!isAlive() || src instanceof Buff || src instanceof Blob) return;

            hits--;
            Char victim = enemy();
            if (sprite != null) {
                sprite.burst(0xD9B45B, 6);
                sprite.flash();
            }
            if (victim != null) {
                float times = 1f + 0.15f * Dungeon.hero.pointsInTalent(Talent.NAILS);
                if (Char.hasProp(victim, Property.BOSS)) times /= 2f;
                final int damage = BallCurse.round(dmg * times);
                //not in the middle of someone's attack
                OniHooks.later(() -> {
                    if (!BallCurse.there(victim)) return;
                    CellEmitter.get(victim.pos).burst(ShadowParticle.CURSE, 4);
                    AnkiCombat.flat(() -> victim.damage(damage, BallCurse.HARM));
                });
            }
            if (hits <= 0) die(src);
        }

        @Override
        public void die(Object cause) {
            CellEmitter.get(pos).burst(LeafParticle.GENERAL, 4);
            super.die(cause);
        }

        @Override
        public boolean reset() {
            return true;
        }

        @Override
        public boolean canInteract(Char c) {
            return false;
        }

        @Override
        public String description() {
            String text = super.description();
            //in the journal it isn't made of anyone
            if (enemy != 0) {
                Char victim = enemy();
                text += "\n\n" + Messages.get(this, "made_of", victim == null ? "?" : victim.name(), hits);
            }
            return text;
        }

        private static final String ENEMY = "enemy_id";
        private static final String HITS = "hits";
        private static final String TURNED = "turned";

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put(ENEMY, enemy);
            bundle.put(HITS, hits);
            bundle.put(TURNED, turned);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            enemy = bundle.getInt(ENEMY);
            hits = bundle.getInt(HITS);
            turned = bundle.getBoolean(TURNED);
        }
    }

    public static class DollSprite extends MobSprite {

        public static final String SHEET = "sprites/straw_doll.png";

        public DollSprite() {
            super();
            texture(SHEET);
            TextureFilm frames = new TextureFilm(texture, 12, 14);

            idle = new Animation(2, true);
            idle.frames(frames, 0, 0, 0, 1, 0, 0, 0, 2);
            run = idle.clone();
            attack = idle.clone();
            die = new Animation(10, false);
            die.frames(frames, 3, 4, 5);

            play(idle);
        }

        @Override
        public int blood() {
            return 0xFFD9B45B;
        }
    }
}
