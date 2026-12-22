package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Piranha;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.Image;
import com.watabou.noosa.particles.Emitter;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;

/**
 * A mob does something else with its turns than fighting. Unlike {@link Stopped} it can
 * still dodge, and hitting it doesn't bring it back to its senses.
 */
public abstract class Distracted extends Buff {

    protected int turns;

    {
        type = buffType.NEGATIVE;
        announced = true;
    }

    static void distract(Char ch, Class<? extends Distracted> how, int turns) {
        if (turns <= 0 || !BallCurse.there(ch) || !works(ch)) return;
        Distracted distracted = Buff.affect(ch, how);
        if (distracted.target != null) distracted.turns = Math.max(distracted.turns, turns);
    }

    static boolean works(Char ch) {
        return ch.alignment == Char.Alignment.ENEMY && !Char.hasProp(ch, Char.Property.IMMOVABLE);
    }

    /** {@code mob} spends one of its turns on this. */
    void turn(Mob mob) {
        mob.lookAround();
        move(mob);
        turns--;
        if (turns <= 0 && mob.isAlive()) detach();
        mob.useTurn();
    }

    abstract void move(Mob mob);

    @Override
    public boolean act() {
        //counts the turns of whoever has it, not its own
        spend(TICK);
        return true;
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(turns);
    }

    @Override
    public String desc() {
        return Messages.get(this, "desc", turns);
    }

    private static final String TURNS = "turns";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(TURNS, turns);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        turns = bundle.getInt(TURNS);
    }

    /** You're out!: walks away from her. */
    public static class WalkedOff extends Distracted {
        @Override
        void move(Mob mob) {
            mob.walk(Dungeon.hero.pos, false);
        }

        @Override
        public int icon() {
            return BuffIndicator.TERROR;
        }

        @Override
        public void tintIcon(Image icon) {
            icon.hardlight(0.5f, 0.8f, 1f);
        }
    }

    /** Kagome Kagome: dances around her. */
    public static class Dancing extends Distracted {

        private Emitter notes;

        @Override
        void move(Mob mob) {
            final Hero hero = Dungeon.hero;
            if (!Dungeon.level.adjacent(mob.pos, hero.pos)) {
                mob.walk(hero.pos, true);
            } else {
                //one step around her, to a tile that's next to both of them
                ArrayList<Integer> steps = new ArrayList<>();
                for (int i : PathFinder.NEIGHBOURS8) {
                    int cell = mob.pos + i;
                    if (Dungeon.level.adjacent(cell, hero.pos) && mob.canStand(cell)
                            && (Dungeon.level.water[cell] || !(mob instanceof Piranha))) {
                        steps.add(cell);
                    }
                }
                Integer step = Random.element(steps);
                if (step != null) mob.walk(step, true);
            }

            if (mob.isAlive() && Random.Float() < 0.1f * hero.pointsInTalent(Talent.CLUMSY)) {
                mob.sprite.showStatus(CharSprite.WARNING, Messages.get(this, "trips"));
                float damage = 0.7f * BallCurse.hit();
                mob.damage(Random.NormalIntRange(Math.round(0.75f * damage), Math.round(1.25f * damage)), BallCurse.HARM);
            }
        }

        @Override
        public int icon() {
            return BuffIndicator.DANCING;
        }

        @Override
        public void fx(boolean on) {
            if (notes != null) {
                notes.on = false;
                notes = null;
            }
            if (on) {
                notes = target.sprite.emitter();
                notes.pour(Speck.factory(Speck.NOTE), 0.6f);
            }
        }
    }
}
