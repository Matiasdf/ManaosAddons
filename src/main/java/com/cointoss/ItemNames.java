package com.cointoss;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Shared item-name cleanup and normalization helpers (no prices involved). */
public final class ItemNames {
	private ItemNames() {}

	/**
	 * Removes Hypixel's private-use / symbol glyphs (for example the custom icon
	 * before some item names) and formatting control characters.
	 */
	public static String stripGlyphs(String value) {
		if (value == null) return "";
		return value
				.replaceAll("[\\uE000-\\uF8FF\\u0000-\\u001F\\u007F]", " ")
				.replaceAll("[\\p{So}\\p{Cf}]", " ")
				.replace('\u00A0', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}

	/**
	 * Removes every "Enchanted Book" wrapper, keeping just the enchant name.
	 * Supports "Enchanted Book (X)", "[X]", "{X}", "Enchanted Book: X",
	 * "Enchanted Book - X", "Enchanted Book X" and "X Enchanted Book".
	 */
	public static String unwrapEnchantedBook(String value) {
		if (value == null) return "";
		String s = stripGlyphs(value);
		if (s.isEmpty()) return "";
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.startsWith("enchanted book")) {
			// Do not touch unrelated names such as "Enchanted Booklet".
			if (s.length() > 14 && Character.isLetterOrDigit(s.charAt(14))) return s;
			String rest = s.substring(14).trim();
			rest = rest.replaceFirst("^[:\\-\\u2013\\u2014]+\\s*", "").trim();
			String quantity = "";
			Matcher qm = Pattern.compile("(?i)(\\s+x\\d{1,4}\\s*[.!]*)$").matcher(rest);
			if (qm.find()) {
				quantity = qm.group(1);
				rest = rest.substring(0, qm.start()).trim();
			}
			if (rest.length() >= 2) {
				char first = rest.charAt(0);
				char last = rest.charAt(rest.length() - 1);
				if ((first == '(' && last == ')') || (first == '[' && last == ']') || (first == '{' && last == '}')) {
					String inner = rest.substring(1, rest.length() - 1).trim();
					if (!inner.isEmpty()) return inner + quantity;
				}
			}
			if (!rest.isEmpty()) return rest + quantity;
			return s;
		}
		Matcher suffix = Pattern.compile("(?i)^(.*?)\\s+enchanted\\s+book$").matcher(s);
		if (suffix.matches()) {
			String prefix = suffix.group(1).replaceFirst("[:\\-\\u2013\\u2014]+\\s*$", "").trim();
			if (!prefix.isEmpty()) return prefix;
		}
		return s;
	}

	/**
	 * Clean display/parse form of an item name: no Hypixel glyphs, no
	 * "Enchanted Book" wrapper and no leading/trailing junk. Keeps stack
	 * quantities such as {@code x2} because callers strip them only when needed.
	 */
	public static String cleanItemName(String value) {
		if (value == null) return "";
		String s = stripGlyphs(value);
		if (s.isEmpty()) return "";
		s = s.replaceAll("(?i)[\\u00A7&][0-9a-fk-or]", " ");
		s = unwrapEnchantedBook(s);
		s = s.replaceAll("\\s+", " ").trim();
		s = s.replaceAll("^[^\\p{L}\\p{N}]+", "").replaceAll("[^\\p{L}\\p{N}]+$", "").trim();
		return s;
	}

	/** Normalizes an item name for catalog/config comparisons. */
	public static String normalizeKey(String name) {
		if (name == null) return "";
		String unwrapped = unwrapEnchantedBook(name);
		String s = unwrapped.toLowerCase(Locale.ROOT).replace('\u00A0', ' ').replaceAll("[^a-z0-9]+", " ").trim();
		s = s.replaceAll("\\b1\\b$", "i");
		s = s.replaceAll("\\b2\\b$", "ii");
		s = s.replaceAll("\\b3\\b$", "iii");
		s = s.replaceAll("\\b4\\b$", "iv");
		s = s.replaceAll("\\b5\\b$", "v");
		s = s.replaceAll("\\b6\\b$", "vi");
		s = s.replaceAll("\\b7\\b$", "vii");
		return s;
	}
}
