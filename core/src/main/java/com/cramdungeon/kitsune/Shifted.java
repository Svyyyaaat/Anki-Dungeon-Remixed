package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.CorrosiveGas;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.ToxicGas;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Web;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Burning;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Chill;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Levitation;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Roots;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.effects.CellEmitter;
import com.shatteredpixel.shatteredpixeldungeon.effects.Speck;
import com.shatteredpixel.shatteredpixeldungeon.effects.Splash;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.Chasm;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.ActionIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.HeroIcon;
import com.shatteredpixel.shatteredpixeldungeon.utils.GLog;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndOptions;
import com.watabou.noosa.BitmapText;
import com.watabou.noosa.Image;
import com.watabou.noosa.Visual;
import com.watabou.noosa.audio.Sample;
import com.watabou.utils.Bundle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/** The Kitsune is a monster right now, or two at once. */
public class Shifted extends Buff implements ActionIndicator.Action {

    /** How long she gets a warning before the tail runs out. */
    private static final int WARNING = 3;

    private final ArrayList<Shape> shapes = new ArrayList<>();
    /** Turns until it takes another charge. */
    private float left;
    /** The first use of a trick is paid with the change. */
    private boolean freeTrick = true;
    /** For the talent: she hasn't hit anything since she changed. */
    boolean surprise = true;
    /** Turns until she can block again. */
    private int blockIn;
    /** The eye's beam is ready. */
    boolean charged;
    /** She's invisible, if she can be. */
    private boolean unseen = true;

    {
        type = buffType.POSITIVE;
    }

    //needed to restore it from a save
    public Shifted() {
    }

    public static Shifted of(Char ch) {
        return ch instanceof Hero ? ch.buff(Shifted.class) : null;
    }

    static boolean can(Char ch, Power power) {
        Shifted form = of(ch);
        return form != null && form.has(power);
    }

    public List<Shape> shapes() {
        return Collections.unmodifiableList(shapes);
    }

    boolean has(Power power) {
        for (Shape shape : shapes) {
            if (shape.powers.contains(power)) return true;
        }
        return false;
    }

    /** She's still this. */
    boolean isOn() {
        return target != null && target.buff(Shifted.class) == this;
    }

    boolean mixed() {
        return shapes.size() > 1;
    }

    /** True if others have to move now. */
    static boolean start(Hero hero, List<Shape> shapes) {
        Shifted form = new Shifted();
        form.shapes.addAll(shapes);
        form.left = KitsuneHooks.turnsPerCharge(hero);
        if (!form.attachTo(hero)) return false;
        if (form.has(Power.FINE_GEAR)) gearChanged(hero);

        puff(hero);
        final boolean moving = KitsuneHooks.changed(hero, form);
        BuffIndicator.refreshHero();
        return moving;
    }

    static void puff(Char ch) {
        if (ch.sprite == null || !(ShatteredPixelDungeon.scene() instanceof GameScene)) return;
        CellEmitter.get(ch.pos).burst(Speck.factory(Speck.WOOL), 6);
        Sample.INSTANCE.play(Assets.Sounds.PUFF);
    }

    /** Turns that don't cost anything. */
    void extend(float turns) {
        left += turns;
        BuffIndicator.refreshHero();
    }

    // --- being it

    @Override
    public boolean attachTo(Char target) {
        if (!super.attachTo(target)) return false;
        if (isInvisible()) target.invisible++;
        if (has(Power.FLY)) {
            target.flying = true;
            Buff.detach(target, Roots.class);
        }
        if (has(Power.FIRE)) Buff.detach(target, Burning.class);
        if (has(Power.COLD)) {
            Buff.detach(target, Chill.class);
            Buff.detach(target, Frost.class);
        }
        if (!tricks().isEmpty()) ActionIndicator.setAction(this);
        return true;
    }

