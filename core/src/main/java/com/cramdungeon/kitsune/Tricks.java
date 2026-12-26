package com.cramdungeon.kitsune;

import com.cramdungeon.AnkiCombat;
import com.cramdungeon.Nearby;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Challenges;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.CorrosiveGas;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.ToxicGas;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Web;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bleeding;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.CrystalWisp;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.DM100;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Eye;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Shaman;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Warlock;
import com.shatteredpixel.shatteredpixeldungeon.effects.Beam;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Chains;
import com.shatteredpixel.shatteredpixeldungeon.effects.Effects;
import com.shatteredpixel.shatteredpixeldungeon.effects.Lightning;
import com.shatteredpixel.shatteredpixeldungeon.effects.MagicMissile;
import com.shatteredpixel.shatteredpixeldungeon.effects.Pushing;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.particles.PurpleParticle;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.MasterThievesArmband;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfTeleportation;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.CellSelector;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.tiles.DungeonTilemap;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.Game;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Locale;

/** The things a Kitsune can do with a button while she's a monster. Each of them takes a turn. */
final class Tricks {

    private static final int LEAP_RANGE = 5;

    private Tricks() {
    }

    static String name(Power trick) {
        return Messages.get(Tricks.class, trick.name().toLowerCase(Locale.ENGLISH));
    }

    static void use(Hero hero, Shifted form, Power trick) {
        switch (trick) {
            case SKELETON:
            case WRAITH:
            case GHOUL:
            case BEE:
                summon(hero, form, trick);
                break;
            case BEAM:
                if (!form.charged) {
                    charge(hero, form);
                    break;
                }
                //fall through
            default:
                aim(form, Messages.get(Tricks.class, trick.name().toLowerCase(Locale.ENGLISH) + "_prompt"),
                        cell -> at(hero, form, trick, cell));
        }
    }

    private interface OnCell {
        void at(int cell);
    }

    private static void aim(final Shifted form, final String prompt, final OnCell action) {
        GameScene.selectCell(new CellSelector.Listener() {
            @Override
            public void onSelect(Integer cell) {
                if (cell != null && form.isOn() && Dungeon.hero.ready) action.at(cell);
            }

            @Override
            public String prompt() {
                return prompt;
            }
        });
    }

    private static void no(String reason) {
        GLog.w(Messages.get(Tricks.class, reason));
    }

    private static void at(Hero hero, Shifted form, Power trick, int cell) {
        if (cell == hero.pos) {
            no("not_here");
            return;
        }
        switch (trick) {
            case WEB:
            case GAS:
            case ACID_GAS:
                spray(hero, form, trick, cell);
                return;
            case BEAM:
                beam(hero, form, cell);
                return;
            case STEAL:
                steal(hero, form, Actor.findChar(cell));
                return;
            case LEAP:
                leap(hero, form, Actor.findChar(cell));
                return;
            default:
        }

        //something flies at them, so whoever is in the way gets it
        final Ballistica path = new Ballistica(hero.pos, cell,
                trick == Power.CHAIN ? Ballistica.PROJECTILE : Ballistica.MAGIC_BOLT);
        final Char enemy = Dungeon.level.heroFOV[cell] ? Actor.findChar(path.collisionPos) : null;
        if (!KitsuneHooks.isTarget(enemy)) {
            no("no_target");
            return;
        }
        switch (trick) {
            case LIGHTNING:
                lightning(hero, form, enemy);
                break;
            case LASER:
                laser(hero, form, enemy);
                break;
            case CHAIN:
                chain(hero, form, enemy, path);
                break;
            case TELEPORT:
                teleport(hero, form, enemy);
                break;
            case DARK_BOLT:
                bolt(hero, form, enemy, MagicMissile.SHADOW, Assets.Sounds.ZAP, () ->
                        strike(hero, enemy, 1f, new Warlock.DarkBolt(), false));
                break;
            case WEAKEN:
                curse(hero, form, enemy, MagicMissile.SHAMAN_RED, () ->
                        Buff.prolong(enemy, Weakness.class, Weakness.DURATION));
                break;
            case EXPOSE:
                curse(hero, form, enemy, MagicMissile.SHAMAN_BLUE, () ->
                        Buff.prolong(enemy, Vulnerable.class, Vulnerable.DURATION));
                break;
            case HEX:
                curse(hero, form, enemy, MagicMissile.SHAMAN_PURPLE, () ->
                        Buff.prolong(enemy, Hex.class, Hex.DURATION));
                break;
            default:
        }
    }

