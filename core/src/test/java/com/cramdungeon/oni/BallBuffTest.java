package com.cramdungeon.oni;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.cramdungeon.CheckResult;

import org.junit.Test;

public class BallBuffTest {

    @Test
    public void answersDecideWhetherTheBallCursesHer() {
        for (int i = 0; i < 1000; i++) {
            assertTrue(BallBuff.safe(new CheckResult(false, true, 0.5f)));
            assertFalse(BallBuff.safe(new CheckResult(false, false, 0f)));
            assertTrue(BallBuff.safe(CheckResult.NEW_CARD));
        }
    }

    @Test
    public void withoutCardsItCursesHerOneInTenTimes() {
        final int times = 200_000;
        int cursed = 0;
        for (int i = 0; i < times; i++) {
            if (!BallBuff.safe(CheckResult.SKIPPED)) cursed++;
        }
        // it's only asked in some of the pickups
        assertEquals(0.1f, BallBuff.ASKS * cursed / times, 0.005f);
    }
}