    @Override
    public void detach() {
        final Char target = this.target;
        appear();
        super.detach();
        ActionIndicator.clearAction(this);
        Item.updateQuickslot();
        if (has(Power.FINE_GEAR)) gearChanged(target);
        if (has(Power.CRYSTAL)) breakCrystal(target.pos);
        if (has(Power.FLY) && target.buff(Levitation.class) == null) {
            target.flying = false;
            if (target.isAlive() && ShatteredPixelDungeon.scene() instanceof GameScene) {
                if (target.sprite != null) target.sprite.idle();
                Dungeon.level.occupyCell(target);
            }
        }
    }

    private boolean isInvisible() {
        return unseen && has(Power.INVISIBLE);
    }

    private void disappear() {
        unseen = true;
        target.invisible++;
        if (target.sprite != null) target.sprite.add(CharSprite.State.INVISIBLE);
    }

    /** Everyone can see her again. */
    void appear() {
        if (!isInvisible()) return;
        unseen = false;
        if (target.invisible > 0) target.invisible--;
        if (target.invisible == 0 && target.sprite != null) target.sprite.remove(CharSprite.State.INVISIBLE);
    }

    /** The level of what she has equipped is different now. */
    private static void gearChanged(Char ch) {
        ((Hero) ch).updateHT(false);
        Item.updateQuickslot();
    }

    /** Only a wisp fits into one. */
    private static void breakCrystal(int cell) {
        if (Dungeon.level.map[cell] != Terrain.MINE_CRYSTAL) return;
        Level.set(cell, Terrain.EMPTY);
        if (!(ShatteredPixelDungeon.scene() instanceof GameScene)) return;
        GameScene.updateMap(cell);
        Splash.at(cell, 0xFFFFFF, 5);
        Sample.INSTANCE.play(Assets.Sounds.SHATTER);
        Dungeon.observe();
    }

    /** She lets herself fall: over right away, without landing where she is. */
    void drop() {
        final Char target = this.target;
        appear();
        target.remove(this);
        if (has(Power.FINE_GEAR)) gearChanged(target);
        target.flying = false;
        ActionIndicator.clearAction(this);
        if (target.sprite != null) fx(false);
    }

    @Override
    public void fx(boolean on) {
        if (!(target.sprite instanceof HeroSprite)) return;
        FoxFire.wear(target.sprite, on ? FoxSkin.of(shapes, ((Hero) target).tails) : null);
        if (on && isInvisible()) target.sprite.add(CharSprite.State.INVISIBLE);
    }

    @Override
    public HashSet<Class> immunities() {
        HashSet<Class> immunities = super.immunities();
        if (has(Power.FIRE)) immunities.addAll(Char.Property.FIERY.immunities());
        if (has(Power.COLD)) immunities.addAll(Char.Property.ICY.immunities());
        if (has(Power.WEB)) immunities.add(Web.class);
        if (has(Power.GAS)) immunities.add(ToxicGas.class);
        if (has(Power.ACID_GAS)) immunities.add(CorrosiveGas.class);
        return immunities;
    }

    @Override
    public HashSet<Class> resistances() {
        HashSet<Class> resistances = super.resistances();
        if (has(Power.FIRE)) resistances.addAll(Char.Property.FIERY.resistances());
        if (has(Power.COLD)) resistances.addAll(Char.Property.ICY.resistances());
        return resistances;
    }

    @Override
    public boolean act() {
        final Hero hero = (Hero) target;
        if (blockIn > 0) blockIn--;
        if (has(Power.INVISIBLE) && !unseen && !KitsuneHooks.isSeen(hero)) disappear();

        left--;
        final Tail tail = Tail.of(hero);
        if (left <= 0) {
            if (tail == null || !tail.pay(hero, 1)) {
                end("over");
                return true;
            }
            left += KitsuneHooks.turnsPerCharge(hero);
        } else if (Math.round(left) == WARNING && (tail == null || tail.charges() == 0)) {
            GLog.w(Messages.get(this, Dungeon.level.pit[hero.pos] ? "soon_falling" : "soon"));
            hero.interrupt();
        }
        if (freeTrick || charged || !tricks().isEmpty()) ActionIndicator.refresh();
        spend(TICK);
        return true;
    }

