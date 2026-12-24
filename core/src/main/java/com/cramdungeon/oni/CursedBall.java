package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfSharpshooting;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.CellSelector;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * The Oni's ball. Throwing it takes no turn, and whoever it hits gets the curse she
 * picked. It stays in her bag all the time; where it is right now is up to {@link BallBuff}.
 */
public class CursedBall extends Item {

    public static final String AC_THROW_BALL = "THROW_BALL";
    public static final String AC_SWITCH = "SWITCH";

    public static final int SLOTS = 3;

    private static final ItemSprite.Glowing SURE = new ItemSprite.Glowing(0xFFCC33, 0.6f);

    private final ArrayList<BallCurse> curses = new ArrayList<>();
    private int current;

    {
        image = ItemSpriteSheet.CURSED_BALL;

        defaultAction = AC_THROW_BALL;
        usesTargeting = true;

        unique = true;
        bones = false;

        levelKnown = cursedKnown = true;
    }

    /** Only Fire to start with. */
    public static CursedBall forNewHero() {
        CursedBall ball = new CursedBall();
        ball.curses.add(BallCurse.FIRE);
        return ball;
    }

    /** The one in the vault's mirror looks just like hers, but it's another one, with other curses. */
    public static CursedBall fromMirror() {
        CursedBall ball = new CursedBall();
        ArrayList<BallCurse> all = new ArrayList<>(Arrays.asList(BallCurse.values()));
        while (!ball.full()) {
            ball.curses.add(all.remove(Random.Int(all.size())));
        }
        return ball;
    }

    public List<BallCurse> curses() {
        return Collections.unmodifiableList(curses);
    }

    public BallCurse current() {
        return curses.get(current);
    }

    public boolean knows(BallCurse curse) {
        return curses.contains(curse);
    }

    public boolean full() {
        return curses.size() >= SLOTS;
    }

    /** The next one that's in the ball, counting from the current one. */
    public void next() {
        current = (current + 1) % curses.size();
        updateQuickslot();
    }

    public void select(BallCurse curse) {
        if (curses.contains(curse)) current = curses.indexOf(curse);
        updateQuickslot();
    }

    /** Learns a curse, in place of {@code forget} if that isn't null. */
    public void learn(BallCurse curse, BallCurse forget) {
        if (forget != null) {
            curses.set(curses.indexOf(forget), curse);
        } else {
            curses.add(curse);
        }
        updateQuickslot();
    }

    @Override
    public ArrayList<String> actions(Hero hero) {
        //it always finds its way back to her, so she can't leave it anywhere
        ArrayList<String> actions = new ArrayList<>();
        actions.add(AC_THROW_BALL);
        if (curses.size() > 1) actions.add(AC_SWITCH);
        return actions;
    }

    @Override
    public void execute(Hero hero, String action) {
        super.execute(hero, action);

        if (action.equals(AC_THROW_BALL)) {
            BallBuff buff = BallBuff.of(hero);
            if (buff == null) {
                return;
            }
            if (buff.away()) {
                usesTargeting = false;
                GLog.w(buff.whereabouts());
                buff.lookAt();
            } else if (buff.thrown()) {
                usesTargeting = false;
                GLog.w(Messages.get(this, "once"));
            } else {
                usesTargeting = true;
                curUser = hero;
                curItem = this;
                GameScene.selectCell(thrower);
            }

        } else if (action.equals(AC_SWITCH)) {
            next();
            Sample.INSTANCE.play(Assets.Sounds.CLICK);
            GLog.i(Messages.get(this, "switched", current().title()));
        }
    }

    @Override
    public int targetingPos(Hero user, int dst) {
        return new Thrown(this).targetingPos(user, dst);
    }

    private final CellSelector.Listener thrower = new CellSelector.Listener() {
        @Override
        public void onSelect(Integer cell) {
            if (cell != null && cell != curUser.pos) {
                new Thrown(CursedBall.this).cast(curUser, cell);
            }
        }

        @Override
        public String prompt() {
            return Messages.get(CursedBall.class, "prompt", current().title());
        }
    };

    private boolean away() {
        BallBuff buff = BallBuff.of(Dungeon.hero);
        return buff != null && buff.away();
    }

    @Override
    public int image() {
        return away() ? ItemSpriteSheet.CURSED_BALL_AWAY : image;
    }

    @Override
    public ItemSprite.Glowing glowing() {
        BallBuff buff = BallBuff.of(Dungeon.hero);
        return buff != null && buff.sure() ? SURE : null;
    }

    @Override
    public String status() {
        BallBuff buff = BallBuff.of(Dungeon.hero);
        return buff != null && buff.away() ? Integer.toString(buff.turnsLeft()) : null;
    }

