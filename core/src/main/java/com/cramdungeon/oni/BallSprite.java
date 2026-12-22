package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSpriteSheet;
import com.watabou.noosa.Game;
import com.watabou.utils.PointF;

/** The ball lying on the floor. It's no item there, so nobody else can take it. */
public class BallSprite extends ItemSprite {

    private static final float HOP = 0.35f;
    private static final float HEIGHT = 8f;

    private int cell;
    private PointF from;
    private PointF to;
    private float time;

    public BallSprite() {
        super(ItemSpriteSheet.CURSED_BALL);
    }

    public void lie(int cell) {
        this.cell = cell;
        to = null;
        angle = 0;
        place(cell);
        look();
    }

    /** Bounces over to another tile. */
    public void hop(int fromCell, int toCell) {
        cell = toCell;
        originToCenter();
        from = worldToCamera(fromCell);
        to = worldToCamera(toCell);
        time = 0;
        point(from);
        look();
    }

    //only where she has been or can see
    private void look() {
        visible = Dungeon.level != null && cell < Dungeon.level.length()
                && (Dungeon.level.heroFOV[cell] || Dungeon.level.visited[cell] || Dungeon.level.mapped[cell]);
    }

    @Override
    public void update() {
        super.update();
        //she may see it later
        if (!visible) look();
        if (to == null) return;

        time = Math.min(time + Game.elapsed / HOP, 1f);
        x = from.x + (to.x - from.x) * time;
        y = from.y + (to.y - from.y) * time - HEIGHT * 4 * time * (1 - time);
        angle = (to.x < from.x ? -360 : 360) * time;
        if (time >= 1f) {
            point(to);
            to = null;
            angle = 0;
        }
    }
}
