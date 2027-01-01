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
	public static boolean femmeSouleEnabled = false; // Femme Soule Mode (50/50 tab)
	// Always on (no menu toggles).
	public static boolean soundsEnabled = true;
	public static boolean showEffects = true;
	public static boolean boopEnabled = true;
	// Hud tab
	public static boolean hudShowHeldItemThirdPerson = true; // render first-person held item/hand while in F5
	public static int coinVolumePercent = 50; // coin toss sounds
	public static int femmeVolumePercent = 50; // Femme Soule spawn sound (separate slider)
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
	// Waypoints menu memory (expanded category/waypoint and scroll).
	public static int lastWpExpandedCategory = -1;
	public static int lastWpEditingWaypoint = -1;
	public static int lastWpScroll = 0;
	// Block Changer menu memory (expanded category/editor and scroll).
	public static int lastBcExpandedCategory = -1;
	public static int lastBcEditingRule = -1;
	public static int lastBcEditingPosition = -1;
	public static int lastBcScroll = 0;

	// Mineshaft / Vanguard party mechanic
	public static boolean mineshaftHudEnabled = true;
	public static double mineshaftHudScale = 1.0;
	public static int mineshaftHudX = -1; // -1 => default centered position
	public static int mineshaftHudY = -1;
	public static boolean vanguardEnabled = true;
	public static int vanguardMaxInvites = 3; // 1..3 players invited per vanguard
	public static String bridgeBotName = "Kalihmortime";

	// Ragnarock mechanic
	public static boolean ragnarockEnabled = true;
	public static String ragnarockText = "Casted!";
	public static double ragnarockTextSeconds = 1.5; // supports milliseconds, e.g. 0.2
	public static boolean ragnarockShowBuff = true;
	public static boolean ragnarockShowCooldown = true;
	public static boolean ragnarockMageEnabled = false;
	public static int ragnarockMageLevel = 50; // 1..50, only used when mage is enabled
	public static double ragnarockHudScale = 1.0;
	public static int ragnarockHudX = -1; // -1 => default centered position
	public static int ragnarockHudY = -1;
	// Big movable cast text (separate from the damage/cooldown HUD)
	public static double ragnarockTextScale = 2.5;
	public static int ragnarockTextX = -1; // -1 => screen center
	public static int ragnarockTextY = -1;
	public static String ragnarockSound = RagnarockSound.DEFAULT_KEY;
	public static int ragnarockVolumePercent = 80;
	public static boolean ragnarockMuteDefaultHowl = false; // mute wolf.howl1/howl2 after CASTING IN 1s
	public static String ragnarockCountdownMode = RagnarockCountdownMode.DEFAULT_KEY; // first3 | one | each

	// Dragon Profit Tracker tab
	public static String lastDragonProfitScope = "TOTAL"; // SESSION | TOTAL (menu selector + HUD)
	public static boolean archfiendHelmetEnabled = true; // ON: chat duplicate/delete tracker; OFF: inventory obtained tracker
	public static boolean dragonProfitHudEnabled = true;
	public static double dragonProfitHudScale = 1.0;
	public static int dragonProfitHudX = -1; // -1 => default centered position
	public static int dragonProfitHudY = -1;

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
			femmeSouleEnabled = getBool(map, "femmeSouleEnabled", femmeSouleEnabled);
			// Forced on by design
			soundsEnabled = true;
			showEffects = true;
			boopEnabled = getBool(map, "boopEnabled", boopEnabled);
			hudShowHeldItemThirdPerson = getBool(map, "hudShowHeldItemThirdPerson", hudShowHeldItemThirdPerson);
			int old = getInt(map, "volumePercent", coinVolumePercent);
			coinVolumePercent = clampInt(getInt(map, "coinVolumePercent", old), 0, 100);
			femmeVolumePercent = clampInt(getInt(map, "femmeVolumePercent", femmeVolumePercent), 0, 100);
			boopVolumePercent = clampInt(getInt(map, "boopVolumePercent", coinVolumePercent), 0, 100);
			language = getString(map, "language", language);
			if (!"en".equalsIgnoreCase(language)) language = "es";
			loadDisabledItems(map.get("disableditems"));
			// Tab 5 (Slayer) and tab 6 (Boop) were removed; never land on them.
			int savedTab = clampInt(getInt(map, "lastMenuTab", lastMenuTab), 0, 12);
			lastMenuTab = savedTab == 5 ? 0 : (savedTab == 6 ? 9 : savedTab);
			lastDropsCat = Math.max(0, getInt(map, "lastDropsCat", lastDropsCat));
			lastDropsGroup = Math.max(0, getInt(map, "lastDropsGroup", lastDropsGroup));
			lastDropsScroll = Math.max(0, getInt(map, "lastDropsScroll", lastDropsScroll));
			String hs = getString(map, "lastHistoryScope", lastHistoryScope);
			lastHistoryScope = "SESSION".equalsIgnoreCase(hs) ? "SESSION" : "TOTAL";
			lastHistoryPage = Math.max(0, getInt(map, "lastHistoryPage", lastHistoryPage));
			lastWpExpandedCategory = Math.max(-1, getInt(map, "lastWpExpandedCategory", lastWpExpandedCategory));
			lastWpEditingWaypoint = Math.max(-1, getInt(map, "lastWpEditingWaypoint", lastWpEditingWaypoint));
			lastWpScroll = Math.max(0, getInt(map, "lastWpScroll", lastWpScroll));
			lastBcExpandedCategory = Math.max(-1, getInt(map, "lastBcExpandedCategory", lastBcExpandedCategory));
			lastBcEditingRule = Math.max(-1, getInt(map, "lastBcEditingRule", lastBcEditingRule));
			lastBcEditingPosition = Math.max(-1, getInt(map, "lastBcEditingPosition", lastBcEditingPosition));
			lastBcScroll = Math.max(0, getInt(map, "lastBcScroll", lastBcScroll));

			mineshaftHudEnabled = getBool(map, "mineshaftHudEnabled", mineshaftHudEnabled);
			mineshaftHudScale = clampDouble(getDouble(map, "mineshaftHudScale", mineshaftHudScale), 0.4, 4.0);
			int mhx = getInt(map, "mineshaftHudX", mineshaftHudX);
			int mhy = getInt(map, "mineshaftHudY", mineshaftHudY);
			mineshaftHudX = mhx < 0 ? -1 : mhx;
			mineshaftHudY = mhy < 0 ? -1 : mhy;
			vanguardEnabled = getBool(map, "vanguardEnabled", vanguardEnabled);
			vanguardMaxInvites = clampInt(getInt(map, "vanguardMaxInvites", vanguardMaxInvites), 1, 3);
			String bot = getString(map, "bridgeBotName", bridgeBotName);
			bridgeBotName = (bot == null || bot.isBlank()) ? "Kalihmortime" : bot.trim();

			ragnarockEnabled = getBool(map, "ragnarockEnabled", ragnarockEnabled);
			ragnarockText = getString(map, "ragnarockText", ragnarockText);
			ragnarockTextSeconds = clampDouble(getDouble(map, "ragnarockTextSeconds", ragnarockTextSeconds), 0.05, 60.0);
			ragnarockShowBuff = getBool(map, "ragnarockShowBuff", ragnarockShowBuff);
			ragnarockShowCooldown = getBool(map, "ragnarockShowCooldown", ragnarockShowCooldown);
			ragnarockMageEnabled = getBool(map, "ragnarockMageEnabled", ragnarockMageEnabled);
			ragnarockMageLevel = clampInt(getInt(map, "ragnarockMageLevel", ragnarockMageLevel), 1, 50);
			ragnarockHudScale = clampDouble(getDouble(map, "ragnarockHudScale", ragnarockHudScale), 0.4, 4.0);
			int rx = getInt(map, "ragnarockHudX", ragnarockHudX);
			int ry = getInt(map, "ragnarockHudY", ragnarockHudY);
			ragnarockHudX = rx < 0 ? -1 : rx;
			ragnarockHudY = ry < 0 ? -1 : ry;
			ragnarockTextScale = clampDouble(getDouble(map, "ragnarockTextScale", ragnarockTextScale), 0.4, 4.0);
			int rtx = getInt(map, "ragnarockTextX", ragnarockTextX);
			int rty = getInt(map, "ragnarockTextY", ragnarockTextY);
			ragnarockTextX = rtx < 0 ? -1 : rtx;
			ragnarockTextY = rty < 0 ? -1 : rty;
			ragnarockSound = RagnarockSound.byKey(getString(map, "ragnarockSound", ragnarockSound)).key();
			ragnarockVolumePercent = clampInt(getInt(map, "ragnarockVolumePercent", ragnarockVolumePercent), 0, 100);
			ragnarockMuteDefaultHowl = getBool(map, "ragnarockMuteDefaultHowl", ragnarockMuteDefaultHowl);
			ragnarockCountdownMode = RagnarockCountdownMode.parse(
					getString(map, "ragnarockCountdownMode", ragnarockCountdownMode)).key();

			String dragonScope = getString(map, "lastDragonProfitScope", lastDragonProfitScope);
			lastDragonProfitScope = "SESSION".equalsIgnoreCase(dragonScope) ? "SESSION" : "TOTAL";
			archfiendHelmetEnabled = getBool(map, "archfiendHelmetEnabled", archfiendHelmetEnabled);
			dragonProfitHudEnabled = getBool(map, "dragonProfitHudEnabled", dragonProfitHudEnabled);
			dragonProfitHudScale = clampDouble(getDouble(map, "dragonProfitHudScale", dragonProfitHudScale), 0.4, 4.0);
			int dx = getInt(map, "dragonProfitHudX", dragonProfitHudX);
			int dy = getInt(map, "dragonProfitHudY", dragonProfitHudY);
			dragonProfitHudX = dx < 0 ? -1 : dx;
			dragonProfitHudY = dy < 0 ? -1 : dy;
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
					+ "femmeSouleEnabled=" + femmeSouleEnabled + "\n"
					+ "soundsEnabled=" + soundsEnabled + "\n"
					+ "showEffects=" + showEffects + "\n"
					+ "boopEnabled=" + boopEnabled + "\n"
					+ "hudShowHeldItemThirdPerson=" + hudShowHeldItemThirdPerson + "\n"
					+ "coinVolumePercent=" + coinVolumePercent + "\n"
					+ "femmeVolumePercent=" + femmeVolumePercent + "\n"
					+ "boopVolumePercent=" + boopVolumePercent + "\n"
					+ "language=" + language + "\n"
					+ "disabledItems=" + saveDisabledItems() + "\n"
					+ "lastMenuTab=" + lastMenuTab + "\n"
					+ "lastDropsCat=" + lastDropsCat + "\n"
					+ "lastDropsGroup=" + lastDropsGroup + "\n"
					+ "lastDropsScroll=" + lastDropsScroll + "\n"
					+ "lastHistoryScope=" + lastHistoryScope + "\n"
					+ "lastHistoryPage=" + lastHistoryPage + "\n"
					+ "lastWpExpandedCategory=" + lastWpExpandedCategory + "\n"
					+ "lastWpEditingWaypoint=" + lastWpEditingWaypoint + "\n"
					+ "lastWpScroll=" + lastWpScroll + "\n"
					+ "lastBcExpandedCategory=" + lastBcExpandedCategory + "\n"
					+ "lastBcEditingRule=" + lastBcEditingRule + "\n"
					+ "lastBcEditingPosition=" + lastBcEditingPosition + "\n"
					+ "lastBcScroll=" + lastBcScroll + "\n"
					+ "mineshaftHudEnabled=" + mineshaftHudEnabled + "\n"
					+ "mineshaftHudScale=" + mineshaftHudScale + "\n"
					+ "mineshaftHudX=" + mineshaftHudX + "\n"
					+ "mineshaftHudY=" + mineshaftHudY + "\n"
					+ "vanguardEnabled=" + vanguardEnabled + "\n"
					+ "vanguardMaxInvites=" + vanguardMaxInvites + "\n"
					+ "bridgeBotName=" + (bridgeBotName == null ? "" : bridgeBotName) + "\n"
					+ "ragnarockEnabled=" + ragnarockEnabled + "\n"
					+ "ragnarockText=" + (ragnarockText == null ? "" : ragnarockText) + "\n"
					+ "ragnarockTextSeconds=" + ragnarockTextSeconds + "\n"
					+ "ragnarockShowBuff=" + ragnarockShowBuff + "\n"
					+ "ragnarockShowCooldown=" + ragnarockShowCooldown + "\n"
					+ "ragnarockMageEnabled=" + ragnarockMageEnabled + "\n"
					+ "ragnarockMageLevel=" + ragnarockMageLevel + "\n"
					+ "ragnarockHudScale=" + ragnarockHudScale + "\n"
					+ "ragnarockHudX=" + ragnarockHudX + "\n"
					+ "ragnarockHudY=" + ragnarockHudY + "\n"
					+ "ragnarockTextScale=" + ragnarockTextScale + "\n"
					+ "ragnarockTextX=" + ragnarockTextX + "\n"
					+ "ragnarockTextY=" + ragnarockTextY + "\n"
					+ "ragnarockSound=" + (ragnarockSound == null ? RagnarockSound.DEFAULT_KEY : ragnarockSound) + "\n"
					+ "ragnarockVolumePercent=" + ragnarockVolumePercent + "\n"
					+ "ragnarockMuteDefaultHowl=" + ragnarockMuteDefaultHowl + "\n"
					+ "ragnarockCountdownMode=" + RagnarockCountdownMode.parse(ragnarockCountdownMode).key() + "\n"
					+ "lastDragonProfitScope=" + lastDragonProfitScope + "\n"
					+ "archfiendHelmetEnabled=" + archfiendHelmetEnabled + "\n"
					+ "dragonProfitHudEnabled=" + dragonProfitHudEnabled + "\n"
					+ "dragonProfitHudScale=" + dragonProfitHudScale + "\n"
					+ "dragonProfitHudX=" + dragonProfitHudX + "\n"
					+ "dragonProfitHudY=" + dragonProfitHudY + "\n";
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
		String s = ItemNames.normalizeKey(name);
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

	private static double getDouble(Map<String, String> map, String key, double def) {
		String v = map.get(key.toLowerCase());
		if (v == null) return def;
		try {
			double parsed = Double.parseDouble(v.replace(',', '.'));
			return Double.isFinite(parsed) ? parsed : def;
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static int clampInt(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}

	private static double clampDouble(double v, double min, double max) {
		return Math.max(min, Math.min(max, v));
	}
}
