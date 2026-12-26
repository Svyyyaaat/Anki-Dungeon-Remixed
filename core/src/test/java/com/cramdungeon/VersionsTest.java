package com.cramdungeon;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.shatteredpixel.shatteredpixeldungeon.services.updates.Versions;

import org.junit.Test;

public class VersionsTest {

    @Test
    public void higherNumbersAreNewer() {
        assertTrue(Versions.isNewer("v4.0.5", "4.0.4"));
        assertTrue(Versions.isNewer("v4.0.10", "4.0.9-INDEV"));
        assertTrue(Versions.isNewer("v4.1", "4.0.9"));
        assertTrue(Versions.isNewer("5", "4.9.9"));
        assertTrue(Versions.isNewer("4.1.0.apk", "4.0.4"));
    }

    @Test
    public void theSameOrAnOlderOneIsNot() {
        assertFalse(Versions.isNewer("v4.0.4", "4.0.4-INDEV"));
        assertFalse(Versions.isNewer("v4.0.4-cram.86", "4.0.4"));
        assertFalse(Versions.isNewer("v4.1.0", "4.1"));
        assertFalse(Versions.isNewer("v3.9.9", "4.0.0"));
    }

    @Test
    public void whatIsNoVersionIsNeverNewer() {
        assertFalse(Versions.isNewer("latest", "4.0.4"));
        assertFalse(Versions.isNewer("v9.9.9", "???"));
        assertFalse(Versions.isNewer(null, "4.0.4"));
        assertNull(Versions.numbers(""));
        assertEquals("4.0.4", Versions.numbers("v4.0.4-INDEV"));
    }
}
