package com.cramdungeon.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Os;
import com.badlogic.gdx.utils.SharedLibraryLoader;
import com.sun.javafx.font.FontConfigManager;
import com.sun.javafx.font.FontConfigManager.FcCompFont;
import com.sun.javafx.font.FontConfigManager.FontConfigFont;
import com.sun.javafx.font.PrismFontFactory;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Characters that a card's own font doesn't have come from the system's fonts, but on Linux JavaFX
 * only looks at TrueType ones for that. The Japanese font most systems have there (Noto Sans CJK)
 * is of the other kind, which leaves empty boxes. So the game brings fonts for it.
 * <p>
 * JavaFX also can't make a variable font bold, such as the ones Fedora uses for everything. The
 * game's bold font stands in for those.
 */
final class CardFonts {

    private CardFonts() {
    }

    /** Before the first page is made. */
    static void add() {
        if (SharedLibraryLoader.os != Os.Linux) {
            return;
        }
        try {
            // loads what FontConfigManager needs
            PrismFontFactory.getFontFactory();
            FontConfigFont regular = font("noto_sans_jp", "Noto Sans JP", "Regular");
            FontConfigFont bold = font("noto_sans_jp_bold", "Noto Sans JP", "Bold");
            // the font of the game's menus: Korean and simplified Chinese too, but Japanese in Chinese shapes
            FontConfigFont rest = font("droid_sans", "Droid Sans Fallback", "Regular");
            String language = Locale.getDefault().getLanguage();
            boolean otherShapes = language.equals("zh") || language.equals("ko");

            for (String family : new String[]{"sans", "serif"}) {
                for (int style = 0; style < 4; style++) {
                    boolean isBold = (style & 1) != 0;
                    FcCompFont fonts = FontConfigManager.getFontConfigFont(family, isBold, (style & 2) != 0);
                    if (fonts == null || fonts.firstFont == null || fonts.allFonts == null) {
                        return;
                    }
                    List<FontConfigFont> all = new ArrayList<>(Arrays.asList(fonts.allFonts));
                    if (isBold && isVariable(fonts.firstFont.fontFile)) {
                        fonts.firstFont = bold;
                        all.add(0, bold);
                    } else {
                        all.add(otherShapes ? all.size() : Math.min(1, all.size()), isBold ? bold : regular);
                    }
                    all.add(rest);
                    fonts.allFonts = all.toArray(new FontConfigFont[0]);
                }
            }
        } catch (IOException | RuntimeException | LinkageError e) {
            System.err.println("[anki] can't add fonts for cards: " + e);
        }
    }

    /** Whether the file has several weights in one: those have an "fvar" table. */
    private static boolean isVariable(String file) throws IOException {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(file)))) {
            in.readInt();
            int tables = in.readUnsignedShort();
            in.skipBytes(6);
            for (int i = 0; i < tables; i++) {
                if (in.readInt() == 0x66766172) {
                    return true;
                }
                in.skipBytes(12);
            }
            return false;
        }
    }

    private static FontConfigFont font(String asset, String family, String style) throws IOException {
        // JavaFX wants a file, and the game's are packed
        File file = File.createTempFile("cram-" + asset, ".ttf");
        file.deleteOnExit();
        Gdx.files.internal("fonts/" + asset + ".ttf").copyTo(new FileHandle(file));
        FontConfigFont font = new FontConfigFont();
        font.familyName = family;
        font.styleStr = style;
        font.fullName = family + " " + style;
        font.fontFile = file.getPath();
        return font;
    }
}