    /** It's over, and not because she wanted that. */
    void end(String reason) {
        final Hero hero = (Hero) target;
        GLog.w(Messages.get(this, reason));
        hero.interrupt();
        puff(hero);
        detach();
    }

    /** Whether she's back on her feet before that many turns are over. */
    boolean landsWithin(float turns) {
        final Tail tail = Tail.of((Hero) target);
        return left < turns && (tail == null || tail.charges() == 0);
    }

    /** She taps the tail again. */
    void changeBack() {
        final Hero hero = (Hero) target;
        if (has(Power.FLY) && hero.buff(Levitation.class) == null && Dungeon.level.pit[hero.pos]) {
            GameScene.show(new WndOptions(new HeroIcon(this), Messages.titleCase(name()),
                    Messages.get(this, "over_hole"),
                    Messages.get(Chasm.class, "yes"), Messages.get(Chasm.class, "no")) {
                @Override
                protected void onSelect(int index) {
                    if (index == 0 && isOn()) back();
                }
            });
        } else {
            back();
        }
    }

    private void back() {
        final Char hero = target;
        detach();
        puff(hero);
        GLog.i(Messages.get(this, "back"));
    }

    // --- blocking

    /** Blocks a hit if she can. */
    boolean block() {
        if (!has(Power.BLOCK) || blockIn > 0 || target.paralysed > 0) return false;
        blockIn = has(Power.QUICK_BLOCK) ? 4 : 7;
        BuffIndicator.refreshHero();
        return true;
    }

    // --- tricks

    List<Power> tricks() {
        ArrayList<Power> tricks = new ArrayList<>();
        for (Shape shape : shapes) {
            Power trick = shape.trick();
            if (trick != null && !tricks.contains(trick)) tricks.add(trick);
        }
        return tricks;
    }

    private Shape shapeWith(Power trick) {
        for (Shape shape : shapes) {
            if (shape.trick() == trick) return shape;
        }
        return shapes.get(0);
    }

    boolean canPay() {
        final Tail tail = Tail.of((Hero) target);
        return freeTrick || tail != null && tail.charges() > 0;
    }

    /** Pays for one use. It's all lost if she isn't a monster anymore by then. */
    void payTrick() {
        if (freeTrick) {
            freeTrick = false;
        } else {
            final Tail tail = Tail.of((Hero) target);
            if (tail != null) tail.pay((Hero) target, 1);
        }
        ActionIndicator.refresh();
        BuffIndicator.refreshHero();
    }

    @Override
    public String actionName() {
        final List<Power> tricks = tricks();
        return tricks.size() == 1 ? Tricks.name(tricks.get(0)) : Messages.get(this, "tricks");
    }

    @Override
    public int actionIcon() {
        final List<Power> tricks = tricks();
        return tricks.size() == 1 ? HeroIcon.trick(tricks.get(0).ordinal() - Power.STEAL.ordinal()) : HeroIcon.TRICKS;
    }

    @Override
    public Visual secondaryVisual() {
        final Tail tail = Tail.of((Hero) target);
        if (freeTrick || charged || tail == null) return null;
        BitmapText text = new BitmapText(PixelScene.pixelFont);
        text.text(Integer.toString(tail.charges()));
        text.hardlight(tail.charges() > 0 ? 0xFFFFFF : 0xFF4444);
        text.measure();
        return text;
    }

    @Override
    public int indicatorColor() {
        return canPay() || charged ? 0x7A4E8C : 0x444444;
    }

