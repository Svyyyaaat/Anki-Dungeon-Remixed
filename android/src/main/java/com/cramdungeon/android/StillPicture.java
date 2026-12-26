package com.cramdungeon.android;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.android.AndroidGraphics;

/**
 * A picture of the game on top of the game. When another screen covered the game, Android shows
 * black until the game has drawn itself again; with this the player sees no gap.
 * Everything here belongs on the ui thread.
 */
final class StillPicture {

    // back from another screen the game leaves its first frame black (Game.justResumed). When the
    // fourth begins, there has been a proper one for a moment
    private static final int FRAMES = 4;

    private static ImageView shown;

    private StillPicture() {
    }

    /** Runs {@code then} once the picture is on the screen, or right away if there can't be one. */
    static void show(Activity activity, Runnable then) {
        View game = ((AndroidGraphics) Gdx.graphics).getView();
        if (Build.VERSION.SDK_INT < 24 || !(game instanceof SurfaceView) || game.getWidth() == 0) {
            then.run();
            return;
        }
        try {
            Bitmap picture = Bitmap.createBitmap(game.getWidth(), game.getHeight(), Bitmap.Config.ARGB_8888);
            PixelCopy.request((SurfaceView) game, picture, result -> {
                if (result != PixelCopy.SUCCESS) {
                    then.run();
                    return;
                }
                remove();
                shown = new ImageView(activity);
                shown.setScaleType(ImageView.ScaleType.FIT_XY);
                shown.setImageBitmap(picture);
                activity.addContentView(shown, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                // the next frame draws it
                shown.postOnAnimation(() -> new Handler(Looper.getMainLooper()).post(then));
            }, new Handler(Looper.getMainLooper()));
        } catch (RuntimeException | OutOfMemoryError e) {
            Log.w("CramDungeon", "no picture of the game", e);
            then.run();
        }
    }

    /** Takes the picture away once the game has drawn itself again. */
    static void hideWhenDrawn(Activity activity) {
        if (shown != null) {
            afterFrames(FRAMES, () -> activity.runOnUiThread(StillPicture::remove));
        }
    }

    private static void afterFrames(int frames, Runnable then) {
        if (frames == 0) {
            then.run();
        } else {
            Gdx.app.postRunnable(() -> afterFrames(frames - 1, then));
        }
    }

    static void remove() {
        if (shown != null && shown.getParent() instanceof ViewGroup) {
            ((ViewGroup) shown.getParent()).removeView(shown);
        }
        shown = null;
    }
}
