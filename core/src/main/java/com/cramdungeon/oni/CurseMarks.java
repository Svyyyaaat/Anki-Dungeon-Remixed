package com.cramdungeon.oni;

import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.watabou.utils.Bundle;

import java.util.EnumMap;
import java.util.Iterator;
import java.util.Map;

/** Which curses an enemy had lately: the same one does nothing to it again for a while. */
public class CurseMarks extends Buff {

    public static final int TURNS = 20;

    private final EnumMap<BallCurse, Float> left = new EnumMap<>(BallCurse.class);

    {
        revivePersists = true;
    }

    /** Turns until {@code curse} works on {@code ch} again, 0 if it does now. */
    public static int left(Char ch, BallCurse curse) {
        CurseMarks marks = ch == null ? null : ch.buff(CurseMarks.class);
        Float turns = marks == null ? null : marks.left.get(curse);
        return turns == null ? 0 : (int) Math.ceil(turns);
    }

    public static void mark(Char ch, BallCurse curse, float turns) {
        CurseMarks marks = Buff.affect(ch, CurseMarks.class);
        marks.left.put(curse, turns);
    }

    @Override
    public boolean act() {
        for (Iterator<Map.Entry<BallCurse, Float>> it = left.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<BallCurse, Float> entry = it.next();
            if (entry.getValue() <= TICK) {
                it.remove();
            } else {
                entry.setValue(entry.getValue() - TICK);
            }
        }
        if (left.isEmpty()) {
            detach();
        }
        spend(TICK);
        return true;
    }

    private static final String CURSES = "curses";
    private static final String LEFT = "left";

    @Override
    public void storeInBundle(Bundle bundle) {
        super.storeInBundle(bundle);
        float[] turns = new float[left.size()];
        int i = 0;
        for (float t : left.values()) {
            turns[i++] = t;
        }
        bundle.put(CURSES, BallCurse.names(left.keySet()));
        bundle.put(LEFT, turns);
    }

    @Override
    public void restoreFromBundle(Bundle bundle) {
        super.restoreFromBundle(bundle);
        left.clear();
        String[] names = bundle.getStringArray(CURSES);
        float[] turns = bundle.getFloatArray(LEFT);
        for (int i = 0; names != null && turns != null && i < Math.min(names.length, turns.length); i++) {
            BallCurse curse = BallCurse.fromName(names[i]);
            if (curse != null) left.put(curse, turns[i]);
        }
    }
}
