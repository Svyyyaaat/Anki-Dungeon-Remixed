package com.cramdungeon.oni;

import com.cramdungeon.AnkiCheck;
import com.cramdungeon.AnkiCombat;
import com.cramdungeon.CheckKind;
import com.cramdungeon.CheckResult;
import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Blindness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.effects.FloatingText;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.mechanics.Ballistica;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MissileSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.ActionIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.noosa.BitmapText;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Visual;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;
import com.watabou.utils.PathFinder;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.TreeSet;

/**
 * Everything around the Oni's ball: where it is, what happens when it arrives somewhere,
 * who is tagged. Always on her. Also her side button, which switches the curse.
 */
public class BallBuff extends Buff implements ActionIndicator.Action {

    /** Turns until the ball comes back by itself, and if she left the floor. */
    public static final int WAIT = 50;
    public static final int WAIT_ABROAD = 100;

    /** How far curses jump. */
    private static final int JUMP = 4;
    /** How far the tagged enemy can be for what she wears to reach it. */
    private static final int REACH = 8;
    /** Right answers until something she wears goes off, for the Keeper. */
    public static final int ANSWERS = 5;
    /** Most right answers in a row that count for Smug. */
    public static final int STREAK = 5;

    /** How often it asks a card when she picks it up, and how often it curses her if there are no cards. */
    static final float ASKS = 0.5f;
    static final float CURSES_HER = 0.1f;

    private static final int IN_HAND = -1;
    /** It fell into a hole. */
    private static final int LOST = -2;

    {
        revivePersists = true;
    }

    private int pos = IN_HAND;
    private int depth;
    private int branch;
    private int wait;
    private int fullWait;
    /** She left the floor while it was lying there. */
    private boolean abroad;
    /** It hit someone, so it does things while it's lying there and when she gets it back. */
    private boolean live;
    /** The next throw can't miss. */
    private boolean sure;
    /** It was thrown this turn. */
    private boolean thrown;
    /** How many set it off by stepping next to it since the last throw. */
    private int steps;
    /** Ids of everyone the last throw cursed so far. Nobody gets cursed twice by the same throw. */
    private final HashSet<Integer> cursed = new HashSet<>();
    /** She hasn't hit the tagged enemy since the last throw. */
    private boolean kick;
    /** Id of the last enemy it hit. */
    private int tagged;
    /** The curses of the last throw, they may jump when the tagged enemy dies. */
    private final ArrayList<BallCurse> last = new ArrayList<>();
    /** The curse she picked for the last throw. It's the one that gets her if she picks the ball up badly. */
    private BallCurse thrownWith;
    /** Keeper: right answers since something went off, and what's next. */
    private int answers;
    private boolean armorIsNext;
    /** Right answers in a row. */
    private int streak;

    /** Curses are going off, so what happens because of them must not set off more. */
    private boolean busy;
    private BallSprite sprite;
    /** What the loot button shows. */
    private CursedBall.Lying lying;

    public static BallBuff of(Char ch) {
        return ch == null ? null : ch.buff(BallBuff.class);
    }

    private Hero hero() {
        return (Hero) target;
    }

    private CursedBall ball() {
        return hero().belongings.getItem(CursedBall.class);
    }

    public boolean away() {
        return pos != IN_HAND;
    }

    public boolean sure() {
        return sure;
    }

    public boolean thrown() {
        return thrown;
    }

    public int turnsLeft() {
        return Math.max(1, wait);
    }

    private boolean here() {
        return pos >= 0 && depth == Dungeon.depth && branch == Dungeon.branch;
    }

    /** Tengu rebuilds the floor in the middle of the fight. */
    private boolean walledIn() {
        return here() && !Dungeon.level.passable[pos] && !Dungeon.level.avoid[pos];
    }

    public String whereabouts() {
        return Messages.get(this, here() ? "here" : pos == LOST ? "lost" : "elsewhere", turnsLeft());
    }

    public void lookAt() {
        if (here() && sprite != null) {
            Camera.main.panTo(sprite.center(), 5f);
        }
    }

