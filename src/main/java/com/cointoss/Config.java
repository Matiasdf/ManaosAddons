package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Config {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static Path file;

	public static boolean enabled = true;
	public static boolean partyAnnounce = true;
	public static boolean guildAnnounce = false;
	// Always on (no menu toggles).
	public static boolean soundsEnabled = true;
	public static boolean showEffects = true;
	public static boolean boopEnabled = true;
	public static int coinVolumePercent = 50; // coin toss sounds
	public static int boopVolumePercent = 50; // boop notification sound (separate slider)
	public static String language = "es"; // es | en
	// Item filter: empty => treat as "all enabled" (default). Stored as normalized names.
	public static final Set<String> disabledItems = new HashSet<>();
	// Remember last menu state across sessions.
	public static int lastMenuTab = 0;
	public static int lastDropsCat = 0;
	public static int lastDropsGroup = 0;
	public static int lastDropsScroll = 0;
	public static String lastHistoryScope = "TOTAL"; // SESSION | TOTAL
	public static int lastHistoryPage = 0;

	private Config() {
	}

	public static void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("config.txt");
			if (Files.exists(file)) {
				load();
			} else {
				save();
			}
		} catch (Exception e) {
			LOGGER.warn("Could not load config, using defaults", e);
		}
	}

	public static void load() {
		if (file == null || !Files.exists(file)) return;
		try {
			Map<String, String> map = new HashMap<>();
			for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String t = line.trim();
				if (t.isEmpty() || t.startsWith("#") || !t.contains("=")) continue;
				int i = t.indexOf('=');
				map.put(t.substring(0, i).trim().toLowerCase(), t.substring(i + 1).trim());
			}
			enabled = getBool(map, "enabled", enabled);
			partyAnnounce = getBool(map, "partyAnnounce", partyAnnounce);
			guildAnnounce = getBool(map, "guildAnnounce", guildAnnounce);
			// Forced on by design
			soundsEnabled = true;
			showEffects = true;
			boopEnabled = getBool(map, "boopEnabled", boopEnabled);
			int old = getInt(map, "volumePercent", coinVolumePercent);
			coinVolumePercent = clampInt(getInt(map, "coinVolumePercent", old), 0, 100);
			boopVolumePercent = clampInt(getInt(map, "boopVolumePercent", coinVolumePercent), 0, 100);
			language = getString(map, "language", language);
			if (!"en".equalsIgnoreCase(language)) language = "es";
			loadDisabledItems(map.get("disableditems"));
			lastMenuTab = clampInt(getInt(map, "lastMenuTab", lastMenuTab), 0, 5);
			lastDropsCat = Math.max(0, getInt(map, "lastDropsCat", lastDropsCat));
			lastDropsGroup = Math.max(0, getInt(map, "lastDropsGroup", lastDropsGroup));
			lastDropsScroll = Math.max(0, getInt(map, "lastDropsScroll", lastDropsScroll));
			String hs = getString(map, "lastHistoryScope", lastHistoryScope);
			lastHistoryScope = "SESSION".equalsIgnoreCase(hs) ? "SESSION" : "TOTAL";
			lastHistoryPage = Math.max(0, getInt(map, "lastHistoryPage", lastHistoryPage));
		} catch (IOException e) {
			LOGGER.warn("Could not read config", e);
		}
	}

	public static void save() {
		if (file == null) return;
		try {
			String out = ""
					+ "# ManaosAddons config\n"
					+ "enabled=" + enabled + "\n"
					+ "partyAnnounce=" + partyAnnounce + "\n"
					+ "guildAnnounce=" + guildAnnounce + "\n"
					+ "soundsEnabled=" + soundsEnabled + "\n"
					+ "showEffects=" + showEffects + "\n"
					+ "boopEnabled=" + boopEnabled + "\n"
					+ "coinVolumePercent=" + coinVolumePercent + "\n"
					+ "boopVolumePercent=" + boopVolumePercent + "\n"
					+ "language=" + language + "\n"
					+ "disabledItems=" + saveDisabledItems() + "\n"
					+ "lastMenuTab=" + lastMenuTab + "\n"
					+ "lastDropsCat=" + lastDropsCat + "\n"
					+ "lastDropsGroup=" + lastDropsGroup + "\n"
					+ "lastDropsScroll=" + lastDropsScroll + "\n"
					+ "lastHistoryScope=" + lastHistoryScope + "\n"
					+ "lastHistoryPage=" + lastHistoryPage + "\n";
			Files.writeString(file, out, StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Could not save config", e);
		}
	}

	// ---------- Item enable/disable filter ----------
	// Empty disabledItems => ALL enabled (default / backward compatible).

	public static boolean isItemEnabled(String itemName) {
		String k = normItem(itemName);
		if (k.isEmpty()) return true;
		if (isParagonShardKey(k)) {
			return !disabledItems.contains("paragon shard");
		}
		return !disabledItems.contains(k);
	}

	public static void setItemEnabled(String itemName, boolean enabledItem) {
		String k = normItem(itemName);
		if (k.isEmpty()) return;
		if (isParagonShardKey(k)) {
			if (enabledItem) disabledItems.remove("paragon shard");
			else disabledItems.add("paragon shard");
			return;
		}
		if (enabledItem) disabledItems.remove(k);
		else disabledItems.add(k);
	}

	public static void toggleItem(String itemName) {
		setItemEnabled(itemName, !isItemEnabled(itemName));
	}

	private static boolean isParagonShardKey(String normalizedKey) {
		return "paragon shard".equals(normalizedKey) || "shard paragon".equals(normalizedKey);
	}

	public static void setAllEnabled(boolean enable, java.util.Collection<String> names) {
		for (String n : names) {
			if (n == null) continue;
			setItemEnabled(n, enable);
		}
	}

	private static void loadDisabledItems(String raw) {
		disabledItems.clear();
		if (raw == null || raw.trim().isEmpty()) return;
		String[] parts = raw.split("\\|");
		for (String p : parts) {
			String k = normItem(p.replace("~", " ").replace("+", " "));
			// also accept already-normalized tokens
			if (k.isEmpty()) k = normItem(p);
			if (!k.isEmpty()) disabledItems.add(k);
		}
	}

	private static String saveDisabledItems() {
		if (disabledItems.isEmpty()) return "";
		java.util.List<String> list = new java.util.ArrayList<>(disabledItems);
		java.util.Collections.sort(list);
		// encode spaces as ~ to keep config readable/simple
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < list.size(); i++) {
			if (i > 0) sb.append('|');
			sb.append(list.get(i).replace(' ', '~'));
		}
		return sb.toString();
	}

	/**
	 * Normalizes an item name for the enable/disable filter. Enchanted books use
	 * the plain enchant name (without the "Enchanted Book (...)" wrapper).
	 * Results are cached because the Drops menu and the catalog search ask for
	 * the same ~700 names every frame.
	 */
	static String normItem(String name) {
		if (name == null) return "";
		String cached = NORM_CACHE.get(name);
		if (cached != null) return cached;
		String unwrapped = Prices.unwrapEnchantedBook(name);
		String s = unwrapped.toLowerCase(java.util.Locale.ROOT).replace('\u00a0', ' ').replaceAll("[^a-z0-9]+", " ").trim();
		s = s.replaceAll("\\b1\\b$", "i");
		s = s.replaceAll("\\b2\\b$", "ii");
		s = s.replaceAll("\\b3\\b$", "iii");
		s = s.replaceAll("\\b4\\b$", "iv");
		s = s.replaceAll("\\b5\\b$", "v");
		s = s.replaceAll("\\b6\\b$", "vi");
		s = s.replaceAll("\\b7\\b$", "vii");
		if (NORM_CACHE.size() >= NORM_CACHE_LIMIT) NORM_CACHE.clear();
		NORM_CACHE.put(name, s);
		return s;
	}

	private static final java.util.concurrent.ConcurrentHashMap<String, String> NORM_CACHE =
			new java.util.concurrent.ConcurrentHashMap<>();
	private static final int NORM_CACHE_LIMIT = 4096;

	private static boolean getBool(Map<String, String> map, String key, boolean def) {
		String v = map.get(key.toLowerCase());
		if (v == null) return def;
		return v.equalsIgnoreCase("true") || v.equalsIgnoreCase("1") || v.equalsIgnoreCase("yes") || v.equalsIgnoreCase("on");
	}

	private static int getInt(Map<String, String> map, String key, int def) {
		String v = map.get(key.toLowerCase());
		if (v == null) return def;
		try { return Integer.parseInt(v); } catch (NumberFormatException e) { return def; }
	}

	private static String getString(Map<String, String> map, String key, String def) {
		String v = map.get(key.toLowerCase());
		return v == null ? def : v.trim();
	}

	private static int clampInt(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}
}
