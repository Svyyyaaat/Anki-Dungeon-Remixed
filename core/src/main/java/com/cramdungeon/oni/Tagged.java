package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.effects.EmoIcon;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIcon;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;

/** The last enemy the ball hit. There is only one, {@link BallBuff} knows which. */
public class Tagged extends Buff {

    private Mark mark;

    @Override
    public boolean act() {
        BallBuff ball = BallBuff.of(Dungeon.hero);
        if (ball == null || ball.tagged() != target) {
            detach();
        }
        spend(TICK);
        return true;
    }

    @Override
    public int icon() {
        return BuffIndicator.TAGGED;
    }

    @Override
    public String desc() {
        StringBuilder text = new StringBuilder(Messages.get(this, "desc"));
        StringBuilder marks = new StringBuilder();
        for (BallCurse curse : BallCurse.values()) {
            int left = CurseMarks.left(target, curse);
            if (left > 0) {
                marks.append(marks.length() == 0 ? "" : ", ").append(curse.title()).append(" (").append(left).append(")");
            }
        }
        if (marks.length() > 0) {
            text.append("\n\n").append(Messages.get(this, "marks", marks));
        }
        String jewelry = Keeper.jewelry(target);
        if (jewelry != null) {
            text.append("\n\n").append(jewelry);
        }
        return text.toString();
    }

    @Override
    public void fx(boolean on) {
        if (mark != null) {
            mark.killAndErase();
            mark = null;
        }
        if (on) {
            mark = new Mark(target.sprite);
        }
    }

    /** A little ball over its head, on the other side than the sleeping and alert signs. */
    private static class Mark extends EmoIcon {

        Mark(CharSprite owner) {
            super(owner);
            copy(new BuffIcon(BuffIndicator.TAGGED, false));
            place();
        }

        private void place() {
            x = PixelScene.align(owner.x - width() / 2f);
            y = PixelScene.align(owner.y - height() / 2f);
        }

        @Override
        public void update() {
            if (!owner.alive || owner.parent == null) {
                killAndErase();
                return;
            }
            visible = owner.visible;
            place();
        }
    }
}