    /** The tagged enemy, if it's alive, on this floor and still an enemy. */
    public Char tagged() {
        if (tagged == 0) return null;
        Actor actor = Actor.findById(tagged);
        return actor instanceof Char && BallCurse.canHit((Char) actor) ? (Char) actor : null;
    }

    /** Whether it's the tagged one, also if it just died. */
    boolean isTagged(Char ch) {
        return tagged != 0 && ch.id() == tagged;
    }

    private void tag(Char enemy) {
        Char before = tagged();
        if (before == enemy && enemy.buff(Tagged.class) != null) return;
        if (before != null) Buff.detach(before, Tagged.class);
        if (enemy.isAlive()) {
            tagged = enemy.id();
            if (BallCurse.there(enemy)) Buff.affect(enemy, Tagged.class);
        } else {
            tagged = 0;
        }
    }

    // --- throwing

    /** The ball arrives at {@code cell}, after the card. */
    void arrive(CursedBall ball, CursedBall.Thrown missile, int cell) {
        final Hero hero = hero();
        thrown = true;
        sure = false;
        live = false;
        kick = false;
        steps = 0;
        cursed.clear();
        abroad = false;
        depth = Dungeon.depth;
        branch = Dungeon.branch;
        fullWait = wait = wait(hero);
        thrownWith = ball.current();

        final Char enemy = Actor.findChar(cell);
        if (!BallCurse.canHit(enemy)) {
            //thrown at a wall right in front of her it just stays in her hand
            land(cell, enemy == null || enemy == hero);
            refresh();
            return;
        }

        final boolean right = AnkiCombat.right(true);
        final ArrayList<BallCurse> curses = new ArrayList<>();
        if (ball.current().works(enemy)) {
            curses.add(ball.current());
        }
        if (hero.subClass == HeroSubClass.SPREADER) {
            BallCurse other = other(ball, enemy);
            if (other != null) curses.add(other);
        }
        missile.dud = !right && ball.current() == BallCurse.POLARIZED && curses.contains(BallCurse.POLARIZED);
        ThrowBonus.ComfortFood comfort = hero.buff(ThrowBonus.ComfortFood.class);
        if (comfort != null) missile.bonus = 1 + hero.pointsInTalent(Talent.COMFORT_FOOD);

        busy = true;
        try {
            boolean hit = hero.shoot(enemy, missile);
            land(cell, false);

            if (hit) {
                live = true;
                kick = true;
                cursed.add(enemy.id());
                last.clear();
                last.addAll(curses);
                if (comfort != null) comfort.used();
                ThrowBonus.Misread misread = hero.buff(ThrowBonus.Misread.class);
                if (misread != null && BallCurse.there(enemy) && !BallCurse.immune(enemy)) {
                    misread.used();
                    BallCurse extra = any(enemy, curses);
                    if (extra != null) curses.add(extra);
                }

                tag(enemy);
                if (curses.isEmpty() && BallCurse.there(enemy) && !BallCurse.immune(enemy)) {
                    enemy.sprite.showStatus(CharSprite.NEUTRAL, Messages.get(this, "again"));
                }
                setOff(enemy, cell, hero.pos, curses, right, false, 1f);
                jump(cell, last);
            }
        } finally {
            busy = false;
        }
        refresh();
    }

    static int wait(Hero hero) {
        switch (hero.pointsInTalent(Talent.CLINGY)) {
            case 0:
                return WAIT;
            case 1:
                return 30;
            default:
                return 15;
        }
    }

    /** A second curse from the ball for the Spreader, one that still works if there is one. */
    private BallCurse other(CursedBall ball, Char enemy) {
        ArrayList<BallCurse> others = new ArrayList<>();
        for (BallCurse curse : ball.curses()) {
            if (curse != ball.current() && curse.works(enemy)) others.add(curse);
        }
        return Random.element(others);
    }

