package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Chill;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FlavourBuff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Paralysis;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Roots;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM300;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DwarfKing;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Goo;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Tengu;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.Splash;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.Camera;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;

/** For a few turns she's one of the bosses she beat. Which one is a surprise. */
public class BossFace extends ArmorAbility {

    static final int TURNS = 10;

    {
        baseChargeUse = 35f;
    }

    enum Face {
        GOO(Goo.class, 5),
        TENGU(Tengu.class, 10),
        DM300(DM300.class, 15),
        KING(DwarfKing.class, 20);

        final Class<? extends Mob> mob;
        /** The floor it lives on. */
        final int floor;

        Face(Class<? extends Mob> mob, int floor) {
            this.mob = mob;
            this.floor = floor;
        }

        String title() {
            return Messages.get(mob, "name");
        }
    }

    private static Face random() {
        final ArrayList<Face> beaten = new ArrayList<>();
        for (Face face : Face.values()) {
            if (Statistics.deepestFloor > face.floor) beaten.add(face);
        }
        return beaten.isEmpty() ? Face.GOO : Random.element(beaten);
    }

    @Override
    protected void activate(ClassArmor armor, Hero hero, Integer target) {
        armor.charge -= chargeUse(hero);
        armor.updateQuickslot();

        final Boss before = hero.buff(Boss.class);
        if (before != null) before.detach();
        become(hero, random());

        final int fright = hero.pointsInTalent(Talent.STAGE_FRIGHT);
        if (fright > 0) {
            for (Mob mob : KitsuneHooks.visibleEnemies()) Buff.prolong(mob, Paralysis.class, fright);
        }
        hero.sprite.operate(hero.pos);
        hero.spendAndNext(Actor.TICK);
    }

    static boolean isTengu(Hero hero) {
        final Boss boss = hero.buff(Boss.class);
        return boss != null && boss.face == Face.TENGU;
    }

    static void become(Hero hero, Face face) {
        Buff.detach(hero, Shifted.class);
        final Boss boss = new Boss();
        boss.face = face;
        boss.attachTo(hero);
        boss.last(TURNS + 2 * hero.pointsInTalent(Talent.ENCORE));

        Shifted.puff(hero);
        Sample.INSTANCE.play(Assets.Sounds.CHALLENGE);
        Camera.main.shake(1, 0.4f);
        GLog.p(Messages.get(BossFace.class, "you_are", face.title()));
    }

    @Override
    public int icon() {
        return HeroIcon.BOSS_FACE;
    }

    @Override
    public Talent[] talents() {
        return new Talent[]{Talent.ENCORE, Talent.METHOD_ACTING, Talent.STAGE_FRIGHT, Talent.HEROIC_ENERGY};
    }

    public static class Boss extends FlavourBuff {

        private Face face = Face.GOO;
        private int hits;
        private float turns = TURNS;

        {
            type = buffType.POSITIVE;
        }

        private void last(float turns) {
            this.turns = turns;
            spend(turns);
        }

        private int points() {
            return ((Hero) target).pointsInTalent(Talent.METHOD_ACTING);
        }

        @Override
        public boolean attachTo(Char target) {
            if (!super.attachTo(target)) return false;
            if (face == Face.DM300) {
                for (Class<? extends Buff> cls : STOPPERS) Buff.detach(target, cls);
            }
            return true;
        }

        @SuppressWarnings("unchecked")
        private static final Class<? extends Buff>[] STOPPERS =
                new Class[]{Slow.class, Chill.class, Frost.class, Cripple.class, Roots.class, Paralysis.class};

        @Override
        public HashSet<Class> immunities() {
            final HashSet<Class> immunities = super.immunities();
            if (face == Face.DM300) java.util.Collections.addAll(immunities, STOPPERS);
            return immunities;
        }

        /** Goo pumps itself up: every second hit is a big one. */
        float strength() {
            if (face == Face.DM300) return 1.5f;
            if (face != Face.GOO) return 1f;
            hits++;
            BuffIndicator.refreshHero();
            if (hits % 2 != 0) return 1f;
            Camera.main.shake(2, 0.2f);
            return 3f;
        }