    /** The turn is over. */
    private static void done(Hero hero) {
        Invisibility.dispel();
        hero.spendAndNext(Actor.TICK);
    }

    private static void start(Hero hero, Shifted form) {
        hero.busy();
        form.payTrick();
    }

    // --- hits

    /** A hit with something other than her weapon, but as strong as that. False if it missed. */
    private static boolean strike(Hero hero, Char enemy, float times, Object source, boolean armor) {
        if (!enemy.isAlive()) return false;
        if (enemy.isInvulnerable(source.getClass())) {
            enemy.sprite.showStatus(CharSprite.POSITIVE, Messages.get(Char.class, "invulnerable"));
            return false;
        }
        if (enemy instanceof Mob) ((Mob) enemy).aggro(hero);
        if (!Char.hit(hero, enemy, true)) {
            enemy.sprite.showStatus(CharSprite.NEUTRAL, enemy.defenseVerb());
            Sample.INSTANCE.play(Assets.Sounds.MISS);
            return false;
        }
        int damage = Math.round(hero.damageRoll() * times * KitsuneHooks.strength(hero, enemy));
        if (armor) damage -= enemy.drRoll();
        damage = Math.max(1, damage);

        final int before = enemy.HP + enemy.shielding();
        enemy.sprite.flash();
        enemy.sprite.bloodBurstA(hero.sprite.center(), damage);
        enemy.damage(damage, source);
        KitsuneHooks.drain(hero, Shifted.of(hero), before - Math.max(0, enemy.HP + enemy.shielding()));
        return true;
    }

    private static void bolt(Hero hero, Shifted form, Char enemy, int missile, String sound, Runnable land) {
        start(hero, form);
        hero.sprite.zap(enemy.pos);
        Sample.INSTANCE.play(sound);
        MagicMissile.boltFromChar(hero.sprite.parent, missile, hero.sprite, enemy.pos, () ->
                AnkiCombat.exchange(hero, enemy, () -> {
                    land.run();
                    done(hero);
                }));
    }

    private static void curse(Hero hero, Shifted form, Char enemy, int missile, Runnable effect) {
        bolt(hero, form, enemy, missile, Assets.Sounds.ZAP, () -> {
            if (strike(hero, enemy, 0.5f, new Shaman.EarthenBolt(), true) && enemy.isAlive()) {
                Sample.INSTANCE.play(Assets.Sounds.DEBUFF);
                effect.run();
            }
        });
    }

    private static void lightning(Hero hero, Shifted form, Char enemy) {
        start(hero, form);
        hero.sprite.zap(enemy.pos);
        Sample.INSTANCE.play(Assets.Sounds.LIGHTNING);
        hero.sprite.parent.add(new Lightning(hero.sprite.center(), enemy.sprite.center(), () ->
                AnkiCombat.exchange(hero, enemy, () -> {
                    strike(hero, enemy, 0.75f, new DM100.LightningBolt(), false);
                    done(hero);
                })));
    }

    private static void laser(Hero hero, Shifted form, Char enemy) {
        start(hero, form);
        hero.sprite.zap(enemy.pos);
        Sample.INSTANCE.play(Assets.Sounds.RAY);
        final Beam ray = new Beam.LightRay(hero.sprite.center(), enemy.sprite.center());
        ray.hardlight(0x66B3FF);
        hero.sprite.parent.add(ray);
        AnkiCombat.exchange(hero, enemy, () -> {
            strike(hero, enemy, 0.75f, new CrystalWisp.LightBeam(), false);
            done(hero);
        });
    }

    /** She opens her eye. The beam is ready next turn. */
    private static void charge(Hero hero, Shifted form) {
        start(hero, form);
        form.charged = true;
        hero.sprite.centerEmitter().start(MagicMissile.MagicParticle.ATTRACTING, 0.05f, 20);
        Sample.INSTANCE.play(Assets.Sounds.CHARGEUP);
        hero.spendAndNext(2 * Actor.TICK);
    }