    /** Any of all the curses there are. */
    private static BallCurse any(Char enemy, Collection<BallCurse> without) {
        ArrayList<BallCurse> all = new ArrayList<>();
        for (BallCurse curse : BallCurse.values()) {
            if (!without.contains(curse) && curse.works(enemy)) all.add(curse);
        }
        return Random.element(all);
    }

    /** The picked curse, or the next one in the ball that does something to {@code enemy}. */
    private BallCurse next(CursedBall ball, Char enemy) {
        List<BallCurse> all = ball.curses();
        int first = all.indexOf(ball.current());
        for (int i = 0; i < all.size(); i++) {
            BallCurse curse = all.get((first + i) % all.size());
            if (curse.works(enemy)) return curse;
        }
        return null;
    }

    /** Several curses go off on an enemy at once. Those it had lately do nothing. */
    void setOff(Char enemy, int at, int from, Collection<BallCurse> curses, boolean right, boolean remote, float power) {
        if (BallCurse.immune(enemy)) {
            if (BallCurse.there(enemy)) enemy.sprite.showStatus(CharSprite.NEUTRAL, Messages.get(Char.class, "immune"));
            return;
        }
        final Hero hero = hero();
        final BallCurse.Strike strike = new BallCurse.Strike(hero, enemy, at, from, right, remote,
                power * Keeper.arcana(enemy));
        AnkiCombat.flat(() -> {
            for (BallCurse curse : new TreeSet<>(curses)) {
                if (!hero.isAlive()) return;
                if (BallCurse.there(enemy)) {
                    if (CurseMarks.left(enemy, curse) > 0) continue;
                    CurseMarks.mark(enemy, curse, CurseMarks.TURNS / Keeper.energy(enemy));
                    enemy.sprite.showStatus(CharSprite.WARNING, curse.title());
                }
                curse.strike(strike);
            }
        });
    }

    // --- what the armor abilities do with the ball

    /** She takes the ball back, wherever it is. */
    void fetch() {
        if (!away()) return;
        live = false;
        back(false);
    }

    /** The curse the next bounce tries first, counting through those in the ball. */
    private int turn;

    void startGame() {
        CursedBall ball = ball();
        turn = ball == null ? 0 : ball.curses().indexOf(ball.current());
    }

    /** Dodgeball: the ball hits someone on its way, with the next curse it has. */
    void bounce(Char enemy, float times, boolean right) {
        final Hero hero = hero();
        final CursedBall ball = ball();
        if (ball == null || !hero.isAlive()) return;

        final ArrayList<BallCurse> curses = new ArrayList<>();
        final int most = hero.subClass == HeroSubClass.SPREADER ? 2 : 1;
        final int size = ball.curses().size();
        final int first = turn;
        for (int i = 0; i < size && curses.size() < most; i++) {
            BallCurse curse = ball.curses().get((first + i) % size);
            if (curse.works(enemy)) {
                curses.add(curse);
                turn = (first + i + 1) % size;
            }
        }

        final int at = enemy.pos;
        busy = true;
        try {
            if (right || !curses.contains(BallCurse.POLARIZED)) {
                float damage = Random.NormalIntRange(CursedBall.min(), CursedBall.max()) * times
                        * OniHooks.strength(hero, enemy, true);
                int armor = Math.round(enemy.drRoll() * OniHooks.armor(enemy));
                enemy.damage(Math.max(0, OniHooks.streak(hero, BallCurse.round(damage)) - armor), hero);
            }
            last.clear();
            last.addAll(curses);
            cursed.clear();
            cursed.add(enemy.id());
            tag(enemy);
            setOff(enemy, at, hero.pos, curses, right, true, 1f);
        } finally {
            busy = false;
        }
        refresh();
    }

    /** Kagome Kagome: she guessed who's behind her. */
    void guessed(Char enemy) {
        final CursedBall ball = ball();
        BallCurse curse = ball == null ? null : next(ball, enemy);
        if (curse == null) return;
        busy = true;
        try {
            tag(enemy);
            setOff(enemy, enemy.pos, hero().pos, Collections.singletonList(curse), true, true, 1f);
        } finally {
            busy = false;
        }
        refresh();
    }

