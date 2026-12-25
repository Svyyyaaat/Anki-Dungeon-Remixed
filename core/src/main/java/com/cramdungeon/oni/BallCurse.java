package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bleeding;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Burning;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Daze;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Ooze;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mimic;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Piranha;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Statue;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.NPC;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.Splash;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.BlastParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.FlameParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.LeafParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.RainbowParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.ShadowParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SmokeParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SnowParticle;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.SparkParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.Armor;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.AntiEntropy;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Bulk;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Corrosion;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Displacement;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Metabolism;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Multiplicity;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Overgrowth;
import com.shatteredpixel.shatteredpixeldungeon.items.armor.curses.Stench;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.items.stones.StoneOfAggression;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.CursedWand;
import com.shatteredpixel.shatteredpixeldungeon.items.wands.WandOfBlastWave;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.Weapon;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Annoying;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Dazzling;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Displacing;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Explosive;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Friendly;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Polarized;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Pressurized;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Sacrificial;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Wayward;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.curses.Wondrous;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.Image;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * The 19 curses the ball can hold: the ones of cursed weapons and armor, turned on the
 * enemy it hits, and her own Fire. Strength is counted in C, a bit more than one normal hit
 * at her level. Fire does about 1.1 C. Those with a catch do more than that, and those that
 * also keep the enemy busy a bit less.
 * With several at once they go off from top to bottom: first those that hurt, then those
 * that move someone, and Friendly last, as being hit makes it wear off.
 */
public enum BallCurse {

    FIRE(null) {
        @Override
        void strike(Strike s) {
            CellEmitter.get(s.pos).burst(FlameParticle.FACTORY, 8);
            Sample.INSTANCE.play(Assets.Sounds.BURNING);
            s.deal(s.enemy, 0.3f * hit(), new Burning());
            s.burn(2 + Dungeon.hero.lvl / 5);
        }

        @Override
        Object[] numbers() {
            return new Object[]{least(0.3f * hit()), most(0.3f * hit()), 2 + Dungeon.hero.lvl / 5};
        }
    },

    SACRIFICIAL(Sacrificial.class) {
        @Override
        void strike(Strike s) {
            if (!s.there()) return;
            CellEmitter.get(s.pos).burst(ShadowParticle.CURSE, 6);
            Sample.INSTANCE.play(Assets.Sounds.CURSED);
            float times = 0.75f + 0.95f * s.enemy.HP / s.enemy.HT;
            if (s.enemy.isImmune(Bleeding.class)) {
                s.hurt(times / 2f);
            } else {
                s.bleed(times);
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{Math.round(0.75f * curse()), Math.round(1.7f * curse())};
        }
    },

    EXPLOSIVE(Explosive.class) {
        @Override
        void strike(Strike s) {
            CellEmitter.center(s.pos).burst(BlastParticle.FACTORY, 30);
            CellEmitter.get(s.pos).burst(SmokeParticle.FACTORY, 4);
            Sample.INSTANCE.play(Assets.Sounds.BLAST);
            for (Char ch : s.everyone()) {
                ch.damage(Math.max(0, round(blast() * s.power) - ch.drRoll()), HARM);
            }
            if (s.onHer()) {
                s.hero.damage(Math.max(0, round(blastOnHer()) - s.hero.drRoll()), HARM);
            }
        }

        @Override
        Object[] numbers() {
            int depth = Dungeon.scalingDepth();
            return new Object[]{2 + depth, 8 + 3 * depth};
        }
    },

    CORROSION(Corrosion.class) {
        @Override
        void strike(Strike s) {
            Sample.INSTANCE.play(Assets.Sounds.DEBUFF);
            for (int i : PathFinder.NEIGHBOURS9) {
                if (!Dungeon.level.solid[s.pos + i]) Splash.at(s.pos + i, 0x000000, 5);
            }
            for (Char ch : s.everyone()) {
                StrongAcid.on(ch, round(5 * s.power));
            }
            if (s.onHer() && s.hero.buff(Ooze.class) == null) {
                Ooze ooze = Buff.affect(s.hero, Ooze.class);
                if (ooze.target != null) ooze.set(2f);
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{new java.text.DecimalFormat("#.#").format(StrongAcid.perTurn())};
        }
    },

    STENCH(Stench.class) {
        @Override
        void strike(Strike s) {
            CellEmitter.get(s.pos).burst(Speck.factory(Speck.STENCH), 12);
            Sample.INSTANCE.play(Assets.Sounds.GAS);
            for (Char ch : s.everyone()) {
                s.hurt(ch, 0.6f, HARM);
                Stopped.stop(ch, Stopped.Gagging.class, s.stop(ch, 2));
            }
            if (s.onHer()) s.loseTurn("cough");
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.6f), high(0.6f)};
        }
    },

