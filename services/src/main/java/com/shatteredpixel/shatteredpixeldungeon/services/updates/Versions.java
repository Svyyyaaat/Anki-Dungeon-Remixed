package com.shatteredpixel.shatteredpixeldungeon.services.updates;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Compares version names like "4.0.5", "v4.0.5" or "4.0.5-INDEV"; what follows the numbers doesn't count. */
public final class Versions {

	private static final Pattern NUMBERS = Pattern.compile("^v?(\\d+(?:\\.\\d+)*)");

	private Versions() {
	}

	/** Only the numbers of it, or null if it doesn't start with any. */
	public static String numbers( String version ){
		Matcher m = version == null ? null : NUMBERS.matcher(version);
		return m != null && m.find() ? m.group(1) : null;
	}

	/** Never true if one of the two isn't a version. */
	public static boolean isNewer( String version, String than ){
		String a = numbers(version), b = numbers(than);
		if (a == null || b == null) return false;
		String[] left = a.split("\\."), right = b.split("\\.");
		for (int i = 0; i < Math.max(left.length, right.length); i++){
			int l = i < left.length ? Integer.parseInt(left[i]) : 0;
			int r = i < right.length ? Integer.parseInt(right[i]) : 0;
			if (l != r) return l > r;
		}
		return false;
	}

}
