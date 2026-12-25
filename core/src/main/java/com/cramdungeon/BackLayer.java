package com.cramdungeon;

import com.cramdungeon.light.Poise;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.noosa.Camera;
import com.watabou.noosa.Image;

/**
 * A picture behind a hero-sized sprite, for what doesn't fit into its frame: the
 * Kitsune's tails, the Oni's hair. Its cells are {@link Kitsune#TAIL_W} x
 * {@link Kitsune#TAIL_H}, with the hero's frame at the same place in each.
 */
public final class BackLayer {

    /** Size of a hero frame. */
    private static final int WIDTH = 12;

    private BackLayer() {
    }

    /** Which frame of the hero sheet {@code sprite} shows. */
    public static int frame(Image sprite) {
        return Math.round(sprite.frame().left * sprite.texture.width / WIDTH);
    }

    /**
     * Draws a cell of {@code layer} lined up with {@code sprite}.
     *
     * @param flipped the way the sprite is drawn right now. After a turn that isn't its
     *                flipHorizontal until the next animation frame
     */
    public static void draw(Image layer, int cell, int offX, int offY, Image sprite, boolean flipped, Camera camera) {
        layer.flipHorizontal = flipped;
        layer.frame(layer.texture.uvRect(cell * Kitsune.TAIL_W, 0, (cell + 1) * Kitsune.TAIL_W, Kitsune.TAIL_H));
        layer.scale.set(sprite.scale);
        if (flipped) {
            layer.x = sprite.x - (Kitsune.TAIL_W - Kitsune.HERO_X - WIDTH + offX) * sprite.scale.x;
        } else {
            layer.x = sprite.x - (Kitsune.HERO_X - offX) * sprite.scale.x;
        }
        layer.y = sprite.y - (Kitsune.HERO_Y - offY) * sprite.scale.y;
        layer.rm = sprite.rm;
        layer.gm = sprite.gm;
        layer.bm = sprite.bm;
        layer.am = sprite.am;
        layer.ra = sprite.ra;
        layer.ga = sprite.ga;
        layer.ba = sprite.ba;
        layer.aa = sprite.aa;
        layer.camera = camera;
        //where that sprite is drawn, but it is only moved for a moment
        float x = layer.x, y = layer.y;
        if (sprite instanceof CharSprite) {
            Poise poise = ((CharSprite) sprite).poise();
            layer.x += poise.x;
            layer.y += poise.y - poise.up;
        }
        layer.draw();
        layer.x = x;
        layer.y = y;
    }
}