    POLARIZED(Polarized.class) {
        @Override
        void strike(Strike s) {
            if (s.right) {
                CellEmitter.center(s.pos).burst(SparkParticle.FACTORY, 12);
                Sample.INSTANCE.play(Assets.Sounds.LIGHTNING, 0.7f);
                s.hurt(1.7f);
            } else {
                CellEmitter.get(s.pos).burst(SmokeParticle.FACTORY, 4);
                Sample.INSTANCE.play(Assets.Sounds.MISS);
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(1.7f), high(1.7f)};
        }
    },

    ANTI_ENTROPY(AntiEntropy.class) {
        @Override
        void strike(Strike s) {
            CellEmitter.get(s.pos).burst(FlameParticle.FACTORY, 6);
            Sample.INSTANCE.play(Assets.Sounds.SHATTER);
            s.hurt(0.5f);
            s.burn(2 + Dungeon.hero.lvl / 6);
            for (int i : PathFinder.NEIGHBOURS8) {
                if (!Dungeon.level.solid[s.pos + i]) CellEmitter.get(s.pos + i).burst(SnowParticle.FACTORY, 4);
            }
            for (Char ch : s.neighbours()) {
                Buff.prolong(ch, Frost.class, s.turns(ch, 3));
            }
            if (s.onHer()) s.loseTurn("brr");
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.5f), high(0.5f), 2 + Dungeon.hero.lvl / 6};
        }
    },

    DAZZLING(Dazzling.class) {
        @Override
        void strike(Strike s) {
            if (Dungeon.level.heroFOV[s.pos]) GameScene.flash(0x60FFFFFF);
            Sample.INSTANCE.play(Assets.Sounds.BLAST, 0.6f, 1.3f);
            s.hurt(0.6f);
            for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
                boolean sees = mob == s.enemy ? s.there() : canFind(mob)
                        && mob.fieldOfView != null && mob.fieldOfView.length == Dungeon.level.length() && mob.fieldOfView[s.pos];
                if (sees) {
                    Buff.prolong(mob, Blindness.class, s.turns(mob, 5));
                    Buff.prolong(mob, Daze.class, s.turns(mob, 5));
                }
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.6f), high(0.6f)};
        }
    },

    WAYWARD(Wayward.class) {
        @Override
        void strike(Strike s) {
            Sample.INSTANCE.play(Assets.Sounds.DEBUFF);
            s.hurt(0.75f);
            if (s.there()) Buff.prolong(s.enemy, Astray.class, s.turns(s.enemy, Astray.TURNS));
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.75f), high(0.75f)};
        }
    },

    BULK(Bulk.class) {
        @Override
        void strike(Strike s) {
            Sample.INSTANCE.play(Assets.Sounds.DEGRADE);
            s.hurt(0.8f);
            if (s.there()) Buff.prolong(s.enemy, Slow.class, s.turns(s.enemy, 7));
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.8f), high(0.8f)};
        }
    },

    ANNOYING(Annoying.class) {
        @Override
        void strike(Strike s) {
            CellEmitter.center(s.pos).start(Speck.factory(Speck.SCREAM), 0.3f, 3);
            Sample.INSTANCE.play(Assets.Sounds.ALERT, 1f, 1.4f);
            s.hurt(0.75f);
            if (!s.there()) return;
            int turns = s.stop(s.enemy, 2);
            Stopped.stop(s.enemy, Stopped.Screaming.class, turns);
            Buff.prolong(s.enemy, StoneOfAggression.Aggression.class, turns + 1);
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.75f), high(0.75f)};
        }
    },

    METABOLISM(Metabolism.class) {
        private static final float USUAL = 0.9f;
        private static final float HUNGRY = 1.2f;

        @Override
        void strike(Strike s) {
            Sample.INSTANCE.play(Assets.Sounds.EAT, 0.8f, 1.2f);
            int before = s.enemy.HP;
            Hunger hunger = s.hero.buff(Hunger.class);
            s.hurt(hunger != null && hunger.hunger() >= Hunger.HUNGRY ? HUNGRY : USUAL);
            int eaten = before - Math.max(0, s.enemy.HP);
            if (eaten <= 0 || !s.hero.isAlive()) return;
            int healing = Math.min(Math.max(1, round(0.5f * eaten)), s.hero.HT - s.hero.HP);
            if (healing > 0) {
                s.hero.HP += healing;
                s.hero.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(healing), FloatingText.HEALING);
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(USUAL), high(USUAL), low(HUNGRY), high(HUNGRY)};
        }
    },

    OVERGROWTH(Overgrowth.class) {
        @Override
        void strike(Strike s) {
            CellEmitter.get(s.pos).burst(LeafParticle.GENERAL, 12);
            Sample.INSTANCE.play(Assets.Sounds.PLANT);
            if (!s.there()) return;
            if (!s.right) {
                int healing = Math.min(Math.max(1, s.enemy.HT / 5), s.enemy.HT - s.enemy.HP);
                if (healing > 0) {
                    s.enemy.HP += healing;
                    s.enemy.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(healing), FloatingText.HEALING);
                }
                return;
            }
            switch (Random.Int(5)) {
                case 0:
                    CellEmitter.get(s.pos).burst(FlameParticle.FACTORY, 8);
                    s.hurt(0.5f, new Burning());
                    s.burn(5);
                    break;
                case 1:
                    if (s.enemy.isImmune(Bleeding.class)) {
                        s.hurt(0.85f);
                    } else {
                        s.bleed(1.7f);
                    }
                    break;
                case 2:
                    s.hurt(0.75f);
                    if (!s.there()) break;
                    Buff.prolong(s.enemy, Slow.class, s.turns(s.enemy, 6));
                    Buff.prolong(s.enemy, Daze.class, s.turns(s.enemy, 5));
                    break;
                case 3:
                    s.hurt(0.75f);
                    if (!s.there()) break;
                    Buff.prolong(s.enemy, Blindness.class, s.turns(s.enemy, 5));
                    Buff.prolong(s.enemy, Slow.class, s.turns(s.enemy, 5));
                    Buff.prolong(s.enemy, Daze.class, s.turns(s.enemy, 5));
                    break;
                default:
                    s.hurt(0.5f);
                    Stopped.stop(s.enemy, Stopped.Stunned.class, s.stop(s.enemy, 3));
                    break;
            }
        }
    },

    MULTIPLICITY(Multiplicity.class) {
        @Override
        void strike(Strike s) {
            if (s.right) {
                int copies = 0;
                for (Mob mob : Dungeon.level.mobs) {
                    if (mob instanceof OniCopy) copies++;
                }
                if (copies >= OniCopy.MOST) {
                    s.hurt(0.9f);
                    return;
                }
                ArrayList<Integer> cells = freeCells(s.pos, false);
                Random.shuffle(cells);
                ArrayList<Integer> close = freeCells(s.hero.pos, false);
                Random.shuffle(close);
                cells.addAll(close);
                for (int cell : cells) {
                    if (copies >= OniCopy.MOST) break;
                    if (Actor.findChar(cell) != null) continue;
                    OniCopy.appear(s.hero, cell, s.power);
                    copies++;
                }
            } else if (s.there() && s.enemy instanceof Mob && !s.boss(s.enemy)
                    && !Char.hasProp(s.enemy, Char.Property.MINIBOSS) && !Char.hasProp(s.enemy, Char.Property.IMMOVABLE)
                    && !(s.enemy instanceof Mimic) && !(s.enemy instanceof Statue) && !(s.enemy instanceof NPC)) {
                ArrayList<Integer> cells = freeCells(s.pos, Char.hasProp(s.enemy, Char.Property.LARGE));
                Mob twin = cells.isEmpty() ? null : Multiplicity.duplicate((Mob) s.enemy);
                if (twin == null) return;
                twin.HP = Math.max(1, twin.HT / 2);
                //worth nothing: no experience and no loot at any level
                twin.maxLvl = -5;
                CurseMarks.mark(twin, MULTIPLICITY, CurseMarks.TURNS);
                Buff.detach(twin, Tagged.class);
                twin.pos = Random.element(cells);
                GameScene.add(twin);
                ScrollOfTeleportation.appear(twin, twin.pos);
            }
        }
    },

    DISPLACEMENT(Displacement.class) {
        @Override
        void strike(Strike s) {
            s.hurt(0.8f);
            if (!s.there()) return;
            if (!s.remote && canSwap(s.hero, s.enemy)) {
                int hers = s.hero.pos;
                int its = s.enemy.pos;
                ScrollOfTeleportation.appear(s.enemy, hers);
                ScrollOfTeleportation.appear(s.hero, its);
                Dungeon.observe();
                GameScene.updateFog();
            }
            if (s.there()) Stopped.stop(s.enemy, Stopped.Stunned.class, s.stop(s.enemy, 2));
        }

        private boolean canSwap(Hero hero, Char enemy) {
            return hero.isAlive()
                    && !hero.rooted && !enemy.rooted
                    && !Char.hasProp(enemy, Char.Property.IMMOVABLE) && !(enemy instanceof Piranha)
                    && (!Char.hasProp(enemy, Char.Property.LARGE) || Dungeon.level.openSpace[hero.pos])
                    && (hero.flying || !Dungeon.level.pit[enemy.pos] && !Dungeon.level.avoid[enemy.pos] && Dungeon.level.passable[enemy.pos]);
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(0.8f), high(0.8f)};
        }
    },

    PRESSURIZED(Pressurized.class) {
        @Override
        void strike(Strike s) {
            WandOfBlastWave.BlastWave.blast(s.pos);
            Sample.INSTANCE.play(Assets.Sounds.PUFF);
            s.hurt(1.1f);
            if (!s.there() || s.from == s.enemy.pos) return;
            Ballistica aim = new Ballistica(s.from, s.enemy.pos, Ballistica.STOP_TARGET);
            Ballistica away = new Ballistica(aim.collisionPos, aim.path.get(aim.path.size() - 1), Ballistica.PROJECTILE);
            WandOfBlastWave.throwChar(s.enemy, away, round(4 * s.power), false, true, HARM);
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(1.1f), high(1.1f)};
        }
    },

    DISPLACING(Displacing.class) {
        @Override
        void strike(Strike s) {
            s.hurt(1.2f);
            if (!s.there()) return;
            int before = s.enemy.pos;
            if (!s.boss(s.enemy) && !Char.hasProp(s.enemy, Char.Property.IMMOVABLE) && !Dungeon.bossLevel()
                    && ScrollOfTeleportation.teleportChar(s.enemy)) {
                if (Dungeon.level.heroFOV[before]) {
                    CellEmitter.get(before).start(Speck.factory(Speck.LIGHT), 0.2f, 3);
                }
                if (s.enemy instanceof Mob && ((Mob) s.enemy).state == ((Mob) s.enemy).HUNTING) {
                    ((Mob) s.enemy).state = ((Mob) s.enemy).WANDERING;
                }
            } else {
                Stopped.stop(s.enemy, Stopped.Startled.class, 1);
            }
        }

        @Override
        Object[] numbers() {
            return new Object[]{low(1.2f), high(1.2f)};
        }
    },

    WONDROUS(Wondrous.class) {
        @Override
        void strike(Strike s) {
            if (!s.there() || s.enemy.pos == s.hero.pos) return;
            s.enemy.sprite.emitter().burst(RainbowParticle.BURST, 25);
            Item ball = s.hero.belongings.getItem(CursedBall.class);
            if (ball == null) return;
            Ballistica aim = new Ballistica(s.hero.pos, s.enemy.pos, Ballistica.STOP_TARGET);
            //only good things if she didn't throw it, and none that reach her
            boolean good = s.right || s.remote;
            CursedWand.CursedEffect effect;
            do {
                effect = CursedWand.randomValidEffect(ball, s.hero, aim, good);
            } while (s.remote && reachesHer(effect));
            effect.effect(ball, s.hero, aim, good);
        }

        /** Even the good version of these hits her when she's close, moves or roots her, or opens a window. */
        private boolean reachesHer(CursedWand.CursedEffect effect) {
            return effect instanceof CursedWand.SpawnRegrowth
                    || effect instanceof CursedWand.ForestFire
                    || effect instanceof CursedWand.RandomGas
                    || effect instanceof CursedWand.RandomAreaEffect
                    || effect instanceof CursedWand.Explosion
                    || effect instanceof CursedWand.Geyser
                    || effect instanceof CursedWand.InterFloorTeleport
                    || effect instanceof CursedWand.Petrify
                    || effect instanceof CursedWand.AbortRetryFail
                    || effect instanceof CursedWand.RandomTransmogrify;
        }
    },

    FRIENDLY(Friendly.class) {
        @Override
        void strike(Strike s) {
            if (!s.there()) return;
            CellEmitter.center(s.pos).start(Speck.factory(Speck.HEART), 0.2f, 5);
            Sample.INSTANCE.play(Assets.Sounds.CHARMS);
            Charm charm = Buff.prolong(s.enemy, Charm.class, s.turns(s.enemy, 6));
            charm.object = s.hero.id();
            charm.ignoreNextHit = true;
        }
    };

    /** What it is on a weapon or armor, null for her own. */
    private final Class<?> source;

    BallCurse(Class<?> source) {
        this.source = source;
    }

    abstract void strike(Strike s);

    /** For the description, at her current level. */
    Object[] numbers() {
        return new Object[0];
    }

    public String title() {
        return Messages.get(BallCurse.class, key() + ".title");
    }

    public String desc() {
        Object[] numbers = Dungeon.hero == null ? new Object[0] : numbers();
        return Messages.get(BallCurse.class, key() + ".desc", numbers);
    }

    /** What happens if it goes off on her. */
    public String onHer() {
        return Messages.get(BallCurse.class, key() + ".her",
                Dungeon.hero == null ? 2 : Backfire.burning(Dungeon.hero));
    }

    private String key() {
        return name().toLowerCase(Locale.ENGLISH);
    }

    public Image icon() {
        return icon(0);
    }

    /** The same picture without a background, for the button on the side of the screen and her info page. */
    public Image plainIcon() {
        return icon(16);
    }

    private Image icon(int y) {
        Image icon = new Image(ICONS);
        icon.frame(16 * ordinal(), y, 16, 16);
        return icon;
    }

    public static final String ICONS = "custom/oni_curses.png";

    /** The curse of a weapon or armor, null if it has none. */
    public static BallCurse of(Item item) {
        Object effect = null;
        if (item instanceof Weapon) effect = ((Weapon) item).enchantment;
        if (item instanceof Armor) effect = ((Armor) item).glyph;
        if (effect != null) {
            for (BallCurse curse : values()) {
                if (curse.source == effect.getClass()) return curse;
            }
        }
        return null;
    }

    static String[] names(Collection<BallCurse> curses) {
        ArrayList<String> names = new ArrayList<>();
        for (BallCurse curse : curses) {
            names.add(curse.name());
        }
        return names.toArray(new String[0]);
    }

    static List<BallCurse> fromNames(String[] names) {
        ArrayList<BallCurse> curses = new ArrayList<>();
        if (names != null) {
            for (String name : names) {
                BallCurse curse = fromName(name);
                if (curse != null) curses.add(curse);
            }
        }
        return curses;
    }

    /** Null for one that doesn't exist (anymore). */
    static BallCurse fromName(String name) {
        for (BallCurse curse : values()) {
            if (curse.name().equals(name)) return curse;
        }
        return null;
    }

    // --- numbers

    /** What Explosive does to an enemy, without their armor. */
    static float blast() {
        int depth = Dungeon.scalingDepth();
        return Random.NormalIntRange(2 + depth, 8 + 3 * depth);
    }

    /** She only gets a part of it. */
    static float blastOnHer() {
        return 0.75f * blast();
    }

    /**
     * H: one normal hit at her level. Less than that in the beginning: a throw takes no turn, so
     * it mustn't be enough to kill someone who's asleep.
     */
    static float hit() {
        int lvl = Dungeon.hero.lvl;
        return 1 + 0.6f * lvl + 0.018f * lvl * lvl;
    }

    /**
     * C: what all curses but Fire are counted in. Fire burns as well at level 1 as later on, and
     * next to that a part of H would be nearly nothing for the first few floors.
     */
    static float curse() {
        return hit() + 2;
    }

    private static int low(float times) {
        return least(times * curse());
    }

    private static int high(float times) {
        return most(times * curse());
    }

    private static int least(float damage) {
        return Math.round(0.75f * damage);
    }

    private static int most(float damage) {
        return Math.round(1.25f * damage);
    }

    /** Rounds up or down at random, so that it's right on average. */
    static int round(float value) {
        int floor = (int) Math.floor(value);
        return floor + (Random.Float() < value - floor ? 1 : 0);
    }

    // --- who

    private static boolean isEnemy(Char ch) {
        return ch.alignment == Char.Alignment.ENEMY;
    }

    /** Whether the ball hurts them. It just bounces off her friends and people. */
    public static boolean canHit(Char ch) {
        return ch != null && ch != Dungeon.hero && ch.isAlive()
                && (isEnemy(ch) || ch instanceof Mimic && ch.alignment == Char.Alignment.NEUTRAL);
    }

    /** The same for what finds its own way to someone: that doesn't give away a mimic or wake a statue. */
    static boolean canFind(Char ch) {
        return canHit(ch) && isEnemy(ch)
                && !(ch instanceof Statue && ((Statue) ch).state == ((Statue) ch).PASSIVE);
    }

    /**
     * Whether it can still feel something. A ghoul that was knocked down or Tengu between two
     * rooms isn't dead, but not on the level either.
     */
    static boolean there(Char ch) {
        return ch.isAlive() && Actor.findChar(ch.pos) == ch;
    }

    /** Tiles next to {@code pos} where someone could stand. */
    static ArrayList<Integer> freeCells(int pos, boolean large) {
        ArrayList<Integer> cells = new ArrayList<>();
        for (int i : PathFinder.NEIGHBOURS8) {
            int cell = pos + i;
            if (Dungeon.level.insideMap(cell) && Dungeon.level.passable[cell] && !Dungeon.level.pit[cell]
                    && Actor.findChar(cell) == null && (!large || Dungeon.level.openSpace[cell])) {
                cells.add(cell);
            }
        }
        return cells;
    }

    /** Where the damage comes from, for the rankings if it kills her. */
    public static class Harm implements Hero.Doom {
        @Override
        public void onDeath() {
            Dungeon.fail(this);
            GLog.n(Messages.get(this, "ondeath"));
        }
    }

    static final Harm HARM = new Harm();

    /** One curse going off on one enemy. */
    static final class Strike {
        final Hero hero;
        final Char enemy;
        /** Where it got hit. By now it may be dead, or gone because of another curse. */
        final int pos;
        /** Where it came from, to throw things back. */
        final int from;
        final boolean right;
        /** She didn't throw it just now, so nothing of it reaches her. */
        final boolean remote;
        final float power;

        Strike(Hero hero, Char enemy, int pos, int from, boolean right, boolean remote, float power) {
            this.hero = hero;
            this.enemy = enemy;
            this.pos = pos;
            this.from = from;
            this.right = right;
            this.remote = remote;
            this.power = power;
        }

        boolean there() {
            return BallCurse.there(enemy);
        }

        void hurt(float times) {
            hurt(enemy, times, HARM);
        }

        void hurt(float times, Object source) {
            hurt(enemy, times, source);
        }

        void hurt(Char ch, float times, Object source) {
            deal(ch, times * curse(), source);
        }

        void deal(Char ch, float damage, Object source) {
            if (!BallCurse.there(ch)) return;
            ch.damage(Random.NormalIntRange(least(damage * power), most(damage * power)), source);
        }

        void burn(int turns) {
            if (!there()) return;
            Burning burning = Buff.affect(enemy, Burning.class);
            if (burning.target != null) burning.reignite(enemy, turns * power);
        }

        /** For {@code times} C in total. */
        void bleed(float times) {
            if (!there()) return;
            //each turn it's between half and all of what it was, that adds up to three times the start
            Buff.affect(enemy, Bleeding.class).set(times * curse() * power / 3f, BallCurse.class);
        }

        boolean boss(Char ch) {
            return Char.hasProp(ch, Char.Property.BOSS);
        }

        /** How long something that hinders {@code ch} lasts. */
        float turns(Char ch, float turns) {
            return turns * power * (boss(ch) ? 0.5f : 1f);
        }

        /** The same for being stopped, in whole turns. */
        int stop(Char ch, int turns) {
            return (int) Math.ceil(turns(ch, turns) - 0.01f);
        }

        /** Living enemies next to where it went off, without the one that was hit. */
        ArrayList<Char> neighbours() {
            ArrayList<Char> all = new ArrayList<>();
            for (int i : PathFinder.NEIGHBOURS9) {
                Char ch = Actor.findChar(pos + i);
                if (ch != null && ch != enemy && isEnemy(ch) && ch.isAlive()) all.add(ch);
            }
            return all;
        }

        /** The one that was hit, if it's still there, and those next to it. */
        ArrayList<Char> everyone() {
            ArrayList<Char> all = neighbours();
            if (there()) all.add(0, enemy);
            return all;
        }

        /** Whether it hits her as well. */
        boolean onHer() {
            return !remote && hero.isAlive() && Dungeon.level.distance(hero.pos, pos) <= 1;
        }

        void loseTurn(String why) {
            hero.sprite.showStatus(CharSprite.WARNING, Messages.get(BallCurse.class, why));
            hero.spend(Actor.TICK);
        }
    }
}