    // --- Spreader

    static float jumpChance(Hero hero) {
        if (hero.subClass != HeroSubClass.SPREADER) return 0;
        return new float[]{0.5f, 0.6f, 0.75f, 0.9f}[hero.pointsInTalent(Talent.HOT_POTATO)];
    }

    /** Curses may jump from one enemy to the next, to those the last throw didn't curse yet. */
    private void jump(int from, Collection<BallCurse> curses) {
        final Hero hero = hero();
        final float chance = jumpChance(hero);
        while (hero.isAlive() && !curses.isEmpty() && Random.Float() < chance) {
            Char next = nearest(from, JUMP, cursed);
            if (next == null) break;
            cursed.add(next.id());

            if (Dungeon.level.heroFOV[from] || Dungeon.level.heroFOV[next.pos]) {
                ((MissileSprite) hero.sprite.parent.recycle(MissileSprite.class))
                        .reset(from, next.sprite, new CursedBall.Thrown(), null);
            }

            tag(next);
            int at = next.pos;
            setOff(next, at, from, curses, true, true, 1f);
            from = at;
        }
    }

    /** The closest enemy a curse can jump to and do something, but none of those with an id in {@code without}. */
    static Char nearest(int from, int range, Collection<Integer> without) {
        Char nearest = null;
        for (Mob mob : Dungeon.level.mobs) {
            int distance = Dungeon.level.distance(from, mob.pos);
            if (distance <= range && !without.contains(mob.id()) && BallCurse.canFind(mob) && !BallCurse.immune(mob)
                    && (nearest == null || distance < Dungeon.level.distance(from, nearest.pos))
                    && reaches(from, mob.pos)) {
                nearest = mob;
            }
        }
        return nearest;
    }

    static boolean reaches(int from, int to) {
        return from == to || new Ballistica(from, to, Ballistica.STOP_TARGET | Ballistica.STOP_SOLID).collisionPos == to;
    }

    /** Something died. */
    void died(Mob mob) {
        if (mob.id() != tagged) return;
        tagged = 0;
        if (!busy && jumpChance(hero()) > 0) {
            final int from = mob.pos;
            OniHooks.later(() -> {
                busy = true;
                try {
                    jump(from, last);
                } finally {
                    busy = false;
                }
                refresh();
            });
        }
    }

    // --- lying around

    /** @param on it may lie on the tile it arrived at, not only next to it */
    private void land(int cell, boolean on) {
        if (on && cell == target.pos) {
            pos = IN_HAND;
            return;
        }
        final int before = cell;
        if (!on || Dungeon.level.pit[cell] || !Dungeon.level.passable[cell] && !Dungeon.level.avoid[cell]) {
            Integer free = Random.element(landing(cell));
            if (free != null) {
                cell = free;
            } else if (Dungeon.level.pit[cell]) {
                pos = LOST;
                hide();
                return;
            }
        }
        pos = cell;
        if (sprite == null || sprite.parent == null) {
            sprite = new BallSprite();
            GameScene.addToFloor(sprite);
        }
        if (before != cell) {
            sprite.hop(before, cell);
        } else {
            sprite.lie(cell);
        }
        if (on && before == cell) {
            Dungeon.level.pressCell(cell);
        }
    }

    /** Where the ball can roll from {@code cell}, the good spots if there are any. */
    private ArrayList<Integer> landing(int cell) {
        ArrayList<Integer> good = new ArrayList<>();
        ArrayList<Integer> any = new ArrayList<>();
        for (int i : PathFinder.NEIGHBOURS8) {
            int p = cell + i;
            if (!Dungeon.level.insideMap(p) || !Dungeon.level.passable[p] || Dungeon.level.pit[p]
                    || p == pos || Actor.findChar(p) != null) {
                continue;
            }
            any.add(p);
            int terrain = Dungeon.level.map[p];
            if (terrain != Terrain.DOOR && terrain != Terrain.OPEN_DOOR
                    && terrain != Terrain.HIGH_GRASS && terrain != Terrain.FURROWED_GRASS
                    && terrain != Terrain.ENTRANCE && terrain != Terrain.EXIT
                    && Dungeon.level.plants.get(p) == null && Dungeon.level.heaps.get(p) == null) {
                good.add(p);
            }
        }
        return good.isEmpty() ? any : good;
    }

