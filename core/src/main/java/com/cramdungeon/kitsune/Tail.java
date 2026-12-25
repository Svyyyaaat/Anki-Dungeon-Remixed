package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicImmune;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Regeneration;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.Artifact;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag;
import com.shatteredpixel.shatteredpixeldungeon.journal.Catalog;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * The Kitsune's tail. It remembers the last kind of monster she killed, and turns her
 * into it as long as it has charges. Later there are more tails, and each of them
 * remembers one kind. She doesn't wear it like an artifact, it's always with her, but it
 * levels up like one: the more charges she uses, the better it gets.
 */
public class Tail extends Artifact {

    public static final String AC_CHANGE = "CHANGE";
    public static final String AC_CHANGE_BACK = "CHANGE_BACK";

    public static final int MAX_CHARGES = 10;
    private static final int FIRST_CHARGES = 3;
    /** From this level on it can't hold more charges, they come back faster instead. */
    private static final int FULL_LEVEL = MAX_CHARGES - FIRST_CHARGES;
    /** Turns until a charge is back, while she's herself. */
    private static final float RECHARGE = 40f;

    /** What the tails remember, newest first. */
    private final ArrayList<Shape> memory = new ArrayList<>();
    /** What she turned into last. */
    private final ArrayList<Shape> last = new ArrayList<>();
    /** What she already was on this floor, for a talent. */
    private final ArrayList<Shape> worn = new ArrayList<>();
    private int wornDepth;
    private int wornBranch;

    {
        image = ItemSpriteSheet.KITSUNE_TAIL;

        levelCap = 10;
        chargeCap = FIRST_CHARGES;
        charge = chargeCap;

        defaultAction = AC_CHANGE;

        unique = true;
        bones = false;

        levelKnown = cursedKnown = true;
    }

    /** She already knows how to be a rat. */
    public static Tail forNewHero() {
        Tail tail = new Tail();
        tail.memory.add(Shape.RAT);
        return tail;
    }

    /** The one in the vault's mirror looks just like hers, but it remembers other monsters. */
    public static Tail fromMirror(int tails) {
        Tail tail = new Tail();
        ArrayList<Shape> all = new ArrayList<>(Arrays.asList(Shape.values()));
        for (int i = 0; i < Math.max(1, tails); i++) tail.memory.add(all.remove(Random.Int(all.size())));
        //as good as the cloak or the tome from there
        tail.upgrade(8);
        tail.charge = tail.chargeCap;
        return tail;
    }

    public static Tail of(Hero hero) {
        return KitsuneHooks.is(hero) ? hero.belongings.getItem(Tail.class) : null;
    }

    // --- what it remembers

    public List<Shape> memory() {
        return Collections.unmodifiableList(memory);
    }

    /** She killed one of these. */
    void remember(Shape shape, int tails) {
        final boolean known = memory.contains(shape);
        memory.remove(shape);
        memory.add(0, shape);
        forget(tails);
        if (!known) {
            GLog.p(Messages.get(this, tails > 1 ? "remembers_too" : "remembers", shape.withArticle()));
        }
        updateQuickslot();
        //she may be able to smell others now
        if (Dungeon.hero != null && Dungeon.hero.hasTalent(Talent.FAMILIAR_SMELL)) Dungeon.observe();
    }

    void forget(int tails) {
        while (memory.size() > Math.max(1, tails)) memory.remove(memory.size() - 1);
    }

    /** Everything she could turn into right now: each kind, or for the Chimera each mix of two. */
    List<List<Shape>> choices(Hero hero) {
        ArrayList<List<Shape>> choices = new ArrayList<>();
        if (hero.subClass == HeroSubClass.CHIMERA && memory.size() > 1) {
            for (int i = 0; i < memory.size(); i++) {
                for (int j = i + 1; j < memory.size(); j++) {
                    choices.add(Arrays.asList(memory.get(i), memory.get(j)));
                }
            }
        } else {
            for (Shape shape : memory) choices.add(Collections.singletonList(shape));
        }
        return choices;
    }

    // --- charges

    public int charges() {
        return charge;
    }

    /** The same thing twice in a row takes one more. */
    int cost(Collection<Shape> shapes) {
        return tiredOf(shapes) ? 2 : 1;
    }

    boolean tiredOf(Collection<Shape> shapes) {
        return !last.isEmpty() && new HashSet<>(last).equals(new HashSet<>(shapes));
    }

    boolean pay(Hero hero, int charges) {
        if (charge < charges) return false;
        charge -= charges;
        for (int i = 0; i < charges; i++) practice(hero);
        updateQuickslot();
        return true;
    }

    /** Turns until a charge is back, while she's herself and nothing else helps. */
    float recharge() {
        return RECHARGE - 5f * Math.max(0, level() - FULL_LEVEL) / (levelCap - FULL_LEVEL);
    }

    // --- levels