    @Override
    public void doAction() {
        final Hero hero = (Hero) target;
        if (hero == null || !hero.ready) return;
        if (!canPay() && !charged) {
            GLog.w(Messages.get(this, "no_charge"));
            return;
        }
        final List<Power> tricks = tricks();
        if (tricks.isEmpty()) return;
        if (tricks.size() == 1) {
            Tricks.use(hero, this, tricks.get(0));
            return;
        }
        final String[] names = new String[tricks.size()];
        for (int i = 0; i < names.length; i++) names[i] = Messages.titleCase(Tricks.name(tricks.get(i)));
        GameScene.show(new WndOptions(new HeroIcon(this), Messages.titleCase(name()),
                Messages.get(this, "which"), names) {
            @Override
            protected void onSelect(int index) {
                if (isOn()) Tricks.use(hero, Shifted.this, tricks.get(index));
            }

            @Override
            protected boolean hasInfo(int index) {
                return true;
            }

            @Override
            protected void onInfo(int index) {
                Shape shape = shapeWith(tricks.get(index));
                GameScene.show(new com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage(
                        FoxSkin.icon(Collections.singletonList(shape), 1), Messages.titleCase(shape.title()), shape.desc()));
            }

            @Override
            protected boolean hasIcon(int index) {
                return true;
            }

            @Override
            protected Image getIcon(int index) {
                return HeroIcon.forTrick(tricks.get(index).ordinal() - Power.STEAL.ordinal());
            }
        });
    }

    // --- as a buff

    @Override
    public int icon() {
        return BuffIndicator.SHIFTED;
    }

    @Override
    public float iconFadePercent() {
        final float full = target instanceof Hero ? KitsuneHooks.turnsPerCharge((Hero) target) : 12;
        return Math.max(0, (full - left) / full);
    }

    @Override
    public String iconTextDisplay() {
        return Integer.toString(Math.max(0, Math.round(left)));
    }

    @Override
    public String name() {
        return shapes.isEmpty() ? super.name() : Shape.title(shapes);
    }

    @Override
    public String desc() {
        StringBuilder text = new StringBuilder(Messages.get(this, "desc", Shape.withArticle(shapes)));
        for (Shape shape : shapes) {
            text.append("\n\n");
            if (mixed()) text.append("_").append(Messages.titleCase(shape.title())).append(":_ ");
            text.append(shape.desc());
        }
        if (has(Power.BLOCK)) {
            text.append("\n\n").append(blockIn > 0 ? Messages.get(this, "block_in", blockIn) : Messages.get(this, "can_block"));
        }
        if (charged) text.append("\n\n").append(Messages.get(this, "charged"));
        text.append("\n\n").append(Messages.get(this, "left", Math.max(1, Math.round(left))));
        return text.toString();
    }

    // --- saving

    private static final String SHAPES = "shapes";
    private static final String LEFT = "left";
    private static final String FREE_TRICK = "free_trick";
    private static final String SURPRISE = "surprise";
    private static final String BLOCK_IN = "block_in";
    private static final String CHARGED = "charged";
    private static final String UNSEEN = "unseen";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        bundle.put(SHAPES, Shape.names(shapes));
        bundle.put(LEFT, left);
        bundle.put(FREE_TRICK, freeTrick);
        bundle.put(SURPRISE, surprise);
        bundle.put(BLOCK_IN, blockIn);
        bundle.put(CHARGED, charged);
        bundle.put(UNSEEN, unseen);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        shapes.clear();
        shapes.addAll(Shape.fromNames(bundle.getStringArray(SHAPES)));
        if (shapes.isEmpty()) shapes.add(Shape.RAT);
        left = bundle.getFloat(LEFT);
        freeTrick = bundle.getBoolean(FREE_TRICK);
        surprise = bundle.getBoolean(SURPRISE);
        blockIn = bundle.getInt(BLOCK_IN);
        charged = bundle.getBoolean(CHARGED);
        unseen = bundle.getBoolean(UNSEEN);
    }
}