    private void hide() {
        if (sprite != null) {
            sprite.killAndErase();
            sprite = null;
        }
    }

    /** The ball if it's lying at {@code cell} of this floor, else null. */
    CursedBall.Lying at(int cell) {
        if (!here() || pos != cell) return null;
        CursedBall ball = ball();
        if (ball != null && (lying == null || lying.ball != ball)) lying = new CursedBall.Lying(ball);
        return lying;
    }

    /**
     * She picks it up from where she's standing. Like with any item that takes a turn, but
     * sometimes the ball asks a card first, and if she gets that wrong it curses her.
     *
     * @return false if it isn't there
     */
    boolean pickUp() {
        final Hero hero = hero();
        if (!here() || pos != hero.pos) return false;
        if (Random.Float() >= ASKS) {
            take(true);
        } else {
            //if the app gets closed before she answers, it's still lying there
            AnkiCheck.request(CheckKind.BALL, result -> take(safe(result)));
        }
        return true;
    }

    /** Whether the ball leaves her alone, once it wanted to ask something. */
    static boolean safe(CheckResult result) {
        if (result == CheckResult.NEW_CARD) return true;
        //it already didn't want to in the other half of the cases
        return result.skipped ? Random.Float() >= CURSES_HER / ASKS : result.correct;
    }

    private void take(boolean right) {
        final Hero hero = hero();
        final CursedBall ball = ball();
        try {
            if (ball != null) GameScene.pickUp(at(hero.pos), hero.pos);
            back(true);
            if (!right) {
                busy = true;
                AnkiCombat.flat(() -> Backfire.goOff(thrownWith == null ? BallCurse.FIRE : thrownWith, hero));
                //Wayward: then the next throw can miss after all
                if (hero.buff(Astray.class) != null) sure = false;
            }
        } finally {
            busy = false;
            hero.spendAndNext(ball == null ? TICK : ball.pickupDelay());
        }
    }

    /** She has it again, because she picked it up or because it came back by itself. */
    private void back(boolean pickedUp) {
        final Hero hero = hero();
        final boolean shown = here() && sprite != null && sprite.visible;
        if (!pickedUp && shown) {
            ((MissileSprite) hero.sprite.parent.recycle(MissileSprite.class))
                    .reset(pos, hero.sprite, new CursedBall.Thrown(), null);
        }
        pos = IN_HAND;
        abroad = false;
        hide();
        Sample.INSTANCE.play(Assets.Sounds.ITEM, 1f, 1.2f);

        if (live) {
            live = false;
            if (pickedUp) {
                sure = true;
                if (hero.hasTalent(Talent.HIDE_AND_SEEK)) {
                    Buff.prolong(hero, Invisibility.class, hero.pointsInTalent(Talent.HIDE_AND_SEEK));
                    Sample.INSTANCE.play(Assets.Sounds.MELD);
                }
            }
            if (hero.hasTalent(Talent.CATCH)) {
                int shield = 1 + hero.pointsInTalent(Talent.CATCH);
                Buff.affect(hero, Barrier.class).setShield(shield);
                hero.sprite.showStatusWithIcon(CharSprite.POSITIVE, Integer.toString(shield),
                        FloatingText.SHIELDING);
            }
        }
        refresh();
    }

    /**
     * Everything she carries was taken away or given back, the ball too. The one that's still
     * lying somewhere isn't the one she has now.
     */
    void packed() {
        pos = IN_HAND;
        wait = 0;
        abroad = live = sure = thrown = kick = false;
        hide();
    }