        void hit(Char enemy, int damage) {
            if (face == Face.GOO && hits % 2 == 0) {
                for (int i : PathFinder.NEIGHBOURS8) {
                    final Char other = Actor.findChar(target.pos + i);
                    if (other == enemy || !KitsuneHooks.isEnemy(other)) continue;
                    if (other.sprite.visible) Splash.at(other.sprite.center(), 0xFF000000, 5);
                    KitsuneHooks.harm(other, damage);
                }
            }
            if (face != Face.DM300) return;
            final int direction = enemy.pos - target.pos;
            if (!Dungeon.level.adjacent(target.pos, enemy.pos)) return;
            //after the hit itself
            KitsuneHooks.later(() -> {
                if (KitsuneHooks.isEnemy(enemy)) KitsuneHooks.knock(enemy, direction, 2);
            });
        }

        int protect(int damage) {
            if (face == Face.GOO) {
                damage = Math.round(KitsuneHooks.squish((Hero) target, damage, 10) * (1f - 0.1f * points()));
            } else if (face == Face.TENGU || face == Face.DM300) {
                damage = Math.round(damage * (0.5f - 0.1f * points()));
                if (face == Face.TENGU) KitsuneHooks.later(this::jumpAway);
            } else if (face == Face.KING) {
                final Mob victim = KitsuneHooks.closest(target, Integer.MAX_VALUE, null);
                if (victim != null) {
                    final int passed = Math.round(damage * (0.5f + 0.1f * points()));
                    damage -= passed;
                    KitsuneHooks.harm(victim, passed);
                }
            }
            return damage;
        }

        private void jumpAway() {
            if (target == null || !target.isAlive() || target.rooted || target.buff(Boss.class) != this) return;
            final ArrayList<Integer> cells = new ArrayList<>();
            for (int cell = 0; cell < Dungeon.level.length(); cell++) {
                final int distance = Dungeon.level.distance(target.pos, cell);
                if (distance >= 3 && distance <= 5 && Dungeon.level.heroFOV[cell] && Dungeon.level.passable[cell]
                        && Actor.findChar(cell) == null
                        && new Ballistica(target.pos, cell, Ballistica.STOP_TARGET | Ballistica.STOP_SOLID).collisionPos == cell) {
                    cells.add(cell);
                }
            }
            final Integer to = Random.element(cells);
            if (to == null) return;
            CellEmitter.get(target.pos).burst(Speck.factory(Speck.WOOL), 6);
            Sample.INSTANCE.play(Assets.Sounds.PUFF);
            target.sprite.interruptMotion();
            target.move(to, false);
            target.sprite.place(to);
            CellEmitter.get(to).burst(Speck.factory(Speck.WOOL), 6);
            Dungeon.level.occupyCell(target);
            Dungeon.observe();
            GameScene.updateFog();
            ((Hero) target).interrupt();
        }

        @Override
        public void detach() {
            super.detach();
            Shifted.puff(target);
        }

        @Override
        public void fx(boolean on) {
            if (target.sprite instanceof HeroSprite) FoxFire.wear(target.sprite, on ? FoxSkin.of(face) : null);
        }

        @Override
        public int icon() {
            return BuffIndicator.BOSS_FACE;
        }

        @Override
        public float iconFadePercent() {
            return Math.max(0, (turns - visualcooldown()) / turns);
        }

        @Override
        public String name() {
            return face.title();
        }

        @Override
        public String desc() {
            final int points = target == null ? 0 : points();
            String text = Messages.get(BossFace.class, face.name().toLowerCase(Locale.ENGLISH), 50 + 10 * points);
            if (face == Face.GOO) {
                if (points > 0) text += " " + Messages.get(BossFace.class, "goo_less", 10 * points);
                text += " " + Messages.get(BossFace.class, hits % 2 == 0 ? "goo_later" : "goo_next");
            }
            return text + "\n\n" + Messages.get(BossFace.class, "left", dispTurns());
        }

        private static final String FACE = "face";
        private static final String HITS = "hits";
        private static final String TURNS_IN_ALL = "turns";

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put(FACE, face);
            bundle.put(HITS, hits);
            bundle.put(TURNS_IN_ALL, turns);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            face = bundle.getEnum(FACE, Face.class);
            hits = bundle.getInt(HITS);
            turns = bundle.getFloat(TURNS_IN_ALL);
        }
    }
}
