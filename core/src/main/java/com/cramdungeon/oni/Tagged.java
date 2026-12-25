package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.BuffIndicator;
import com.watabou.noosa.particles.Emitter;
import com.watabou.noosa.particles.PixelParticle;
import com.watabou.utils.ColorMath;
import com.watabou.utils.Random;

/** The last enemy the ball hit. There is only one, {@link BallBuff} knows which. */
public class Tagged extends Buff {

    private Emitter sparks;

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
        if (sparks != null) {
            sparks.on = false;
            sparks = null;
        }
        if (on) {
            sparks = target.sprite.emitter();
            if (sparks != null) sparks.pour(new Rising(target.sprite), 0.1f);
        }
    }

    /** Red ones that rise from it, like the shadows of a soul mark. They are drawn below its health. */
    private static class Rising extends Emitter.Factory {

        private final CharSprite owner;

        Rising(CharSprite owner) {
            this.owner = owner;
        }

        @Override
        public void emit(Emitter emitter, int index, float x, float y) {
            //they must not show where it is when she can't see it
            if (owner.visible && owner.alive) {
                ((Spark) emitter.recycle(Spark.class)).reset(x, y);
            }
        }
    }

    public static class Spark extends PixelParticle.Shrinking {

        private static final int BRIGHT = 0xFF1838;
        private static final int DARK = 0x70001C;

        void reset(float x, float y) {
            reset(x, y, BRIGHT, 6f, 1f);
            speed.set(Random.Float(-8, +8), Random.Float(-28, -42));
        }

        @Override
        public void update() {
            super.update();
            float p = left / lifespan;
            color(ColorMath.interpolate(DARK, BRIGHT, p));
            //fades in and out again
            am = p < 0.5f ? p * p * 4 : (1 - p) * 2;
        }
    }
}