    /** She used a charge. The levels come just like the ones of the Cloak of Shadows. */
    private void practice(Hero hero) {
        if (level() >= levelCap) return;
        //it should be at +1 when she's at level 3, at +2 when she's at level 5 and so on
        int ahead = hero.lvl - (1 + 2 * level());
        if (level() >= 7) ahead -= level() - 6;
        exp += Math.round(10 * Math.pow(ahead >= 0 ? 1.1 : 0.75, Math.abs(ahead)));
        if (exp < (level() + 1) * 50) return;

        upgrade();
        exp -= level() * 50;
        Catalog.countUse(Tail.class);
        GLog.p(Messages.get(this, "levelup", level()));
        if (hero.sprite != null && ShatteredPixelDungeon.scene() instanceof GameScene) {
            hero.sprite.emitter().start(Speck.factory(Speck.UP), 0.2f, 3);
        }
    }

    @Override
    public Item upgrade() {
        super.upgrade();
        chargeCap = Math.min(MAX_CHARGES, FIRST_CHARGES + level());
        return this;
    }

    /** Fills it up again by this many charges, also parts of them. */
    void refill(float charges) {
        partialCharge += charges;
        while (partialCharge >= 1) {
            partialCharge--;
            if (charge < chargeCap) charge++;
        }
        if (charge >= chargeCap) partialCharge = 0;
        updateQuickslot();
    }

    // --- changing

    @Override
    public ArrayList<String> actions(Hero hero) {
        //it's a part of her, so she can't leave it anywhere
        ArrayList<String> actions = new ArrayList<>();
        actions.add(hero.buff(Shifted.class) != null ? AC_CHANGE_BACK : AC_CHANGE);
        return actions;
    }

    @Override
    public void execute(Hero hero, String action) {
        super.execute(hero, action);
        if (!action.equals(AC_CHANGE) && !action.equals(AC_CHANGE_BACK) || !KitsuneHooks.is(hero)) return;

        final Shifted form = hero.buff(Shifted.class);
        if (form != null) {
            form.changeBack();
            return;
        }
        if (KitsuneHooks.busy(hero)) {
            GLog.w(Messages.get(this, "busy"));
            return;
        }
        if (hero.buff(MagicImmune.class) != null) {
            GLog.w(Messages.get(this, "no_magic"));
            return;
        }
        if (charge <= 0) {
            GLog.i(Messages.get(this, "no_charge"));
            return;
        }
        final List<List<Shape>> choices = choices(hero);
        if (choices.isEmpty()) {
            GLog.w(Messages.get(this, "nothing"));
        } else if (choices.size() == 1) {
            change(hero, choices.get(0));
        } else {
            GameScene.show(new WndShapes(hero, this, choices));
        }
    }

    /** Turns her into {@code shapes}. Takes no turn. */
    void change(Hero hero, List<Shape> shapes) {
        final boolean tired = tiredOf(shapes);
        if (!pay(hero, cost(shapes))) {
            GLog.w(Messages.get(this, "too_tired", Shape.withArticle(shapes)));
            return;
        }
        if (tired) GLog.i(Messages.get(this, "tired", Shape.withArticle(shapes)));

        last.clear();
        last.addAll(shapes);
        final boolean moving = Shifted.start(hero, shapes);
        Talent.onArtifactUsed(hero);
        updateQuickslot();
        //it doesn't take a turn, but it shouldn't have to wait for the next one either
        if (moving) hero.spendAndNext(0);
    }

    /** Whether one of these is new on this floor. From now on they aren't. */
    boolean newHere(List<Shape> shapes) {
        if (wornDepth != Dungeon.depth || wornBranch != Dungeon.branch) {
            worn.clear();
            wornDepth = Dungeon.depth;
            wornBranch = Dungeon.branch;
        }
        boolean isNew = false;
        for (Shape shape : shapes) {
            if (!worn.contains(shape)) {
                worn.add(shape);
                isNew = true;
            }
        }
        return isNew;
    }

    // --- as an item

    @Override
    public int image() {
        //in the colors of what she'd turn into next. If it's tired of that, it's asleep
        final Shape[] next = memory.toArray(new Shape[0]);
        if (next.length == 0) return image;
        return (asleep(Dungeon.hero, next) ? ItemSpriteSheet.KITSUNE_TAILS_TIRED : ItemSpriteSheet.KITSUNE_TAILS)
                + next[0].ordinal();
    }

    /** Whether it's tired of the newest thing it remembers. It doesn't matter while she's still a monster. */
    private boolean asleep(Hero hero, Shape[] next) {
        if (last.isEmpty() || !KitsuneHooks.is(hero) || hero.buff(Shifted.class) != null) return false;
        final boolean mix = hero.subClass == HeroSubClass.CHIMERA && next.length > 1;
        return tiredOf(Arrays.asList(next).subList(0, mix ? 2 : 1));
    }

