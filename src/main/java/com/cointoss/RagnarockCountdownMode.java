package com.cointoss;

import java.util.Locale;

/** Mutually exclusive Ragnarock casting countdown modes. */
public enum RagnarockCountdownMode {
	/** Start a single 3s countdown from the first {@code CASTING IN 3s}. */
	FIRST_3S("first3"),
	/** Start the millisecond countdown only on {@code CASTING IN 1s}. */
	ONE_SECOND("one"),
	/** Reset a 1s countdown on every {@code CASTING IN} second (lever click fallback). */
	EACH_SECOND("each");

	public static final String DEFAULT_KEY = "each";
	private static final RagnarockCountdownMode[] VALUES = values();

	private final String key;

	RagnarockCountdownMode(String key) {
		this.key = key;
	}

	public String key() {
		return key;
	}

	/** Resolves a stored key, falling back to the default mode. */
	public static RagnarockCountdownMode parse(String raw) {
		if (raw != null) {
			String k = raw.trim().toLowerCase(Locale.ROOT);
			for (RagnarockCountdownMode m : VALUES) {
				if (m.key.equals(k) || m.name().equalsIgnoreCase(k)) return m;
			}
		}
		return EACH_SECOND;
	}
}