    /** Quick bite: half the wait, or none. */
    void hurry(boolean atOnce) {
        if (!away()) return;
        wait = atOnce ? 0 : (wait + 1) / 2;
        if (wait <= 0) back(false);
        refresh();
    }

    /** An enemy moved. */
    void walked(Char ch) {
        if (busy || !setsOff(ch) || Dungeon.level.distance(ch.pos, pos) > 1) return;
        //once it's done moving
        OniHooks.later(() -> {
            if (!BallCurse.there(ch) || !setsOff(ch)) return;
            final CursedBall ball = ball();
            final ArrayList<BallCurse> curses = new ArrayList<>();
            curses.add(ball.current());
            if (hero().subClass == HeroSubClass.SPREADER) {
                BallCurse other = other(ball, ch);
                if (other != null) curses.add(other);
            }
            steps++;
            cursed.add(ch.id());
            busy = true;
            try {
                tag(ch);
                final int at = ch.pos;
                setOff(ch, at, pos, curses, true, true, 1f);
                jump(at, curses);
            } finally {
                busy = false;
            }
            refresh();
        });
    }

    /** Watch your step: whether {@code ch} sets off the picked curse if it's next to the lying ball. */
    private boolean setsOff(Char ch) {
        final CursedBall ball = ball();
        return ball != null && live && here() && steps < mostSteps(hero())
                && BallCurse.canHit(ch) && !cursed.contains(ch.id())
                && ball.current().works(ch);
    }

    /** How many enemies can set off the lying ball after each throw. */
    static int mostSteps(Hero hero) {
        final int points = hero.pointsInTalent(Talent.WATCH_YOUR_STEP);
        return points > 1 && hero.subClass == HeroSubClass.SPREADER ? Integer.MAX_VALUE : points;
    }

    /** Wanna play?: whether {@code mob} spends its turn on the ball. */
    boolean distracts(Mob mob) {
        final int points = hero().pointsInTalent(Talent.WANNA_PLAY);
        if (points == 0 || !live || !here() || mob.state != mob.HUNTING || !BallCurse.canHit(mob)
                || Dungeon.level.distance(mob.pos, pos) > 1 || mob.buff(Blindness.class) != null
                || Stopped.unstoppable(mob)) {
            return false;
        }
        float chance = 0.15f * points;
        if (Char.hasProp(mob, Char.Property.BOSS)) chance /= 2f;
        if (Random.Float() >= chance) return false;

        final int before = pos;
        Integer cell = Random.element(landing(mob.pos));
        if (cell != null) {
            pos = cell;
            if (sprite != null) sprite.hop(before, cell);
        }
        if (mob.sprite != null && mob.sprite.visible) {
            mob.sprite.turnTo(mob.pos, pos);
            mob.sprite.showStatus(CharSprite.NEUTRAL, Messages.get(this, "plays"));
            Sample.INSTANCE.play(Assets.Sounds.MISS, 0.6f, 0.7f);
        }
        return true;
    }

    // --- everything else that watches her fight

    /** Kick them while they're down: extra damage for a hit that isn't a throw. */
    int kick(Char enemy) {
        if (!kick || enemy.id() != tagged) return 0;
        kick = false;
        return 1 + hero().pointsInTalent(Talent.KICK_THEM);
    }

    /** She answered a card in a fight, or would have. */
    void answered(boolean right) {
        streak = right ? Math.min(streak + 1, STREAK) : 0;
        if (hero().subClass == HeroSubClass.KEEPER && right) {
            answers = Math.min(answers + 1, ANSWERS);
            if (answers == ANSWERS) {
                //after this attack
                OniHooks.later(this::wearAndTear);
            }
            BuffIndicator.refreshHero();
        }
    }

    int streak() {
        return streak;
    }