    private static void beam(Hero hero, Shifted form, int cell) {
        final Ballistica path = new Ballistica(hero.pos, cell, Ballistica.STOP_SOLID);
        final ArrayList<Char> hit = new ArrayList<>();
        for (int c : path.subPath(1, path.dist)) {
            Char ch = Actor.findChar(c);
            if (KitsuneHooks.isTarget(ch)) hit.add(ch);
        }
        if (hit.isEmpty()) {
            no("no_target");
            return;
        }
        hero.busy();
        form.charged = false;
        hero.sprite.zap(cell);
        Sample.INSTANCE.play(Assets.Sounds.RAY);
        hero.sprite.parent.add(new Beam.DeathRay(hero.sprite.center(),
                DungeonTilemap.raisedTileCenterToWorld(path.collisionPos)));
        AnkiCombat.exchange(hero, hit.get(0), () -> {
            for (Char ch : hit) {
                CellEmitter.center(ch.pos).burst(PurpleParticle.BURST, Random.IntRange(1, 2));
                strike(hero, ch, 1.5f, new Eye.DeathGaze(), false);
            }
            Invisibility.dispel();
            //charging it already took two turns
            hero.spendAndNext(0);
        });
    }

    // --- pulling, throwing, stealing

    private static void chain(Hero hero, Shifted form, Char enemy, Ballistica path) {
        if (Char.hasProp(enemy, Char.Property.IMMOVABLE)) {
            no("immovable");
            return;
        }
        int free = -1;
        for (int cell : path.subPath(1, path.dist)) {
            if (cell != enemy.pos && !Dungeon.level.solid[cell] && Actor.findChar(cell) == null
                    && (!Char.hasProp(enemy, Char.Property.LARGE) || Dungeon.level.openSpace[cell])) {
                free = cell;
                break;
            }
        }
        final int to = free;
        start(hero, form);
        hero.sprite.zap(enemy.pos);
        new Item().throwSound();
        Sample.INSTANCE.play(Assets.Sounds.CHAINS);
        hero.sprite.parent.add(new Chains(hero.sprite.center(), enemy.sprite.center(), Effects.Type.CHAIN, () ->
                AnkiCombat.exchange(hero, enemy, () -> {
                    if (enemy instanceof Mob) ((Mob) enemy).aggro(hero);
                    if (!AnkiCombat.right(true)) {
                        enemy.sprite.showStatus(CharSprite.NEUTRAL, enemy.defenseVerb());
                        done(hero);
                        return;
                    }
                    Buff.prolong(enemy, Cripple.class, 4f);
                    if (to == -1) {
                        //it's right next to her already
                        done(hero);
                        return;
                    }
                    Actor.add(new Pushing(enemy, enemy.pos, to, () -> {
                        enemy.pos = to;
                        Dungeon.level.occupyCell(enemy);
                        Dungeon.observe();
                        GameScene.updateFog();
                    }));
                    done(hero);
                })));
    }

    private static void teleport(Hero hero, Shifted form, Char enemy) {
        if (Char.hasProp(enemy, Char.Property.IMMOVABLE) || Char.hasProp(enemy, Char.Property.BOSS)) {
            no("immovable");
            return;
        }
        //the game is only done with this tap in the next frame
        Game.runOnRenderThread(() -> {
            if (!form.isOn()) return;
            aim(form, Messages.get(Tricks.class, "teleport_where"), cell -> {
                if (!Dungeon.level.heroFOV[cell] || !Dungeon.level.passable[cell] && !Dungeon.level.avoid[cell]
                        || Dungeon.level.solid[cell] || Dungeon.level.pit[cell] || Actor.findChar(cell) != null
                        || Char.hasProp(enemy, Char.Property.LARGE) && !Dungeon.level.openSpace[cell]) {
                    no("no_space");
                    return;
                }
                if (!KitsuneHooks.isTarget(enemy)) return;
                start(hero, form);
                hero.sprite.zap(enemy.pos);
                Sample.INSTANCE.play(Assets.Sounds.ZAP);
                MagicMissile.boltFromChar(hero.sprite.parent, MagicMissile.ELMO, hero.sprite, enemy.pos, () ->
                        AnkiCombat.exchange(hero, enemy, () -> {
                            if (enemy instanceof Mob) ((Mob) enemy).aggro(hero);
                            if (AnkiCombat.right(true)) {
                                ScrollOfTeleportation.appear(enemy, cell);
                                Dungeon.level.occupyCell(enemy);
                            } else {
                                enemy.sprite.showStatus(CharSprite.NEUTRAL, enemy.defenseVerb());
                            }
                            done(hero);
                        }));
            });
        });
    }

