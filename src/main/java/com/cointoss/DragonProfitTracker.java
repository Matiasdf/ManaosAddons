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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tracks Ender Dragon drops and summoned dragon kills.
 *
 * <p>Archfiend Helmet ON keeps the original chat-based detection
 * ({@code JACKPOT!}/{@code WOMP WOMP!}) with duplicated/deleted counters.
 * Archfiend Helmet OFF uses a separate inventory tracker that detects dragon
 * items entering the player's inventory by item name. Both trackers keep their
 * own SESSION memory and persisted TOTAL history.
 */
public final class DragonProfitTracker {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-orx]");
	private static final Pattern LEVEL_PREFIX = Pattern.compile("(?i)^\\[\\s*lvl\\s*\\d+\\s*\\]\\s*");
	private static final Pattern QUANTITY_SUFFIX = Pattern.compile("(?i)\\s*x\\d{1,4}\\s*[.!]*$");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");
	private static final Pattern DRAGON_DOWN = Pattern.compile(
			"^(?:[A-Za-z]+\\s+)*DRAGON\\s+DOWN!?$", Pattern.CASE_INSENSITIVE);
	private static final Pattern DRAGON_DOWN_PARTS = Pattern.compile(
			"^(.+?)\\s+DRAGON\\s+DOWN!?$", Pattern.CASE_INSENSITIVE);
	public static final String SLEEPING_EYES_MESSAGE =
			"Your Sleeping Eyes have been awoken by the magic of the Dragon. They are now Remnants of the Eye!";

	public enum Scope { SESSION, TOTAL }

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

	/** One independent tracker (chat/Archfiend ON or inventory/Archfiend OFF). */
	private static final class TrackerData {
		final Map<String, Entry> total = new LinkedHashMap<>();
		final Map<String, Entry> session = new LinkedHashMap<>();
		int totalDragonsDown;
		int sessionDragonsDown;
		List<Entry> totalCache;
		List<Entry> sessionCache;
		Path file;

		Map<String, Entry> mapFor(Scope scope) {
			return scope == Scope.SESSION ? session : total;
		}

		List<Entry> listFor(Scope scope) {
			if (scope == Scope.SESSION) {
				if (sessionCache == null) sessionCache = sorted(session);
				return sessionCache;
			}
			if (totalCache == null) totalCache = sorted(total);
			return totalCache;
		}

		void clearCache() {
			sessionCache = null;
			totalCache = null;
		}
	}

	private static final TrackerData CHAT = new TrackerData();
	private static final TrackerData INVENTORY = new TrackerData();

	// Per dragon type summon/kill counters. SESSION lives in memory, TOTAL is persisted in the chat tracker file.
	private static final Map<String, Integer> SESSION_DRAGON_TYPES = new LinkedHashMap<>();
	private static final Map<String, Integer> TOTAL_DRAGON_TYPES = new LinkedHashMap<>();
	private static volatile boolean sleepingEyesArmed;

	// Inventory snapshot tracking (Archfiend Helmet OFF).
	// Loot is only accepted during a short window right after a DRAGON DOWN
	// message, so items moved in from the auction, backpacks or ender chest are
	// never mistaken for dragon drops.
	private static final long DRAGON_LOOT_WINDOW_MS = 10_000L;
	private static final Map<String, Integer> INVENTORY_SNAPSHOT = new HashMap<>();
	private static boolean inventoryBaselineReady;
	private static long dragonLootWindowUntilMs;
	private static Object lastInventoryPlayer;
	private static Object lastInventoryLevel;

	private static final Map<String, String> CANONICAL_BY_KEY = new HashMap<>();
	private static final Set<String> DRAGON_ITEMS = new HashSet<>();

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

	/** Loads the saved chat and inventory dragon histories (TOTAL scopes). */
	public static void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			CHAT.file = dir.resolve("dragon_profit.txt");
			INVENTORY.file = dir.resolve("dragon_profit_inventory.txt");
			if (Files.exists(CHAT.file)) {
				load(CHAT, true);
			}
			if (Files.exists(INVENTORY.file)) {
				load(INVENTORY, false);
			}
		} catch (Exception exception) {
			LOGGER.warn("Could not read the dragon profit history", exception);
		}
	}

	public static boolean isInventoryMode() {
		return !Config.archfiendHelmetEnabled;
	}

	private static TrackerData activeData() {
		return Config.archfiendHelmetEnabled ? CHAT : INVENTORY;
	}

	public static Scope activeScope() {
		return "SESSION".equalsIgnoreCase(Config.lastDragonProfitScope) ? Scope.SESSION : Scope.TOTAL;
	}

	/** Called by ChatFilter for every non-animated GAME message (before it is hidden). */
	public static void onChatCoinMessage(String plain, Component original) {
		try {
			if (plain == null || plain.isEmpty()) return;
			if (isSleepingEyesMessage(plain)) {
				sleepingEyesArmed = true;
				return;
			}
			if (isDragonDownMessage(plain)) {
				recordDragonDown(parseDragonType(plain));
				return;
			}
			// Archfiend Helmet OFF: drops come from inventory changes, not chat lines.
			if (!Config.archfiendHelmetEnabled) return;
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
			int argb = colorArgb(canonical, color != null ? color : Rarity.color(canonical));
			recordCountInternal(CHAT, dropped, canonical, 1, argb);
		} catch (Throwable ignored) {
		}
	}

	/** Records an animated coinflip result (called when the result lands on screen). */
	public static void recordResult(ChatFilter.Result result) {
		try {
			if (result == null || !Config.archfiendHelmetEnabled) return;
			String canonical = canonicalDragonName(result.item(), result.color());
			if (canonical == null) {
				canonical = canonicalDragonName(result.item(), null);
			}
			if (canonical == null) return;
			ChatFormatting color = result.color() != null ? result.color() : Rarity.color(canonical);
			int argb = colorArgb(canonical, color);
			recordCountInternal(CHAT, result.win(), canonical, 1, argb);
		} catch (Throwable ignored) {
		}
	}

	public static boolean isSleepingEyesMessage(String plain) {
		if (plain == null) return false;
		String s = cleanPlain(plain);
		return SLEEPING_EYES_MESSAGE.equals(s);
	}

	public static boolean isSleepingEyesArmedForTests() {
		return sleepingEyesArmed;
	}

	/** True for chat lines such as {@code YOUNG DRAGON DOWN!}. */
	public static boolean isDragonDownMessage(String plain) {
		if (plain == null) return false;
		String s = cleanPlain(plain);
		if (s.isEmpty()) return false;
		return DRAGON_DOWN.matcher(s).matches();
	}

	/** Extracts the dragon type from a death line, e.g. {@code YOUNG DRAGON DOWN!} -> {@code Young}. */
	public static String parseDragonType(String plain) {
		if (plain == null) return null;
		String s = cleanPlain(plain);
		Matcher m = DRAGON_DOWN_PARTS.matcher(s);
		if (!m.matches()) return null;
		String raw = m.group(1).trim();
		// Remove an optional leading article; keep the last word for multi-word prefixes.
		raw = raw.replaceFirst("(?i)^the\\s+", "").trim();
		if (raw.isEmpty()) return null;
		String[] words = raw.split("\\s+");
		String word = words[words.length - 1].toLowerCase(Locale.ROOT);
		if (word.isEmpty()) return null;
		return Character.toUpperCase(word.charAt(0)) + word.substring(1);
	}

	/** Adds +1 to the generic dragon-down counter in session and total history. */
	public static synchronized void recordDragonDown() {
		recordDragonDown(null);
	}

	private static synchronized void recordDragonDown(String type) {
		TrackerData data = activeData();
		data.sessionDragonsDown++;
		data.totalDragonsDown++;
		if (!Config.archfiendHelmetEnabled) {
			dragonLootWindowUntilMs = Math.max(dragonLootWindowUntilMs,
					System.currentTimeMillis() + DRAGON_LOOT_WINDOW_MS);
		}
		boolean typeRecorded = false;
		if (sleepingEyesArmed) {
			// A dragon-down line consumes the armed state even if no type can be parsed,
			// so a later unrelated kill is never attributed to the old Sleeping Eyes.
			sleepingEyesArmed = false;
			if (type != null) {
				addDragonType(type);
				typeRecorded = true;
			}
		}
		save(data);
		if (typeRecorded && data != CHAT) {
			save(CHAT);
		}
	}

	private static void addDragonType(String type) {
		SESSION_DRAGON_TYPES.merge(type, 1, Integer::sum);
		TOTAL_DRAGON_TYPES.merge(type, 1, Integer::sum);
	}

	/** Dragon-down count for the active scope. */
	public static synchronized int dragonsDown() {
		return dragonsDown(activeScope());
	}

	/** Dragon-down count for the requested scope. */
	public static synchronized int dragonsDown(Scope scope) {
		TrackerData data = activeData();
		return scope == Scope.SESSION ? data.sessionDragonsDown : data.totalDragonsDown;
	}

	/** Per-dragon-type kill/summon counters for the requested scope (insertion order). */
	public static synchronized Map<String, Integer> dragonTypeCounts(Scope scope) {
		Map<String, Integer> src = scope == Scope.SESSION ? SESSION_DRAGON_TYPES : TOTAL_DRAGON_TYPES;
		return Collections.unmodifiableMap(new LinkedHashMap<>(src));
	}

	/** Formatted per-type text, e.g. {@code Superior: 1 Strong: 5}. Empty when none recorded. */
	public static synchronized String formatDragonTypes(Scope scope) {
		Map<String, Integer> src = scope == Scope.SESSION ? SESSION_DRAGON_TYPES : TOTAL_DRAGON_TYPES;
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, Integer> e : src.entrySet()) {
			if (e.getValue() == null || e.getValue() <= 0) continue;
			if (out.length() > 0) out.append(' ');
			out.append(e.getKey()).append(": ").append(e.getValue());
		}
		return out.toString();
	}

	/** Adds one chat event directly (also useful for tests). */
	public static void recordChat(boolean dropped, String itemName) {
		String canonical = canonicalDragonName(itemName, null);
		if (canonical == null) return;
		recordCountInternal(CHAT, dropped, canonical, 1, Rarity.argb(canonical, 1f));
	}

	/** Maps a raw item name (chat or inventory) to its canonical dragon drop name, or null. */
	public static String canonicalDragonName(String raw, ChatFormatting colorHint) {
		if (raw == null) return null;
		if (colorHint == null) colorHint = inlineRarityHint(raw);
		String plain = FORMATTING_CODE.matcher(raw).replaceAll("");
		plain = plain.replace('\u00A0', ' ').trim();
		plain = LEVEL_PREFIX.matcher(plain).replaceFirst("").trim();
		plain = ItemNames.stripGlyphs(ItemNames.unwrapEnchantedBook(plain));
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

	/** Records one or more chat events for a canonical dragon item. */
	public static synchronized void recordCount(boolean dropped, String itemName, int amount, int color) {
		String canonical = canonicalDragonName(itemName, null);
		if (canonical == null) return;
		recordCountInternal(CHAT, dropped, canonical, Math.max(1, amount), color);
	}

	/**
	 * Records dragon items obtained in inventory mode (Archfiend Helmet OFF).
	 * Stored as obtained count in the independent inventory tracker.
	 */
	public static synchronized void recordInventoryItem(String rawName, int amount, ChatFormatting colorHint) {
		String canonical = canonicalDragonName(rawName, colorHint);
		if (canonical == null) return;
		int argb = colorArgb(canonical, colorHint != null ? colorHint : Rarity.color(canonical));
		recordInventoryInternal(canonical, Math.max(1, amount), argb);
	}

	/** Same as {@link #recordInventoryItem(String, int, ChatFormatting)} with an ARGB colour. */
	public static synchronized void recordInventoryItem(String rawName, int amount, int color) {
		ChatFormatting hint = chatColorFromRgb(color & 0x00FFFFFF);
		String canonical = canonicalDragonName(rawName, hint);
		if (canonical == null) return;
		int argb = color != 0 ? color : Rarity.argb(canonical, 1f);
		recordInventoryInternal(canonical, Math.max(1, amount), argb);
	}

	private static void recordInventoryInternal(String canonical, int amount, int color) {
		if (canonical == null) return;
		int rgb = colorArgb(canonical, chatColorFromRgb(color & 0x00FFFFFF));
		if (color != 0 && (color & 0x00FFFFFF) != 0) {
			rgb = color;
		}
		recordCountInternal(INVENTORY, true, canonical, Math.max(1, amount), rgb);
	}

	private static void recordCountInternal(TrackerData data, boolean dropped, String canonical, int amount, int color) {
		int rgb = color;
		if (rgb == 0 || (rgb & 0x00FFFFFF) == 0) {
			rgb = Rarity.argb(canonical, 1f);
		}
		String key = normalize(canonical);
		if (key.isEmpty()) return;
		int qty = Math.max(1, amount);
		putEntry(data.session, key, canonical, dropped, qty, rgb);
		putEntry(data.total, key, canonical, dropped, qty, rgb);
		data.sessionCache = null;
		data.totalCache = null;
		save(data);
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

	// ---------- Inventory scanning (Archfiend Helmet OFF) ----------

	/** Client tick hook: watches inventory stacks for newly obtained dragon items. */
	public static void onClientTick(Minecraft client) {
		try {
			if (client == null) return;
			LocalPlayer player = client.player;
			if (player == null || client.level == null) {
				lastInventoryPlayer = null;
				lastInventoryLevel = null;
				resetInventoryBaseline();
				return;
			}
			if (player != lastInventoryPlayer || client.level != lastInventoryLevel) {
				lastInventoryPlayer = player;
				lastInventoryLevel = client.level;
				resetInventoryBaseline();
			}
			Map<String, Integer> counts = new HashMap<>();
			Map<String, Integer> colors = new HashMap<>();
			scanInventory(player, counts, colors);
			boolean noContainerScreen = client.gui == null || client.gui.screen() == null;
			processInventoryCounts(counts, colors, System.currentTimeMillis(), noContainerScreen);
		} catch (Throwable ignored) {
		}
	}

	private static void scanInventory(LocalPlayer player, Map<String, Integer> counts, Map<String, Integer> colors) {
		Inventory inv = player.getInventory();
		// 0..35 main inventory/hotbar, 36..39 armor, 40 offhand.
		for (int slot = 0; slot <= Inventory.SLOT_OFFHAND; slot++) {
			addDragonStack(inv.getItem(slot), counts, colors);
		}
	}

	private static void addDragonStack(ItemStack stack, Map<String, Integer> counts, Map<String, Integer> colors) {
		if (stack == null || stack.isEmpty()) return;
		Component name = stack.getHoverName();
		if (name == null) return;
		ChatFormatting hint = rarityColorOf(name);
		if (hint == null) hint = inlineRarityHint(name.getString());
		String canonical = canonicalDragonName(name.getString(), hint);
		if (canonical == null) return;
		counts.merge(canonical, stack.getCount(), Integer::sum);
		int argb = colorArgb(canonical, hint != null ? hint : Rarity.color(canonical));
		colors.putIfAbsent(canonical, argb);
	}

	/**
	 * Compares a new snapshot with the previous one. The first snapshot is
	 * ignored (initial inventory), and positive deltas are only recorded while
	 * Archfiend Helmet is OFF and a recent {@code DRAGON DOWN!} opened the loot
	 * window.
	 */
	static synchronized void processInventoryCounts(Map<String, Integer> counts, Map<String, Integer> colors) {
		processInventoryCounts(counts, colors, System.currentTimeMillis(), true);
	}

	static synchronized void processInventoryCounts(Map<String, Integer> counts, Map<String, Integer> colors,
			long nowMs, boolean screenAllowsPickup) {
		if (counts == null) counts = Collections.emptyMap();
		if (colors == null) colors = Collections.emptyMap();
		if (!inventoryBaselineReady) {
			INVENTORY_SNAPSHOT.clear();
			for (Map.Entry<String, Integer> e : counts.entrySet()) {
				if (e.getValue() != null && e.getValue() > 0) INVENTORY_SNAPSHOT.put(e.getKey(), e.getValue());
			}
			inventoryBaselineReady = true;
			return;
		}
		Map<String, Integer> gains = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : counts.entrySet()) {
			String canonical = e.getKey();
			int now = e.getValue() == null ? 0 : Math.max(0, e.getValue());
			int before = INVENTORY_SNAPSHOT.getOrDefault(canonical, 0);
			if (now > before) gains.put(canonical, now - before);
		}
		// Always refresh the snapshot so gains outside the dragon loot window are
		// discarded instead of being recorded later.
		INVENTORY_SNAPSHOT.clear();
		for (Map.Entry<String, Integer> e : counts.entrySet()) {
			if (e.getValue() != null && e.getValue() > 0) INVENTORY_SNAPSHOT.put(e.getKey(), e.getValue());
		}
		if (Config.archfiendHelmetEnabled || gains.isEmpty() || !screenAllowsPickup
				|| !isDragonLootWindowActive(nowMs)) {
			return;
		}
		for (Map.Entry<String, Integer> gain : gains.entrySet()) {
			String canonical = gain.getKey();
			int color = colors.getOrDefault(canonical, Rarity.argb(canonical, 1f));
			recordInventoryInternal(canonical, gain.getValue(), color);
		}
	}

	private static boolean isDragonLootWindowActive(long nowMs) {
		return dragonLootWindowUntilMs > 0L && nowMs <= dragonLootWindowUntilMs;
	}

	static synchronized boolean isDragonLootWindowActiveForTests() {
		return isDragonLootWindowActive(System.currentTimeMillis());
	}

	/** Resets the inventory baseline (next snapshot is treated as initial inventory). */
	public static synchronized void resetInventoryBaseline() {
		INVENTORY_SNAPSHOT.clear();
		inventoryBaselineReady = false;
		dragonLootWindowUntilMs = 0L;
	}

	private static ChatFormatting rarityColorOf(Component component) {
		if (component == null) return null;
		Style style = component.getStyle();
		ChatFormatting own = style == null ? null : chatColorFromRgb(styleColor(style));
		if (own == ChatFormatting.DARK_PURPLE || own == ChatFormatting.GOLD) return own;
		ChatFormatting fallback = (own != null && PetRarity.isRarityColor(own)) ? own : null;
		for (Component child : component.getSiblings()) {
			ChatFormatting found = rarityColorOf(child);
			if (found == ChatFormatting.DARK_PURPLE || found == ChatFormatting.GOLD) return found;
			if (fallback == null && found != null) fallback = found;
		}
		return fallback;
	}

	private static int styleColor(Style style) {
		TextColor color = style.getColor();
		return color == null ? -1 : color.getValue();
	}

	private static ChatFormatting inlineRarityHint(String raw) {
		if (raw == null) return null;
		ChatFormatting found = null;
		for (int i = 0; i + 1 < raw.length(); i++) {
			char c = raw.charAt(i);
			if (c != '\u00A7' && c != '&') continue;
			char code = Character.toLowerCase(raw.charAt(i + 1));
			if (code == '5') found = ChatFormatting.DARK_PURPLE;
			else if (code == '6') found = ChatFormatting.GOLD;
			i++;
		}
		return found;
	}

	private static ChatFormatting chatColorFromRgb(int rgb) {
		if (rgb < 0) return null;
		int value = rgb & 0x00FFFFFF;
		ChatFormatting exact = switch (value) {
			case 0x000000 -> ChatFormatting.BLACK;
			case 0x0000AA -> ChatFormatting.DARK_BLUE;
			case 0x00AA00 -> ChatFormatting.DARK_GREEN;
			case 0x00AAAA -> ChatFormatting.DARK_AQUA;
			case 0xAA0000 -> ChatFormatting.DARK_RED;
			case 0xAA00AA -> ChatFormatting.DARK_PURPLE;
			case 0xFFAA00 -> ChatFormatting.GOLD;
			case 0xAAAAAA -> ChatFormatting.GRAY;
			case 0x555555 -> ChatFormatting.DARK_GRAY;
			case 0x5555FF -> ChatFormatting.BLUE;
			case 0x55FF55 -> ChatFormatting.GREEN;
			case 0x55FFFF -> ChatFormatting.AQUA;
			case 0xFF5555 -> ChatFormatting.RED;
			case 0xFF55FF -> ChatFormatting.LIGHT_PURPLE;
			case 0xFFFF55 -> ChatFormatting.YELLOW;
			case 0xFFFFFF -> ChatFormatting.WHITE;
			default -> null;
		};
		if (exact != null) return exact;
		// Tolerate slightly edited hex shades of the standard rarity colours.
		ChatFormatting best = null;
		int bestDist = Integer.MAX_VALUE;
		for (ChatFormatting f : ChatFormatting.values()) {
			Integer c = legacyRgb(f);
			if (c == null) continue;
			int dr = ((c >> 16) & 0xFF) - ((value >> 16) & 0xFF);
			int dg = ((c >> 8) & 0xFF) - ((value >> 8) & 0xFF);
			int db = (c & 0xFF) - (value & 0xFF);
			int dist = dr * dr + dg * dg + db * db;
			if (dist < bestDist) {
				bestDist = dist;
				best = f;
			}
		}
		return bestDist <= 2500 ? best : null;
	}

	private static Integer legacyRgb(ChatFormatting f) {
		if (f == null) return null;
		return switch (f) {
			case BLACK -> 0x000000;
			case DARK_BLUE -> 0x0000AA;
			case DARK_GREEN -> 0x00AA00;
			case DARK_AQUA -> 0x00AAAA;
			case DARK_RED -> 0xAA0000;
			case DARK_PURPLE -> 0xAA00AA;
			case GOLD -> 0xFFAA00;
			case GRAY -> 0xAAAAAA;
			case DARK_GRAY -> 0x555555;
			case BLUE -> 0x5555FF;
			case GREEN -> 0x55FF55;
			case AQUA -> 0x55FFFF;
			case RED -> 0xFF5555;
			case LIGHT_PURPLE -> 0xFF55FF;
			case YELLOW -> 0xFFFF55;
			case WHITE -> 0xFFFFFF;
			default -> null;
		};
	}

	private static int colorArgb(String canonical, ChatFormatting hint) {
		if (hint != null && hint != ChatFormatting.WHITE && hint != ChatFormatting.RESET) {
			return Rarity.argb(hint, 1f);
		}
		return Rarity.argb(canonical, 1f);
	}

	// ---------- Queries / clearing ----------

	public static synchronized List<Entry> list() {
		return list(activeScope());
	}

	public static synchronized List<Entry> list(Scope scope) {
		TrackerData data = activeData();
		return data.listFor(scope);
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
		for (Entry e : activeData().mapFor(scope).values()) total += e.dropped();
		return total;
	}

	public static synchronized int totalDeleted() {
		return totalDeleted(activeScope());
	}

	public static synchronized int totalDeleted(Scope scope) {
		int total = 0;
		for (Entry e : activeData().mapFor(scope).values()) total += e.deleted();
		return total;
	}

	public static synchronized void clear() {
		clear(activeScope());
	}

	/** Clears the selected scope (SESSION only clears memory; TOTAL also clears the file). */
	public static synchronized void clear(Scope scope) {
		TrackerData data = activeData();
		if (scope == Scope.SESSION) {
			data.session.clear();
			data.sessionDragonsDown = 0;
			data.sessionCache = null;
			SESSION_DRAGON_TYPES.clear();
			return;
		}
		data.total.clear();
		data.totalDragonsDown = 0;
		data.totalCache = null;
		TOTAL_DRAGON_TYPES.clear();
		save(data);
		if (data != CHAT) save(CHAT);
	}

	static synchronized void clearForTests() {
		for (TrackerData data : new TrackerData[]{CHAT, INVENTORY}) {
			data.session.clear();
			data.total.clear();
			data.sessionDragonsDown = 0;
			data.totalDragonsDown = 0;
			data.clearCache();
		}
		SESSION_DRAGON_TYPES.clear();
		TOTAL_DRAGON_TYPES.clear();
		sleepingEyesArmed = false;
		resetInventoryBaseline();
		lastInventoryPlayer = null;
		lastInventoryLevel = null;
	}

	// ---------- Helpers / persistence ----------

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

	private static String cleanPlain(String plain) {
		return FORMATTING_CODE.matcher(plain).replaceAll("")
				.replace('\u00A0', ' ')
				.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
				.trim();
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

	private static void load(TrackerData data, boolean readTypes) {
		try {
			data.total.clear();
			data.totalDragonsDown = 0;
			data.totalCache = null;
			if (readTypes) TOTAL_DRAGON_TYPES.clear();
			if (data.file == null) return;
			for (String line : Files.readAllLines(data.file, StandardCharsets.UTF_8)) {
				String t = line.trim();
				if (t.isEmpty()) continue;
				if (t.startsWith("#dragons")) {
					String[] meta = t.split("\\t", -1);
					if (meta.length >= 2) data.totalDragonsDown = parseInt(meta[1]);
					continue;
				}
				if (t.startsWith("#type\t")) {
					if (!readTypes) continue;
					String[] meta = t.split("\\t", -1);
					if (meta.length >= 3) {
						String type = meta[1].trim();
						int count = parseInt(meta[2]);
						if (!type.isEmpty() && count > 0) TOTAL_DRAGON_TYPES.merge(type, count, Integer::sum);
					}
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
				Entry old = data.total.get(key);
				if (old != null) {
					dropped += old.dropped();
					deleted += old.deleted();
				}
				data.total.put(key, new Entry(canonical, dropped, deleted, color));
			}
		} catch (Exception exception) {
			LOGGER.warn("Could not load the dragon profit history", exception);
		}
	}

	private static void save(TrackerData data) {
		if (data.file == null) return;
		Path tmp = null;
		try {
			StringBuilder out = new StringBuilder("# Manaos Addons / Dragon Profit Tracker (local)\n");
			out.append("#dragons\t").append(data.totalDragonsDown).append('\n');
			if (data == CHAT) {
				for (Map.Entry<String, Integer> e : TOTAL_DRAGON_TYPES.entrySet()) {
					if (e.getValue() == null || e.getValue() <= 0) continue;
					out.append("#type\t").append(e.getKey()).append('\t').append(e.getValue()).append('\n');
				}
			}
			for (Entry e : data.total.values()) {
				out.append(e.name()).append('\t').append(e.dropped()).append('\t')
						.append(e.deleted()).append('\t')
						.append(String.format(Locale.ROOT, "%08X", e.color())).append('\n');
			}
			if (data.file.getParent() != null) Files.createDirectories(data.file.getParent());
			tmp = data.file.resolveSibling(data.file.getFileName() + ".tmp");
			Files.writeString(tmp, out.toString(), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, data.file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException ignored) {
				Files.move(tmp, data.file, StandardCopyOption.REPLACE_EXISTING);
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
