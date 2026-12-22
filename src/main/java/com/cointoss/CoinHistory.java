package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Local, persistent history of every 50/50 result (doubled / deleted).
 * Stored in {@code config/cointoss/history.txt}. Nothing is sent to the server.
 */
public final class CoinHistory {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	// "Total" is persisted to disk. "Session" lives only in memory (since game launch).
	private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
	private static final Map<String, Entry> SESSION = new LinkedHashMap<>();
	// Cached sorted snapshots: the menu renders every frame, so it must not sort thousands of items.
	private static List<Entry> totalCache;
	private static List<Entry> sessionCache;
	private static Path file;

	public enum Scope { SESSION, TOTAL }

	/** One item, with how many times it was doubled and deleted. */
	public record Entry(String name, int duplicated, int deleted, int color) {
		public int total() { return duplicated + deleted; }

		public int duplicatePercent() {
			int t = total();
			return t == 0 ? 0 : Math.round(duplicated * 100f / t);
		}

		public int deletePercent() {
			int t = total();
			return t == 0 ? 0 : (100 - duplicatePercent());
		}
	}

	private CoinHistory() {
	}

	/** Creates/reads the history file. */
	public static void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("history.txt");
			if (Files.exists(file)) {
				load();
			}
		} catch (Exception exception) {
			LOGGER.warn("Could not read the coin history", exception);
		}
	}

	/** Records one detected result (updates session + total). */
	public static synchronized void record(boolean win, String itemName, int color) {
		String display = cleanName(itemName);
		if (display.isEmpty()) {
			return;
		}

		String key = normalize(display);
		int rgb = color;
		if (rgb == 0 || (rgb & 0x00FFFFFF) == 0x00FFFFFF) {
			int rarity = Rarity.argb(display, 1f);
			if (rgb == 0 || (rarity & 0x00FFFFFF) != 0x00FFFFFF) rgb = rarity;
		}
		if (rgb == 0) rgb = Rarity.argb(display, 1f);
		recordInto(SESSION, key, display, win, rgb);
		recordInto(ENTRIES, key, display, win, rgb);
		totalCache = null;
		sessionCache = null;
		save();
	}

	private static void recordInto(Map<String, Entry> map, String key, String display, boolean win, int rgb) {
		Entry old = map.get(key);
		if (old == null) {
			map.put(key, new Entry(display, win ? 1 : 0, win ? 0 : 1, rgb));
		} else {
			map.put(key, new Entry(old.name(),
					old.duplicated() + (win ? 1 : 0),
					old.deleted() + (win ? 0 : 1),
					rgb));
		}
	}

	/** Sorted snapshot, cached so the menu never sorts on every frame. */
	public static synchronized List<Entry> list(Scope scope) {
		if (scope == Scope.SESSION) {
			if (sessionCache == null) sessionCache = sorted(SESSION);
			return sessionCache;
		}
		if (totalCache == null) totalCache = sorted(ENTRIES);
		return totalCache;
	}

	private static List<Entry> sorted(Map<String, Entry> src) {
		List<Entry> out = new ArrayList<>(src.values());
		out.sort(Comparator.comparingInt(Entry::total).reversed()
				.thenComparing(Comparator.comparingInt((Entry e) -> Rarity.rank(e.name())).reversed())
				.thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
		return java.util.Collections.unmodifiableList(out);
	}

	/** Removes a single item entry (all counts) from the selected scope. */
	public static synchronized void remove(Scope scope, String itemName) {
		String key = normalize(cleanName(itemName));
		if (key.isEmpty()) return;
		if (scope == Scope.SESSION) {
			if (SESSION.remove(key) != null) sessionCache = null;
		} else {
			if (ENTRIES.remove(key) != null) {
				totalCache = null;
				save();
			}
		}
	}

	/** Adds one manual count to an item in the selected scope. */
	public static synchronized void addOne(Scope scope, String itemName, boolean duplicated) {
		String display = cleanName(itemName);
		String key = normalize(display);
		if (key.isEmpty()) return;
		Map<String, Entry> map = (scope == Scope.SESSION) ? SESSION : ENTRIES;
		Entry old = map.get(key);
		if (old == null) {
			map.put(key, new Entry(display, duplicated ? 1 : 0, duplicated ? 0 : 1, Rarity.argb(display, 1f)));
		} else {
			map.put(key, new Entry(old.name(),
					old.duplicated() + (duplicated ? 1 : 0),
					old.deleted() + (duplicated ? 0 : 1),
					old.color()));
		}
		if (scope == Scope.SESSION) sessionCache = null; else { totalCache = null; save(); }
	}

	/** Removes one manual count from an item in the selected scope. */
	public static synchronized void removeOne(Scope scope, String itemName, boolean duplicated) {
		String key = normalize(cleanName(itemName));
		if (key.isEmpty()) return;
		Map<String, Entry> map = (scope == Scope.SESSION) ? SESSION : ENTRIES;
		Entry old = map.get(key);
		if (old == null) return;
		int dup = old.duplicated();
		int del = old.deleted();
		if (duplicated) {
			if (dup > 0) dup--;
		} else {
			if (del > 0) del--;
		}
		if (dup + del <= 0) {
			map.remove(key);
		} else {
			map.put(key, new Entry(old.name(), dup, del, old.color()));
		}
		if (scope == Scope.SESSION) sessionCache = null; else { totalCache = null; save(); }
	}

	/** Clears the selected scope (SESSION only clears memory; TOTAL also clears the file). */
	public static synchronized void clear(Scope scope) {
		if (scope == Scope.SESSION) {
			SESSION.clear();
			sessionCache = null;
		} else {
			ENTRIES.clear();
			totalCache = null;
			save();
		}
	}

	private static String cleanName(String raw) {
		if (raw == null) {
			return "";
		}
		String s = raw.trim().replaceAll("(?i)\\s*x\\d{1,4}\\s*[.!]*$", "").trim();
		if (s.isEmpty()) return "";
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.startsWith("enchanted book") || lower.endsWith(" enchanted book")) {
			s = ItemNames.unwrapEnchantedBook(s).trim();
		}
		s = s.replaceAll("(?i)\\s*x\\d{1,4}\\s*[.!]*$", "").trim();
		return s;
	}

	private static String normalize(String value) {
		return value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
	}

	private static void load() {
		boolean changed = false;
		try {
			ENTRIES.clear();
			totalCache = null;
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String t = line.trim();
				if (t.isEmpty() || t.startsWith("#")) {
					continue;
				}
				String[] parts = t.split("\\t", -1);
				if (parts.length < 3) {
					continue;
				}
				String rawName = parts[0].trim();
				String name = cleanName(rawName);
				if (name.isEmpty()) {
					continue;
				}
				boolean renamed = !name.equals(rawName);
				int dup = parseInt(parts[1]);
				int del = parseInt(parts[2]);
				int color = parts.length >= 4 ? parseColor(parts[3]) : Rarity.argb(name, 1f);
				// Renamed legacy entries (e.g. "Enchanted Book (Flash I)") inherit the current rarity colour.
				if (renamed && Rarity.knownColor(name) != null) {
					int rc = Rarity.argb(name, 1f);
					if (rc != color) {
						color = rc;
						changed = true;
					}
				}
				// Self-heal old white/unknown entries using current rarity map.
				if (color == 0 || (color & 0x00FFFFFF) == 0x00FFFFFF) {
					int rc = Rarity.argb(name, 1f);
					if ((rc & 0x00FFFFFF) != 0x00FFFFFF || color == 0) {
						if (rc != color) changed = true;
						color = rc;
					}
				}
				String key = normalize(name);
				Entry old = ENTRIES.get(key);
				if (old != null) {
					// Merge legacy/duplicate spellings into a single entry.
					dup += old.duplicated();
					del += old.deleted();
					if ((color & 0x00FFFFFF) == 0x00FFFFFF && (old.color() & 0x00FFFFFF) != 0x00FFFFFF) {
						color = old.color();
					}
					changed = true;
				}
				if (renamed) changed = true;
				ENTRIES.put(key, new Entry(name, dup, del, color));
			}
		} catch (IOException exception) {
			LOGGER.warn("Could not load the coin history", exception);
		}
		if (changed) save();
	}

	private static void save() {
		if (file == null) {
			return;
		}
		try {
			StringBuilder out = new StringBuilder("# Manaos Addons / historial de 50/50 (local)\n");
			for (Entry e : ENTRIES.values()) {
				out.append(e.name()).append('\t').append(e.duplicated()).append('\t')
						.append(e.deleted()).append('\t')
						.append(String.format(Locale.ROOT, "%08X", e.color())).append('\n');
			}
			Files.writeString(file, out.toString(), StandardCharsets.UTF_8);
		} catch (IOException exception) {
			LOGGER.warn("Could not save the coin history", exception);
		}
	}

	private static int parseInt(String value) {
		try {
			return Math.max(0, Integer.parseInt(value.trim()));
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}

	private static int parseColor(String value) {
		try {
			return (int) Long.parseLong(value.trim(), 16);
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}
}