    private static void steal(Hero hero, Shifted form, Char enemy) {
        if (!(enemy instanceof Mob) || !KitsuneHooks.isEnemy(enemy) || !Dungeon.level.adjacent(hero.pos, enemy.pos)) {
            no("no_neighbour");
            return;
        }
        final Mob mob = (Mob) enemy;
        if (mob.buff(MasterThievesArmband.StolenTracker.class) != null || hero.lvl > mob.maxLvl + 2
                || mob.lootChance() <= 0) {
            no("nothing_left");
            return;
        }
        start(hero, form);
        hero.sprite.attack(mob.pos, () -> AnkiCombat.exchange(hero, mob, () -> {
            final boolean right = AnkiCombat.right(true);
            mob.aggro(hero);
            if (!right) {
                mob.sprite.showStatus(CharSprite.NEUTRAL, mob.defenseVerb());
                Sample.INSTANCE.play(Assets.Sounds.MISS);
            } else {
                Sample.INSTANCE.play(Assets.Sounds.HIT);
                final Item loot = Random.Float() < 1.5f * mob.lootChance() ? mob.createLoot() : null;
                //either way it has nothing to drop anymore
                Buff.affect(mob, MasterThievesArmband.StolenTracker.class).setItemStolen(true);
                if (loot == null || Challenges.isItemBlocked(loot)) {
                    GLog.i(Messages.get(Tricks.class, "stole_nothing"));
                } else {
                    GLog.p(Messages.get(Tricks.class, "stole", loot.name()));
                    if (loot.doPickUp(hero)) {
                        hero.spend(-loot.pickupDelay());
                    } else {
                        Dungeon.level.drop(loot, hero.pos).sprite.drop();
                    }
                }
                if (form.has(Power.BLIND)) Buff.prolong(mob, Blindness.class, 5f);
            }
            done(hero);
        }));
    }

    private static void leap(Hero hero, Shifted form, Char enemy) {
        if (hero.rooted) {
            no("rooted");
            return;
        }
        if (!KitsuneHooks.isTarget(enemy) || !Dungeon.level.heroFOV[enemy.pos]
                || Dungeon.level.distance(hero.pos, enemy.pos) > LEAP_RANGE
                || !new Ballistica(hero.pos, enemy.pos, Ballistica.STOP_TARGET | Ballistica.STOP_SOLID).path
                        .contains(enemy.pos)) {
            no("no_leap");
            return;
        }
        int best = Dungeon.level.adjacent(hero.pos, enemy.pos) ? hero.pos : -1;
        if (best == -1) {
            for (int i : PathFinder.NEIGHBOURS8) {
                final int cell = enemy.pos + i;
                if (Dungeon.level.insideMap(cell) && Dungeon.level.passable[cell] && Actor.findChar(cell) == null
                        && (best == -1 || Dungeon.level.trueDistance(hero.pos, cell) < Dungeon.level.trueDistance(hero.pos, best))) {
                    best = cell;
                }
            }
        }
        final Ballistica way = best == -1 ? null
                : new Ballistica(hero.pos, best, Ballistica.STOP_TARGET | Ballistica.STOP_SOLID);
        if (best == -1 || best != hero.pos && way.collisionPos != best) {
            no("no_landing");
            return;
        }
        final int to = best;
        start(hero, form);
        final Runnable bite = () -> AnkiCombat.exchange(hero, enemy, () -> {
            if (strike(hero, enemy, 0.5f, HIT, true) && enemy.isAlive()) {
                Buff.affect(enemy, Bleeding.class).set(Math.max(2f, 0.4f * hero.damageRoll()));
            }
            done(hero);
        });
        if (to == hero.pos) {
            hero.sprite.attack(enemy.pos, bite::run);
            return;
        }
        hero.sprite.jump(hero.pos, to, () -> {
            hero.move(to, false);
            Dungeon.level.occupyCell(hero);
            Dungeon.observe();
            GameScene.updateFog();
            hero.sprite.idle();
            bite.run();
        });
    }