    /** Keeper: one of the curses she wears goes off on the tagged enemy, weapon and armor take turns. */
    private void wearAndTear() {
        final Hero hero = hero();
        if (answers < ANSWERS || hero.subClass != HeroSubClass.KEEPER || busy) return;
        final Char enemy = tagged();
        if (enemy == null || Dungeon.level.distance(hero.pos, enemy.pos) > REACH) return;

        for (int i = 0; i < 2; i++) {
            Item item = armorIsNext ? hero.belongings.armor() : hero.belongings.weapon();
            armorIsNext = !armorIsNext;
            BallCurse curse = BallCurse.of(item);
            if (curse == null || !curse.works(enemy)) continue;

            answers = 0;
            busy = true;
            try {
                setOff(enemy, enemy.pos, hero.pos, Collections.singletonList(curse), true, true, Keeper.infused(item) ? 1.5f : 1f);
            } finally {
                busy = false;
            }
            refresh();
            return;
        }
    }

    @Override
    public boolean act() {
        thrown = false;
        if (away() && (--wait <= 0 || walledIn())) {
            back(false);
        }
        //it was gone for a while and lost its mark: ghouls get up again, Tengu changes rooms
        Char enemy = tagged();
        if (enemy != null && enemy.buff(Tagged.class) == null) Buff.affect(enemy, Tagged.class);
        wearAndTear();
        refresh();
        spend(TICK);
        return true;
    }

    private void refresh() {
        BuffIndicator.refreshHero();
        Item.updateQuickslot();
        if (ball() == null) {
            ActionIndicator.clearAction(this);
        } else if (ActionIndicator.action != this) {
            ActionIndicator.setAction(this);
        } else {
            ActionIndicator.refresh();
        }
    }

    @Override
    public void fx(boolean on) {
        if (!on) {
            hide();
            ActionIndicator.clearAction(this);
            return;
        }
        //new floor, or the same one again after loading
        if (away() && !abroad && (Dungeon.depth != depth || Dungeon.branch != branch)) {
            abroad = true;
            wait += WAIT_ABROAD - fullWait;
        }
        sprite = null;
        if (here()) {
            sprite = new BallSprite();
            GameScene.addToFloor(sprite);
            sprite.lie(pos);
        }
        refresh();
    }

    // --- side button

    @Override
    public String actionName() {
        CursedBall ball = ball();
        return ball == null ? null : Messages.get(this, "switch", ball.current().title());
    }

    @Override
    public Visual primaryVisual() {
        CursedBall ball = ball();
        return (ball == null ? BallCurse.FIRE : ball.current()).plainIcon();
    }

    @Override
    public Visual secondaryVisual() {
        //turns until this one works on the tagged enemy again
        CursedBall ball = ball();
        int left = ball == null ? 0 : CurseMarks.left(tagged(), ball.current());
        if (left <= 0) return null;
        BitmapText text = new BitmapText(PixelScene.pixelFont);
        text.text(Integer.toString(left));
        text.hardlight(CharSprite.NEGATIVE);
        text.measure();
        return text;
    }

    @Override
    public int indicatorColor() {
        return 0x990034;
    }

    @Override
    public void doAction() {
        CursedBall ball = ball();
        if (ball == null) return;
        ball.next();
        Sample.INSTANCE.play(Assets.Sounds.CLICK, 1f, 0.9f);
        if (ball.curses().size() > 1) {
            target.sprite.showStatus(CharSprite.NEUTRAL, ball.current().title());
        } else {
            GLog.i(Messages.get(this, "only_one"));
        }
        ActionIndicator.refresh();
    }

    // --- shown for the Keeper: how close the next one is

    @Override
    public int icon() {
        return hero().subClass == HeroSubClass.KEEPER ? BuffIndicator.KEEPER : BuffIndicator.NONE;
    }

    @Override
    public float iconFadePercent() {
        return 1f - answers / (float) ANSWERS;
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(answers);
    }

    @Override
    public String desc() {
        String text = Messages.get(this, "desc", answers, ANSWERS);
        int things = Keeper.cursedThings(hero());
        text += "\n\n" + Messages.get(this, "things", things, Math.round(100 * (1 - Keeper.damageTaken(hero()))));
        if (hero().hasTalent(Talent.SMUG)) {
            text += "\n\n" + Messages.get(this, "streak", streak, 2 * streak * hero().pointsInTalent(Talent.SMUG));
        }
        return text;
    }

