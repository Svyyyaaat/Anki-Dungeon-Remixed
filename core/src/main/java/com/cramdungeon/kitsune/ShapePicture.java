package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.watabou.noosa.Image;
import com.watabou.noosa.ui.Component;

import java.util.List;

/** A monster with her tails, in the middle of a button. */
class ShapePicture extends Component {

    private final Image image;

    ShapePicture(List<Shape> shapes, int tails) {
        super();
        image = FoxSkin.icon(shapes, tails);
        add(image);
    }

    @Override
    protected void layout() {
        image.x = x + (width - image.width()) / 2;
        image.y = y + (height - image.height()) / 2;
        PixelScene.align(image);
    }
}