    @Override
    public boolean isIdentified() {
        return true;
    }

    @Override
    public boolean isEquipped(Hero hero) {
        return false;
    }

    @Override
    public boolean keptThroughLostInventory() {
        return true;
    }

    @Override
    public int value() {
        return 0;
    }

    @Override
    public String desc() {
        final Hero hero = Dungeon.hero;
        StringBuilder text = new StringBuilder(super.desc());
        //in the journal it's nobody's tail
        if (memory.isEmpty() || !KitsuneHooks.is(hero)) return text.toString();

        final boolean mixes = hero.subClass == HeroSubClass.CHIMERA && memory.size() > 1;
        text.append("\n\n").append(Messages.get(this,
                mixes ? "memory_mix" : memory.size() > 1 ? "memory_more" : "memory"));
        for (Shape shape : memory) {
            text.append("\n\n_").append(Messages.titleCase(shape.title())).append(":_ ").append(shape.desc());
        }
        text.append("\n\n").append(Messages.get(this, "stats", Math.round(KitsuneHooks.turnsPerCharge(hero)),
                Math.round(recharge())));
        if (level() < levelCap) {
            text.append(" ").append(Messages.get(this, level() < FULL_LEVEL ? "next_charge" : "next_faster"));
        }
        if (!last.isEmpty()) {
            for (List<Shape> choice : choices(hero)) {
                if (tiredOf(choice)) {
                    text.append("\n\n").append(Messages.get(this, "is_tired", Shape.withArticle(choice)));
                }
            }
        }
        return text.toString();
    }

    // --- charging

    @Override
    public boolean collect(Bag container) {
        if (!super.collect(container)) return false;
        if (container.owner instanceof Hero && passiveBuff == null) activate((Hero) container.owner);
        return true;
    }

    @Override
    protected void onDetach() {
        //for the vault it's put away with everything else
        if (passiveBuff != null) {
            if (passiveBuff.target != null) passiveBuff.detach();
            passiveBuff = null;
        }
    }

    @Override
    protected ArtifactBuff passiveBuff() {
        return new Wag();
    }

    @Override
    public void charge(Hero target, float amount) {
        if (charge < chargeCap && resting(target)) refill(0.25f * amount);
    }

    private static boolean resting(Hero hero) {
        return hero.buff(Shifted.class) == null && !KitsuneHooks.busy(hero);
    }

    /** Fills up the tail while she's herself. */
    public class Wag extends ArtifactBuff {

        {
            revivePersists = true;
        }

        @Override
        public boolean act() {
            final Hero hero = (Hero) target;
            if (charge < chargeCap && resting(hero) && Regeneration.regenOn() && hero.buff(MagicImmune.class) == null) {
                refill(rechargeSpeedMultiplier(hero) / recharge());
            }
            Nose.sniff(hero, Tail.this);
            spend(TICK);
            return true;
        }
    }

    // --- smelling

    /** Potions she carried long enough to know what they smell like. */
    private final ArrayList<Class<?>> smelled = new ArrayList<>();

    boolean smelled(Class<?> potion) {
        return smelled.contains(potion);
    }

    void smell(Class<?> potion) {
        smelled.add(potion);
    }

    // --- saving

    private static final String MEMORY = "memory";
    private static final String LAST = "last";
    private static final String WORN = "worn";
    private static final String WORN_DEPTH = "worn_depth";
    private static final String WORN_BRANCH = "worn_branch";
    //only in saves from before it had levels
    private static final String CHARGE_CAP = "charge_cap";
    private static final String SMELLED = "smelled";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(MEMORY, Shape.names(memory));
        bundle.put(LAST, Shape.names(last));
        bundle.put(WORN, Shape.names(worn));
        bundle.put(WORN_DEPTH, wornDepth);
        bundle.put(WORN_BRANCH, wornBranch);
        bundle.put(SMELLED, smelled.toArray(new Class[0]));
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        //it used to grow with her, so it gets the level for as many charges as it had
        final int oldCap = bundle.getInt(CHARGE_CAP);
        if (oldCap > chargeCap) chargeCap = oldCap;
        super.restoreFromBundle(bundle);
        if (oldCap > 0) upgrade(oldCap - FIRST_CHARGES);
        memory.clear();
        memory.addAll(Shape.fromNames(bundle.getStringArray(MEMORY)));
        last.clear();
        last.addAll(Shape.fromNames(bundle.getStringArray(LAST)));
        worn.clear();
        worn.addAll(Shape.fromNames(bundle.getStringArray(WORN)));
        wornDepth = bundle.getInt(WORN_DEPTH);
        wornBranch = bundle.getInt(WORN_BRANCH);
        smelled.clear();
        if (bundle.contains(SMELLED)) {
            for (Class<?> potion : bundle.getClassArray(SMELLED)) {
                if (potion != null) smelled.add(potion);
            }
        }
    }
}
