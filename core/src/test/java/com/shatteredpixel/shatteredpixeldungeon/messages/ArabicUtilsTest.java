package com.shatteredpixel.shatteredpixeldungeon.messages;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ArabicUtilsTest {

    /** Words are reversed, but the marks around what's highlighted stay in order. */
    @Test
    public void highlightsStayAroundTheirWords() {
        String word = "\u0648\u062D\u0634";
        String shown = ArabicUtils.convertTextBlockForDisplay(word);

        assertEquals("_" + shown + " " + shown + "_ " + shown,
                ArabicUtils.convertTextBlockForDisplay("_" + word + " " + word + "_ " + word));
        assertEquals("_" + shown + "_.",
                ArabicUtils.convertTextBlockForDisplay("_" + word + "_."));
    }
}
