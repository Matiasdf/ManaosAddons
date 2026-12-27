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

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tracks Ender Dragon drops (Aspect of the Dragons, Dragon Horn/Claw/Scale,
 * dragon fragments/armor, Ender Dragon pets, etc.) and how many were obtained
 * ("dropped") or deleted by the High Class Archfiend Helmet.
 *
 * <p>There are two detection modes:
 * <ul>
 * <li><b>Archfiend Helmet ON</b>: reads the chat result lines
 * {@code JACKPOT! You just DOUBLED a ...} (dropped) and
 * {@code WOMP WOMP! You just DELETED a ...} (deleted).</li>
 * <li><b>Archfiend Helmet OFF</b>: the chat lines do not appear, so new dragon
 * items appearing in the player's inventory are counted as dropped.</li>
 * </ul>
 * The totals are persisted in {@code config/cointoss/dragon_profit.txt}.
 */
public final class DragonProfitTracker {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-orx]");
	private static final Pattern LEVEL_PREFIX = Pattern.compile("(?i)^\\[\\s*lvl\\s*\\d+\\s*\\]\\s*");
	private static final Pattern QUANTITY_SUFFIX = Pattern.compile("(?i)\\s*x\\d{1,4}\\s*[.!]*$");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
	private static List<Entry> cache;
	private static Path file;

	private static final Map<String, String> CANONICAL_BY_KEY = new HashMap<>();
	private static final Set<String> DRAGON_ITEMS = new HashSet<>();

	// Inventory fallback mode (Archfiend Helmet off).
	private static final Map<String, Integer> LAST_INVENTORY = new HashMap<>();
	private static boolean inventoryBaselineReady = false;
	private static Object lastLevelRef = null;
	private static Object lastPlayerRef = null;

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

	/** Loads the saved dragon history. */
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

	/** Registers the inventory fallback scanner. */
	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			try {
				onClientTick(client);
			} catch (Throwable ignored) {
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> resetInventoryBaseline());
	}

	/** Called by ChatFilter for every received GAME message (before it is hidden). */
	public static void onChatCoinMessage(String plain, Component original) {
		try {
			if (!Config.dragonProfitArchfiendHelmet) return;
			if (plain == null || plain.isEmpty()) return;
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
			int argb = Rarity.argb(color, 1f);
			recordCount(dropped, canonical, 1, argb);
		} catch (Throwable ignored) {
		}
	}

	/** Adds one chat event directly (also useful for tests). */
	public static void recordChat(boolean dropped, String itemName) {
		String canonical = canonicalDragonName(itemName, null);
		if (canonical == null) return;
		recordCount(dropped, canonical, 1, Rarity.argb(canonical, 1f));
	}

	private static void onClientTick(Minecraft client) {
		if (client == null) return;
		if (Config.dragonProfitArchfiendHelmet) {
			// Chat mode: inventory scanning is disabled.
			if (inventoryBaselineReady || !LAST_INVENTORY.isEmpty()) resetInventoryBaseline();
			lastLevelRef = null;
			lastPlayerRef = null;
			return;
		}
		if (client.level == null || client.player == null) {
			resetInventoryBaseline();
			return;
		}
		scanInventory(client);
	}

	/** Clears the baseline so the next inventory scan only tracks additions after it. */
	public static void resetInventoryBaseline() {
		synchronized (DragonProfitTracker.class) {
			LAST_INVENTORY.clear();
			inventoryBaselineReady = false;
			lastLevelRef = null;
			lastPlayerRef = null;
		}
	}

	private static void scanInventory(Minecraft client) {
		Object level = client.level;
		Object player = client.player;
		Map<String, Integer> counts = new HashMap<>();
		try {
			Inventory inventory = client.player.getInventory();
			int size = inventory.getContainerSize();
			for (int i = 0; i < size; i++) {
				ItemStack stack = inventory.getItem(i);
				countDragonStack(counts, stack);
			}
			ItemStack carried = client.player.containerMenu.getCarried();
			countDragonStack(counts, carried);
		} catch (Throwable ignored) {
			return;
		}

		synchronized (DragonProfitTracker.class) {
			if (level != lastLevelRef || player != lastPlayerRef) {
				LAST_INVENTORY.clear();
				inventoryBaselineReady = false;
				lastLevelRef = level;
				lastPlayerRef = player;
			}
			if (!inventoryBaselineReady) {
				LAST_INVENTORY.clear();
				LAST_INVENTORY.putAll(counts);
				inventoryBaselineReady = true;
				return;
			}
			for (Map.Entry<String, Integer> entry : counts.entrySet()) {
				String name = entry.getKey();
				int now = entry.getValue() == null ? 0 : entry.getValue();
				int before = LAST_INVENTORY.getOrDefault(name, 0);
				if (now > before) {
					int added = now - before;
					recordCountInternal(true, name, added, Rarity.argb(name, 1f));
				}
			}
			LAST_INVENTORY.clear();
			LAST_INVENTORY.putAll(counts);
		}
	}

	private static void countDragonStack(Map<String, Integer> counts, ItemStack stack) {
		if (stack == null || stack.isEmpty()) return;
		Component hover = stack.getHoverName();
		String raw = hover == null ? "" : hover.getString();
		ChatFormatting hint = hoverColor(hover);
		String canonical = canonicalDragonName(raw, hint);
		if (canonical == null) return;
		int amount = Math.max(1, stack.getCount());
		counts.merge(canonical, amount, Integer::sum);
	}

	private static ChatFormatting hoverColor(Component component) {
		if (component == null) return null;
		final ChatFormatting[] found = new ChatFormatting[1];
		component.visit((Style style, String text) -> {
			if (found[0] != null) return java.util.Optional.empty();
			if (style != null && style.getColor() != null) {
				String name = style.getColor().serialize();
				if (name != null) {
					String n = name.toLowerCase(Locale.ROOT);
					if (n.equals("gold") || n.equals("yellow")) found[0] = ChatFormatting.GOLD;
					else if (n.equals("dark_purple") || n.equals("light_purple")) found[0] = ChatFormatting.DARK_PURPLE;
				}
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0];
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
		Entry old = ENTRIES.get(key);
		if (old == null) {
			ENTRIES.put(key, new Entry(canonical, dropped ? amount : 0, dropped ? 0 : amount, rgb));
		} else {
			ENTRIES.put(key, new Entry(old.name(),
					old.dropped() + (dropped ? amount : 0),
					old.deleted() + (dropped ? 0 : amount),
					rgb));
		}
		cache = null;
		save();
	}

	public static synchronized List<Entry> list() {
		if (cache == null) cache = sorted(ENTRIES);
		return cache;
	}

	private static List<Entry> sorted(Map<String, Entry> src) {
		List<Entry> out = new ArrayList<>(src.values());
		out.sort(Comparator.comparingInt(Entry::total).reversed()
				.thenComparing(Comparator.comparingInt((Entry e) -> Rarity.rank(e.name())).reversed())
				.thenComparing(Entry::name, String.CASE_INSENSITIVE_ORDER));
		return Collections.unmodifiableList(out);
	}

	public static synchronized int totalDropped() {
		int total = 0;
		for (Entry e : ENTRIES.values()) total += e.dropped();
		return total;
	}

	public static synchronized int totalDeleted() {
		int total = 0;
		for (Entry e : ENTRIES.values()) total += e.deleted();
		return total;
	}

	public static synchronized void clear() {
		ENTRIES.clear();
		cache = null;
		save();
	}

	static void clearForTests() {
		ENTRIES.clear();
		cache = null;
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
			ENTRIES.clear();
			cache = null;
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String t = line.trim();
				if (t.isEmpty() || t.startsWith("#")) continue;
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
				Entry old = ENTRIES.get(key);
				if (old != null) {
					dropped += old.dropped();
					deleted += old.deleted();
				}
				ENTRIES.put(key, new Entry(canonical, dropped, deleted, color));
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
			for (Entry e : ENTRIES.values()) {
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