    /** What that damage comes from. */
    static class Bite {
    }

    private static final Bite HIT = new Bite();

    // --- webs and gas

    private static void spray(Hero hero, Shifted form, Power trick, int cell) {
        final Ballistica path = new Ballistica(hero.pos, cell, Ballistica.STOP_TARGET | Ballistica.STOP_SOLID);
        final int at = path.collisionPos;
        if (!Dungeon.level.heroFOV[cell] || at == hero.pos || Dungeon.level.solid[at]) {
            no("no_space");
            return;
        }
        final Char enemy = Actor.findChar(at);
        start(hero, form);
        hero.sprite.zap(at);
        Sample.INSTANCE.play(trick == Power.WEB ? Assets.Sounds.MISS : Assets.Sounds.GAS);
        final int missile = trick == Power.WEB ? MagicMissile.MAGIC_MISSILE
                : trick == Power.GAS ? MagicMissile.SPECK + Speck.TOXIC : MagicMissile.CORROSION;
        MagicMissile.boltFromChar(hero.sprite.parent, missile, hero.sprite, at, () -> {
            final Runnable land = () -> {
                final boolean right = !KitsuneHooks.isTarget(enemy) || AnkiCombat.right(true);
                if (enemy instanceof Mob && KitsuneHooks.isEnemy(enemy)) ((Mob) enemy).aggro(hero);
                if (trick == Power.WEB) {
                    web(at, right);
                } else {
                    gas(hero, path, trick, right);
                }
                done(hero);
            };
            if (KitsuneHooks.isTarget(enemy)) {
                AnkiCombat.exchange(hero, enemy, land);
            } else {
                land.run();
            }
        });
    }

    private static void web(int center, boolean right) {
        for (int i : PathFinder.NEIGHBOURS9) {
            final int cell = center + i;
            //with a wrong answer it's smaller
            if (!right && i != 0 && Dungeon.level.trueDistance(center, cell) > 1) continue;
            if (!Dungeon.level.insideMap(cell) || Dungeon.level.solid[cell] || Dungeon.level.pit[cell]) continue;
            final Char ch = Actor.findChar(cell);
            if (ch != null && !ch.isImmune(Web.class) && ch != Dungeon.hero) {
                Web.affectChar(ch);
            } else {
                GameScene.add(Blob.seed(cell, 20, Web.class));
            }
        }
    }

    private static void gas(Hero hero, Ballistica path, Power trick, boolean right) {
        final float times = right ? 1f : 0.5f;
        if (trick == Power.GAS) {
            for (int cell : path.subPath(1, path.dist)) {
                GameScene.add(Blob.seed(cell, Math.round(20 * times), ToxicGas.class));
            }
            GameScene.add(Blob.seed(path.collisionPos, Math.round(100 * times), ToxicGas.class));
        } else {
            final int strength = 2 + Dungeon.scalingDepth() / 5;
            for (int i : PathFinder.NEIGHBOURS9) {
                final int cell = path.collisionPos + i;
                if (Dungeon.level.solid[cell]) continue;
                CorrosiveGas gas = Blob.seed(cell, Math.round((i == 0 ? 15 : 5) * times), CorrosiveGas.class);
                GameScene.add(gas.setStrength(strength));
            }
        }
    }

    // --- friends

    private static void summon(Hero hero, Shifted form, Power trick) {
        if (KitsuneHooks.visibleEnemies().isEmpty()) {
            no("nobody");
            return;
        }
        final boolean flies = trick == Power.WRAITH || trick == Power.BEE;
        final ArrayList<Integer> cells = Nearby.free(hero.pos, cell -> Dungeon.level.passable[cell]
                || flies && Dungeon.level.avoid[cell] && !Dungeon.level.solid[cell]);
        if (cells.isEmpty()) {
            no("no_space");
            return;
        }
        start(hero, form);
        Friend.call(hero, trick, Random.element(cells));
        hero.sprite.operate(hero.pos);
        hero.spendAndNext(Actor.TICK);
    }
}
