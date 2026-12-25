package com.cramdungeon.kitsune;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.scenes.PixelScene;
import com.shatteredpixel.shatteredpixeldungeon.sprites.ItemSprite;
import com.shatteredpixel.shatteredpixeldungeon.ui.IconButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.Icons;
import com.shatteredpixel.shatteredpixeldungeon.ui.RedButton;
import com.shatteredpixel.shatteredpixeldungeon.ui.RenderedTextBlock;
import com.shatteredpixel.shatteredpixeldungeon.ui.Window;
import com.shatteredpixel.shatteredpixeldungeon.windows.IconTitle;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndTitledMessage;
import com.watabou.noosa.Image;

import java.util.List;

/** With more than one tail: what should she turn into? Everything is shown the way she'd look. */
public class WndShapes extends Window {

    private static final int WIDTH = 120;
    private static final int MARGIN = 2;
    private static final int ROW = 28;
    private static final int PICTURE = 38;

    WndShapes(final Hero hero, final Tail tail, List<List<Shape>> choices) {
        super();

        final IconTitle title = new IconTitle(new ItemSprite(tail), Messages.titleCase(tail.title()));
        title.setRect(0, 0, WIDTH, 0);
        add(title);

        float y = title.bottom() + 2 * MARGIN;
        for (final List<Shape> shapes : choices) {
            final int cost = tail.cost(shapes);

            final RedButton button = new RedButton("") {
                @Override
                protected void onClick() {
                    hide();
                    tail.change(hero, shapes);
                }
            };
            button.setRect(0, y, WIDTH - 18, ROW);
            button.enable(tail.charges() >= cost);
            add(button);

            final ShapePicture picture = new ShapePicture(shapes, hero.tails);
            picture.setRect(MARGIN, y, PICTURE, ROW);
            add(picture);

            if (cost > 1) {
                final Image sleeping = Icons.get(Icons.SLEEP);
                sleeping.x = MARGIN + PICTURE - sleeping.width();
                sleeping.y = y + MARGIN;
                PixelScene.align(sleeping);
                add(sleeping);
            }

            final RenderedTextBlock text = PixelScene.renderTextBlock(Messages.titleCase(Shape.title(shapes)), 6);
            text.maxWidth(WIDTH - 18 - PICTURE - 3 * MARGIN);
            add(text);
            final RenderedTextBlock price = PixelScene.renderTextBlock(
                    Messages.get(this, cost > 1 ? "tired" : "one", cost), 5);
            price.maxWidth(WIDTH - 18 - PICTURE - 3 * MARGIN);
            price.hardlight(cost > 1 ? 0xFFAA66 : 0xAAAAAA);
            add(price);
            final float top = y + (ROW - text.height() - price.height() - MARGIN) / 2;
            text.setPos(PICTURE + 2 * MARGIN, top);
            price.setPos(PICTURE + 2 * MARGIN, text.bottom() + MARGIN);
            PixelScene.align(text);
            PixelScene.align(price);

            final IconButton info = new IconButton(Icons.get(Icons.INFO)) {
                @Override
                protected void onClick() {
                    GameScene.show(new WndTitledMessage(FoxSkin.icon(shapes, hero.tails),
                            Messages.titleCase(Shape.title(shapes)), describe(shapes)));
                }
            };
            info.setRect(WIDTH - 18, y, 18, ROW);
            add(info);

            y += ROW + MARGIN;
        }
        resize(WIDTH, (int) (y - MARGIN));
    }

    static String describe(List<Shape> shapes) {
        if (shapes.size() == 1) return shapes.get(0).desc();
        final StringBuilder text = new StringBuilder();
        for (Shape shape : shapes) {
            if (text.length() > 0) text.append("\n\n");
            text.append("_").append(Messages.titleCase(shape.title())).append(":_ ").append(shape.desc());
        }
        return text.toString();
    }
}
