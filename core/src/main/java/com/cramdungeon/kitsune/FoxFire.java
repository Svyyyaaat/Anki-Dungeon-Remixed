package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.effects.EmoIcon;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.Skin;
import com.watabou.noosa.Game;

/**
 * A little blue flame over the Kitsune while she looks like a monster, to tell her from the real
 * ones. It's gone as soon as she looks like something else.
 */
final class FoxFire extends EmoIcon {

    private static final String FLAME = "sprites/fox/flame.png";
    private static final int WIDTH = 5;
    private static final int HEIGHT = 7;
    private static final float FRAME_TIME = 0.12f;

    private final CharSprite her;
    private final Skin skin;
    private float time;

    private FoxFire(CharSprite her, Skin skin) {
        super(her);
        texture(FLAME);
        show(0);
        this.her = her;
        this.skin = skin;
    }

    /** Dresses her up, with the flame. Without a skin she's herself again. */
    static void wear(CharSprite her, Skin skin) {
        her.skin(skin);
        if (skin != null) new FoxFire(her, skin);
    }

    private void show(int frame) {
        frame(texture.uvRect(frame * WIDTH, 0, (frame + 1) * WIDTH, HEIGHT));
    }

    @Override
    public void update() {
        //it's in the scene before it's finished
        if (skin == null) return;
        if (!her.wears(skin)) {
            killAndErase();
            return;
        }
        time += Game.elapsed;
        show((int) (time / FRAME_TIME) % (texture.width / WIDTH));
    }

    /** Asked right before drawing: only now everyone is where they'll be drawn. */
    @Override
    public boolean isVisible() {
        return skin != null && her.visible && skin.putOver(this, her) && super.isVisible();
    }

    @Override
    public void draw() {
        am = her.am;
        super.draw();
    }
}
