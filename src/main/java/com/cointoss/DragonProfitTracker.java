package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.regex.Pattern;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tracks Ender Dragon drops (Aspect of the Dragons, Dragon Horn/Claw/Scale,
 * dragon fragments/armor, Ender Dragon pets, etc.) and how many were obtained
 * ("dropped"/duplicated) or deleted.
 *
 * <p>Detection always comes from the chat result lines
 * {@code JACKPOT! You just DOUBLED a ...} (dropped) and
 * {@code WOMP WOMP! You just DELETED a ...} (deleted). The totals are kept per
 * scope: {@code SESSION} lives in memory, {@code TOTAL} is persisted in
 * {@code config/cointoss/dragon_profit.txt}.
 */
public final class DragonProfitTracker {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-orx]");
	private static final Pattern LEVEL_PREFIX = Pattern.compile("(?i)^\\[\\s*lvl\\s*\\d+\\s*\\]\\s*");
	private static final Pattern QUANTITY_SUFFIX = Pattern.compile("(?i)\\s*x\\d{1,4}\\s*[.!]*$");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");
	private static final Pattern DRAGON_DOWN = Pattern.compile(
			"^(?:[A-Za-z]+\\s+)+DRAGON\\s+DOWN!?$", Pattern.CASE_INSENSITIVE);

	public enum Scope { SESSION, TOTAL }

	private static final Map<String, Entry> TOTAL = new LinkedHashMap<>();
	private static final Map<String, Entry> SESSION = new LinkedHashMap<>();
	private static int totalDragonsDown;
	private static int sessionDragonsDown;
	private static List<Entry> totalCache;
	private static List<Entry> sessionCache;
	private static Path file;

	private static final Map<String, String> CANONICAL_BY_KEY = new HashMap<>();
	private static final Set<String> DRAGON_ITEMS = new HashSet<>();

	public record Entry(String name, int dropped, int deleted, int color) {
		public int total() { return dropped + deleted; }

		public int droppedPercent() {
			int t = total();
			return t == 0 ? 0 : Math.round(dropped * 100f / t);
		}

		public int deletedPercent() {
			int t = total();
			return t == 0 ? 0 : (100 - droppedPercent());
		}
	}

	static {
		// Real Ender Dragon loot plus the dragon-specific items from the End catalog.
		String[] drops = {
				"Aspect of the Dragons",
				"Dragon Horn", "Dragon Scale", "Dragon Claw",
				"Protector Dragon Fragment", "Old Dragon Fragment", "Wise Dragon Fragment",
				"Unstable Dragon Fragment", "Young Dragon Fragment", "Strong Dragon Fragment",
				"Superior Dragon Fragment", "Dragon Fragment",
				"Protector Dragon Helmet", "Protector Dragon Chestplate", "Protector Dragon Leggings", "Protector Dragon Boots",
				"Old Dragon Helmet", "Old Dragon Chestplate", "Old Dragon Leggings", "Old Dragon Boots",
				"Wise Dragon Helmet", "Wise Dragon Chestplate", "Wise Dragon Leggings", "Wise Dragon Boots",
				"Unstable Dragon Helmet", "Unstable Dragon Chestplate", "Unstable Dragon Leggings", "Unstable Dragon Boots",
				"Young Dragon Helmet", "Young Dragon Chestplate", "Young Dragon Leggings", "Young Dragon Boots",
				"Strong Dragon Helmet", "Strong Dragon Chestplate", "Strong Dragon Leggings", "Strong Dragon Boots",
				"Superior Dragon Helmet", "Superior Dragon Chestplate", "Superior Dragon Leggings", "Superior Dragon Boots",
				"Epic Ender Dragon", "Legendary Ender Dragon", "Ender Dragon",
				"Pearlescent Dye", "Power VII", "Protection VII", "Tier Boost Core",
				"Travel Scroll to Dragon's Nest"
		};
		for (String name : drops) {
			String key = normalize(name);
			if (key.isEmpty()) continue;
			CANONICAL_BY_KEY.put(key, name);
			DRAGON_ITEMS.add(name);
		}
	}

	private DragonProfitTracker() {}

	/** Loads the saved dragon history (TOTAL scope). */
	public static void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("dragon_profit.txt");
			if (Files.exists(file)) {
				load();
			}
		} catch (Exception exception) {
			LOGGER.warn("Could not read the dragon profit history", exception);
		}
	}

	public static Scope activeScope() {
		return "SESSION".equalsIgnoreCase(Config.lastDragonProfitScope) ? Scope.SESSION : Scope.TOTAL;
	}

	/** Called by ChatFilter for every non-animated GAME message (before it is hidden). */
	public static void onChatCoinMessage(String plain, Component original) {
		try {
			if (plain == null || plain.isEmpty()) return;
			if (isDragonDownMessage(plain)) {
				recordDragonDown();
				return;
			}
			boolean dropped;
			String marker;
			if (matchesMarker(plain, "JACKPOT!")) {
				dropped = true;
				marker = "JACKPOT!";
			} else if (matchesMarker(plain, "WOMP WOMP!")) {
				dropped = false;
				marker = "WOMP WOMP!";
			} else {
				return;
			}
			String item = ChatFilter.extractItemName(plain, marker, original);
			String canonical = canonicalDragonName(item, null);
			if (canonical == null) return;
			ChatFormatting color = ChatFilter.rarityColor(item, original);
			int argb = Rarity.argb(color != null ? color : Rarity.color(canonical), 1f);
			recordCountInternal(dropped, canonical, 1, argb);
		} catch (Throwable ignored) {
		}
	}

	/** Records an animated coinflip result (called when the result lands on screen). */
	public static void recordResult(ChatFilter.Result result) {
		try {
			if (result == null) return;
			String canonical = canonicalDragonName(result.item(), result.color());
			if (canonical == null) {
				canonical = canonicalDragonName(result.item(), null);
			}
			if (canonical == null) return;
			ChatFormatting color = result.color() != null ? result.color() : Rarity.color(canonical);
			int argb = Rarity.argb(color, 1f);
			recordCountInternal(result.win(), canonical, 1, argb);
		} catch (Throwable ignored) {
		}
	}

	/** True for chat lines such as {@code YOUNG DRAGON DOWN!}. */
	public static boolean isDragonDownMessage(String plain) {
		if (plain == null) return false;
		String s = FORMATTING_CODE.matcher(plain).replaceAll("")
				.replace('\u00A0', ' ')
				.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
				.trim();
		if (s.isEmpty()) return false;
		return DRAGON_DOWN.matcher(s).matches();
	}

	/** Adds +1 to the dragon-down counter in session and total history. */
	public static synchronized void recordDragonDown() {
		sessionDragonsDown++;
		totalDragonsDown++;
		save();
	}

	/** Dragon-down count for the active scope. */
	public static synchronized int dragonsDown() {
		return dragonsDown(activeScope());
	}

	/** Dragon-down count for the requested scope. */
	public static synchronized int dragonsDown(Scope scope) {
		return scope == Scope.SESSION ? sessionDragonsDown : totalDragonsDown;
	}

	/** Adds one chat event directly (also useful for tests). */
	public static void recordChat(boolean dropped, String itemName) {
		String canonical = canonicalDragonName(itemName, null);
		if (canonical == null) return;
		recordCountInternal(dropped, canonical, 1, Rarity.argb(canonical, 1f));
	}

	/** Maps a raw item name (chat or inventory) to its canonical dragon drop name, or null. */
	public static String canonicalDragonName(String raw, ChatFormatting colorHint) {
		if (raw == null) return null;
		String plain = FORMATTING_CODE.matcher(raw).replaceAll("");
		plain = plain.replace('\u00A0', ' ').trim();
		plain = LEVEL_PREFIX.matcher(plain).replaceFirst("").trim();
		plain = QUANTITY_SUFFIX.matcher(plain).replaceFirst("").trim();
		if (plain.isEmpty()) return null;
		String key = normalize(plain);
		if (key.isEmpty()) return null;
		if (key.equals("ender dragon")) {
			if (colorHint == ChatFormatting.GOLD) return "Legendary Ender Dragon";
			if (colorHint == ChatFormatting.DARK_PURPLE) return "Epic Ender Dragon";
			return "Ender Dragon";
		}
		return CANONICAL_BY_KEY.get(key);
	}

	public static boolean isDragonName(String raw) {
		return canonicalDragonName(raw, null) != null;
	}

	/** Records one or more events for a canonical dragon item. */
	public static synchronized void recordCount(boolean dropped, String itemName, int amount, int color) {
		String canonical = canonicalDragonName(itemName, null);
		if (canonical == null) return;
		recordCountInternal(dropped, canonical, Math.max(1, amount), color);
	}

	private static void recordCountInternal(boolean dropped, String canonical, int amount, int color) {
		int rgb = color;
		if (rgb == 0 || (rgb & 0x00FFFFFF) == 0x00FFFFFF) {
			rgb = Rarity.argb(canonical, 1f);
		}
		String key = normalize(canonical);
		if (key.isEmpty()) return;
		int qty = Math.max(1, amount);
		putEntry(SESSION, key, canonical, dropped, qty, rgb);
		putEntry(TOTAL, key, canonical, dropped, qty, rgb);
		sessionCache = null;
		totalCache = null;
		save();
	}

	private static void putEntry(Map<String, Entry> map, String key, String canonical,
			boolean dropped, int amount, int rgb) {
		Entry old = map.get(key);
		if (old == null) {
			map.put(key, new Entry(canonical, dropped ? amount : 0, dropped ? 0 : amount, rgb));
		} else {
			map.put(key, new Entry(old.name(),
					old.dropped() + (dropped ? amount : 0),
					old.deleted() + (dropped ? 0 : amount),
					rgb));
		}
	}

	public static synchronized List<Entry> list() {
		return list(activeScope());
	}

	public static synchronized List<Entry> list(Scope scope) {
		if (scope == Scope.SESSION) {
			if (sessionCache == null) sessionCache = sorted(SESSION);
			return sessionCache;
		}
		if (totalCache == null) totalCache = sorted(TOTAL);
		return totalCache;
	}

	private static List<Entry> sorted(Map<String, Entry> src) {
		List<Entry> out = new ArrayList<>(src.values());
		out.sort(Comparator.comparingInt((Entry e) -> priorityRank(e.name()))
				.thenComparing(Comparator.comparingInt(Entry::total).reversed())
				.thenComparing(Comparator.comparingInt((Entry e) -> Rarity.rank(e.name())).reversed())
				.thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
		return Collections.unmodifiableList(out);
	}

	/**
	 * Fixed display priority for the main dragon drops: dyes first, then the
	 * Ender Dragon pets, Power VII and Dragon Claw; every other drop follows.
	 */
	static int priorityRank(String name) {
		if (name == null) return 6;
		return switch (name.toLowerCase(Locale.ROOT).trim()) {
			case "pearlescent dye", "dyes" -> 1;
			case "legendary ender dragon" -> 2;
			case "epic ender dragon" -> 3;
			case "power vii" -> 4;
			case "dragon claw" -> 5;
			default -> 6;
		};
	}

	public static synchronized int totalDropped() {
		return totalDropped(activeScope());
	}

	public static synchronized int totalDropped(Scope scope) {
		int total = 0;
		for (Entry e : mapFor(scope).values()) total += e.dropped();
		return total;
	}

	public static synchronized int totalDeleted() {
		return totalDeleted(activeScope());
	}

	public static synchronized int totalDeleted(Scope scope) {
		int total = 0;
		for (Entry e : mapFor(scope).values()) total += e.deleted();
		return total;
	}

	private static Map<String, Entry> mapFor(Scope scope) {
		return scope == Scope.SESSION ? SESSION : TOTAL;
	}

	public static synchronized void clear() {
		clear(activeScope());
	}

	/** Clears the selected scope (SESSION only clears memory; TOTAL also clears the file). */
	public static synchronized void clear(Scope scope) {
		if (scope == Scope.SESSION) {
			SESSION.clear();
			sessionDragonsDown = 0;
			sessionCache = null;
			return;
		}
		TOTAL.clear();
		totalDragonsDown = 0;
		totalCache = null;
		save();
	}

	static void clearForTests() {
		SESSION.clear();
		TOTAL.clear();
		sessionDragonsDown = 0;
		totalDragonsDown = 0;
		sessionCache = null;
		totalCache = null;
	}

	private static boolean matchesMarker(String plain, String marker) {
		if (plain == null || marker == null) return false;
		String s = FORMATTING_CODE.matcher(plain).replaceAll("")
				.replace('\u00A0', ' ')
				.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
				.replaceAll("\\s+", " ")
				.trim()
				.toLowerCase(Locale.ROOT);
		return s.startsWith(marker.toLowerCase(Locale.ROOT));
	}

	private static String normalize(String value) {
		if (value == null) return "";
		return WHITESPACE.matcher(value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " "))
				.replaceAll(" ").trim();
	}

	private static String cleanDisplayName(String raw) {
		if (raw == null) return "";
		String s = FORMATTING_CODE.matcher(raw).replaceAll("").trim();
		s = QUANTITY_SUFFIX.matcher(s).replaceFirst("").trim();
		return WHITESPACE.matcher(s).replaceAll(" ");
	}

	private static void load() {
		try {
			TOTAL.clear();
			totalDragonsDown = 0;
			totalCache = null;
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String t = line.trim();
				if (t.isEmpty()) continue;
				if (t.startsWith("#dragons")) {
					String[] meta = t.split("\\t", -1);
					if (meta.length >= 2) totalDragonsDown = parseInt(meta[1]);
					continue;
				}
				if (t.startsWith("#")) continue;
				String[] parts = t.split("\\t", -1);
				if (parts.length < 3) continue;
				String name = cleanDisplayName(parts[0]);
				String canonical = canonicalDragonName(name, null);
				if (canonical == null) canonical = name;
				if (canonical == null || canonical.isEmpty()) continue;
				int dropped = parseInt(parts[1]);
				int deleted = parseInt(parts[2]);
				int color = parts.length >= 4 ? parseColor(parts[3]) : Rarity.argb(canonical, 1f);
				String key = normalize(canonical);
				Entry old = TOTAL.get(key);
				if (old != null) {
					dropped += old.dropped();
					deleted += old.deleted();
				}
				TOTAL.put(key, new Entry(canonical, dropped, deleted, color));
			}
		} catch (Exception exception) {
			LOGGER.warn("Could not load the dragon profit history", exception);
		}
	}

	private static void save() {
		if (file == null) return;
		Path tmp = null;
		try {
			StringBuilder out = new StringBuilder("# Manaos Addons / Dragon Profit Tracker (local)\n");
			out.append("#dragons\t").append(totalDragonsDown).append('\n');
			for (Entry e : TOTAL.values()) {
				out.append(e.name()).append('\t').append(e.dropped()).append('\t')
						.append(e.deleted()).append('\t')
						.append(String.format(Locale.ROOT, "%08X", e.color())).append('\n');
			}
			if (file.getParent() != null) Files.createDirectories(file.getParent());
			tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, out.toString(), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException ignored) {
				Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
			}
			tmp = null;
		} catch (IOException exception) {
			LOGGER.warn("Could not save the dragon profit history", exception);
		} finally {
			if (tmp != null) {
				try { Files.deleteIfExists(tmp); } catch (IOException ignored) {}
			}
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