    @Override
    public String desc() {
        StringBuilder text = new StringBuilder(super.desc());
        text.append("\n\n").append(Messages.get(this, "stats", min(), max()));

        BallBuff buff = BallBuff.of(Dungeon.hero);
        if (buff != null && buff.away()) {
            text.append("\n\n").append(buff.whereabouts());
        } else if (buff != null && buff.sure()) {
            text.append("\n\n").append(Messages.get(this, "sure"));
        }

        text.append("\n\n").append(Messages.get(this, "curses"));
        for (BallCurse curse : curses) {
            text.append("\n\n").append(curse == current() ? "_>_ " : "").append("_").append(curse.title()).append(":_ ")
                    .append(curse.desc()).append(" ").append(Messages.get(this, "on_her", curse.onHer()));
        }
        return text.toString();
    }

    public static int min() {
        return Dungeon.hero == null ? 1 :
                1 + Dungeon.hero.lvl / 5 + RingOfSharpshooting.levelDamageBonus(Dungeon.hero);
    }

    public static int max() {
        return Dungeon.hero == null ? 3 :
                3 + 3 * Dungeon.hero.lvl / 4 + 2 * RingOfSharpshooting.levelDamageBonus(Dungeon.hero);
    }

    //grows with her instead of being upgraded, like the spirit bow

    @Override
    public boolean isUpgradable() {
        return false;
    }

    @Override
    public boolean isIdentified() {
        return true;
    }

    @Override
    public int level() {
        return Dungeon.hero == null ? 0 : Dungeon.hero.lvl / 5;
    }

    @Override
    public int buffedLvl() {
        return level();
    }

    private static final String CURSES = "curses";
    private static final String CURRENT = "current";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(CURSES, BallCurse.names(curses));
        bundle.put(CURRENT, current);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        curses.clear();
        curses.addAll(BallCurse.fromNames(bundle.getStringArray(CURSES)));
        if (curses.isEmpty()) curses.add(BallCurse.FIRE);
        current = Math.min(bundle.getInt(CURRENT), curses.size() - 1);
    }

    /** The ball on the floor, for the loot button and for looking at it there. */
    public static class Lying extends Item {

        final CursedBall ball;

        Lying(CursedBall ball) {
            this.ball = ball;
            image = ball.image;
        }

        @Override
        public String name() {
            return ball.name();
        }

        @Override
        public String info() {
            return ball.info();
        }

        @Override
        public String desc() {
            return ball.desc();
        }

        @Override
        public boolean isIdentified() {
            return true;
        }

        @Override
        public boolean isUpgradable() {
            return false;
        }
    }

    /** The ball in the air. A thrown weapon, so it asks a card and hits like one. */
    public static class Thrown extends MissileWeapon {

        /** Can't miss. */
        boolean sure;
        /** Extra damage from a talent. */
        int bonus;
        /** Does no damage at all: Polarized with a wrong answer. */
        boolean dud;

        {
            image = ItemSpriteSheet.CURSED_BALL;
            hitSound = Assets.Sounds.HIT;

            setID = 0;
        }

        //needed to restore it from a save, it never really is in one
        public Thrown() {
        }

        Thrown(CursedBall ball) {
            this.ball = ball;
            BallBuff buff = BallBuff.of(Dungeon.hero);
            sure = buff != null && buff.sure();
        }

        private CursedBall ball;

        @Override
        public ArrayList<String> actions(Hero hero) {
            return new ArrayList<>();
        }

        @Override
        public String defaultAction() {
            return null;
        }

        @Override
        public int defaultQuantity() {
            return 1;
        }

        @Override
        public ItemSprite.Glowing glowing() {
            return sure ? SURE : null;
        }

        @Override
        public int min(int lvl) {
            return CursedBall.min();
        }

        @Override
        public int max(int lvl) {
            return CursedBall.max();
        }

        @Override
        public int damageRoll(Char owner) {
            return dud ? 0 : Random.NormalIntRange(CursedBall.min(), CursedBall.max()) + bonus;
        }

        @Override
        public boolean hasEnchant(Class<? extends Enchantment> type, Char owner) {
            return false;
        }

        @Override
        public int proc(Char attacker, Char defender, int damage) {
            return dud ? 0 : damage;
        }

        @Override
        public float accuracyFactor(Char owner, Char target) {
            if (sure) {
                return Float.POSITIVE_INFINITY;
            }
            //thrown weapons are half as accurate up close, but this is a ball
            return Dungeon.level.adjacent(owner.pos, target.pos) ? 2f : 1f;
        }

        @Override
        public int STRReq(int lvl) {
            return 10;
        }

        @Override
        public float castDelay(Char user, int cell) {
            return 0;
        }

        @Override
        protected void onThrow(int cell) {
            BallBuff buff = BallBuff.of(curUser);
            if (buff != null && ball != null) {
                buff.arrive(ball, this, cell);
            }
        }

        @Override
        public void throwSound() {
            Sample.INSTANCE.play(Assets.Sounds.MISS, 0.7f, 0.8f, 1.1f);
        }

        @Override
        public Item split(int amount) {
            return null;
        }
    }
}