    // --- Takes one to know one

    void sniff() {
        final int points = hero().pointsInTalent(Talent.TAKES_ONE_TO_KNOW_ONE);
        if (points == 0) return;
        int count = 0;
        for (Heap heap : Dungeon.level.heaps.valueList()) {
            boolean any = false;
            for (Item item : heap.items) {
                if (Keeper.isCursed(item)) {
                    count += item.quantity();
                    any = true;
                }
            }
            if (any && points > 1) {
                heap.seen = true;
                for (int i : PathFinder.NEIGHBOURS9) {
                    if (Dungeon.level.insideMap(heap.pos + i)) Dungeon.level.mapped[heap.pos + i] = true;
                }
                GameScene.updateFog(heap.pos, 2);
            }
        }
        if (count == 0) {
            GLog.i(Messages.get(this, "sniff_none"));
        } else {
            GLog.h(Messages.get(this, count == 1 ? "sniff_one" : "sniff", count));
        }
    }

    private static final String POS = "pos";
    private static final String DEPTH = "depth";
    private static final String BRANCH = "branch";
    private static final String WAITING = "wait";
    private static final String FULL_WAIT = "full_wait";
    private static final String ABROAD = "abroad";
    private static final String LIVE = "live";
    private static final String SURE = "sure";
    private static final String THROWN = "thrown";
    private static final String STEPS = "steps";
    private static final String CURSED = "cursed";
    private static final String KICK = "kick";
    private static final String TAGGED = "tagged";
    private static final String LAST = "last";
    private static final String THROWN_WITH = "thrown_with";
    private static final String ANSWERED = "answers";
    private static final String ARMOR = "armor_is_next";
    private static final String IN_A_ROW = "streak";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(POS, pos);
        bundle.put(DEPTH, depth);
        bundle.put(BRANCH, branch);
        bundle.put(WAITING, wait);
        bundle.put(FULL_WAIT, fullWait);
        bundle.put(ABROAD, abroad);
        bundle.put(LIVE, live);
        bundle.put(SURE, sure);
        bundle.put(THROWN, thrown);
        bundle.put(STEPS, steps);
        int[] ids = new int[cursed.size()];
        int i = 0;
        for (int id : cursed) {
            ids[i++] = id;
        }
        bundle.put(CURSED, ids);
        bundle.put(KICK, kick);
        bundle.put(TAGGED, tagged);
        bundle.put(LAST, BallCurse.names(last));
        if (thrownWith != null) bundle.put(THROWN_WITH, thrownWith.name());
        bundle.put(ANSWERED, answers);
        bundle.put(ARMOR, armorIsNext);
        bundle.put(IN_A_ROW, streak);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        pos = bundle.getInt(POS);
        depth = bundle.getInt(DEPTH);
        branch = bundle.getInt(BRANCH);
        wait = bundle.getInt(WAITING);
        fullWait = bundle.getInt(FULL_WAIT);
        abroad = bundle.getBoolean(ABROAD);
        live = bundle.getBoolean(LIVE);
        sure = bundle.getBoolean(SURE);
        thrown = bundle.getBoolean(THROWN);
        steps = bundle.getInt(STEPS);
        cursed.clear();
        if (bundle.contains(CURSED)) {
            for (int id : bundle.getIntArray(CURSED)) {
                cursed.add(id);
            }
        }
        kick = bundle.getBoolean(KICK);
        tagged = bundle.getInt(TAGGED);
        last.clear();
        last.addAll(BallCurse.fromNames(bundle.getStringArray(LAST)));
        thrownWith = BallCurse.fromName(bundle.getString(THROWN_WITH));
        answers = bundle.getInt(ANSWERED);
        armorIsNext = bundle.getBoolean(ARMOR);
        streak = bundle.getInt(IN_A_ROW);
    }
}
