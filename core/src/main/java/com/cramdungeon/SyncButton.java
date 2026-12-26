package com.cramdungeon;

import com.shatteredpixel.shatteredpixeldungeon.Assets;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.ui.Button;
import com.watabou.noosa.Game;
import com.watabou.noosa.Image;
import com.watabou.noosa.audio.Sample;

/** Syncs Anki; sits next to the journal button and looks like it. The icon pulses during a sync. */
public class SyncButton extends Button {

    private static final float PULSE_SPEED = 4f;

    private Image bg;
    private Image icon;
    private float time;

    public SyncButton() {
        super();
        width = bg.width + 4;
        height = bg.height + 10;
    }

    @Override
    protected void createChildren() {
        super.createChildren();

        bg = new Image(Assets.Interfaces.MENU_BTN, 2, 2, 13, 11);
        add(bg);

        icon = new Image(Assets.Interfaces.MENU_SYNC, 50, 0, 9, 7);
        add(icon);
    }

    @Override
    protected void layout() {
        super.layout();

        bg.x = x + 2;
        bg.y = y + 8;

        icon.x = bg.x + (bg.width() - icon.width()) / 2f;
        icon.y = bg.y + (bg.height() - icon.height()) / 2f;
        PixelScene.align(icon);
    }

    @Override
    public void update() {
        super.update();
        if (AnkiSync.running()) {
            time += Game.elapsed;
            icon.am = (float) Math.abs(Math.cos(PULSE_SPEED * time));
        } else if (time > 0) {
            time = 0;
            icon.am = 1;
        }
    }

    @Override
    protected void onPointerDown() {
        bg.brightness(1.5f);
        Sample.INSTANCE.play(Assets.Sounds.CLICK);
    }

    @Override
    protected void onPointerUp() {
        bg.resetColor();
    }

    @Override
    protected void onClick() {
        AnkiSync.start();
    }

    @Override
    protected String hoverText() {
        return Txt.get("sync.name");
    }
}
