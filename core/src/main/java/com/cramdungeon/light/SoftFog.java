package com.cramdungeon.light;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.watabou.gltextures.SmartTexture;
import com.watabou.glwrap.Texture;
import com.watabou.noosa.Game;

import java.nio.Buffer;
import java.nio.ByteBuffer;

/**
 * Lets the fog of war come and go within a moment instead of all at once. The game works out what is hidden as
 * always, here the picture of it only follows. What is close to the hero does so first, like light that spreads.
 */
public final class SoftFog {

    /** Seconds until most of it is done: right where the hero is, for each tile further away, and if it gets dark again. */
    private static final float NEAR = .035f, FURTHER = .012f, BACK = .15f;

    /** What the fog is going to look like. */
    public final Pixmap aim;

    private final SmartTexture texture;
    private final int perTile;
    private int left, top, right, bottom; //where it isn't there yet
    private boolean begun;

    public SoftFog(SmartTexture texture, int perTile) {
        this.texture = texture;
        this.perTile = perTile;
        aim = new Pixmap(texture.bitmap.getWidth(), texture.bitmap.getHeight(), Pixmap.Format.RGBA8888);
        aim.setBlending(Pixmap.Blending.None);
        aim.setColor(0x000000FF);
        aim.fill();
    }

    /** How much of the way something goes in this frame. */
    static float share(boolean opens, float tiles) {
        return 1 - (float) Math.exp(-Game.elapsed / (opens ? NEAR + FURTHER * tiles : BACK));
    }

    /** There is something new in this part of the map, in tiles. */
    public void changed(int left, int top, int right, int bottom) {
        if (this.right == 0) {
            this.left = left * perTile;
            this.top = top * perTile;
            this.right = right * perTile;
            this.bottom = bottom * perTile;
        } else {
            this.left = Math.min(this.left, left * perTile);
            this.top = Math.min(this.top, top * perTile);
            this.right = Math.max(this.right, right * perTile);
            this.bottom = Math.max(this.bottom, bottom * perTile);
        }
    }

    /** Has to be called once for each frame. */
    public void follow() {
        if (right == 0) return;
        ByteBuffer now = texture.bitmap.getPixels(), to = aim.getPixels();
        int width = aim.getWidth(), from = top, until = bottom;
        int newLeft = Integer.MAX_VALUE, newTop = Integer.MAX_VALUE, newRight = 0, newBottom = 0;
        float heroX = (Dungeon.hero.pos % Dungeon.level.width() + .5f) * perTile, heroY = (Dungeon.hero.pos / Dungeon.level.width() + .5f) * perTile;
        float back = share(false, 0);
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                int at = (y * width + x) * 4, a = now.getInt(at), b = to.getInt(at);
                if (a == b) continue;
                if (!begun) {
                    now.putInt(at, b);
                    continue;
                }
                float dx = x - heroX, dy = y - heroY;
                float share = (b & 255) < (a & 255) ? share(true, (float) Math.sqrt(dx * dx + dy * dy) / perTile) : back;
                int next = closer(a >>> 24, b >>> 24, share) << 24 | closer(a >>> 16 & 255, b >>> 16 & 255, share) << 16
                        | closer(a >>> 8 & 255, b >>> 8 & 255, share) << 8 | closer(a & 255, b & 255, share);
                now.putInt(at, next);
                if (next == b) continue;
                newLeft = Math.min(newLeft, x);
                newRight = Math.max(newRight, x + 1);
                newTop = Math.min(newTop, y);
                newBottom = y + 1;
            }
        }
        begun = true;
        left = newLeft;
        top = newTop;
        right = newRight;
        bottom = newBottom;

        //others don't tell the game which picture they used last
        Texture.activate(0);
        Texture.clear();
        texture.bind();
        Gdx.gl.glPixelStorei(GL20.GL_UNPACK_ALIGNMENT, 4);
        ((Buffer) now).position(from * width * 4);
        Gdx.gl.glTexSubImage2D(GL20.GL_TEXTURE_2D, 0, 0, from, width, until - from, GL20.GL_RGBA, GL20.GL_UNSIGNED_BYTE, now);
        ((Buffer) now).position(0);
    }

    static int closer(int now, int to, float share) {
        if (now == to) return to;
        int step = Math.round((to - now) * share);
        return step == 0 ? now + (to > now ? 1 : -1) : now + step;
    }

    public void destroy() {
        aim.dispose();
    }
}
