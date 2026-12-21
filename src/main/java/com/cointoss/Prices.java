package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Item prices used to pick the most valuable result when Hypixel sends several
 * 50/50 messages at the same time.
 *
 * <p>The list lives in {@code config/cointoss/prices.txt} and is reloaded
 * automatically when the file changes, so it can be edited while playing.
 * Only the relative order matters.
 */
public final class Prices {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final Map<String, Long> PRICES = new LinkedHashMap<>();
	private static final Map<String, String> DISPLAY = new LinkedHashMap<>();

	/**
	 * Items that must never be recognized, even if an old prices.txt still lists
	 * them (crystal shards, renamed/removed items, old holiday items...).
	 */
	private static final Set<String> DENY = new HashSet<>();
	/** Old/renamed names mapped to their current canonical display name. */
	private static final Map<String, String> RENAMES = new HashMap<>();

	static {
		// Crystal shards are never 50/50 drops.
		addDeny("Ruby Crystal", "Amber Crystal", "Sapphire Crystal", "Jade Crystal", "Amethyst Crystal",
				"Topaz Crystal", "Jasper Crystal", "Opal Crystal", "Onyx Crystal", "Aquamarine Crystal",
				"Citrine Crystal", "Peridot Crystal");
		// Renamed / removed entries.
		addDeny("Shard of the Shredded", "Divan's Alloy", "Divan Alloy", "Divan Fragment", "Grizzly Salmon",
				"Soultwist Rune", "Bubba Blister", "Guardian Lucky Block", "Unfanged Vampire Part",
				"Fang-Tastic Chocolate Chip Cookie", "Fang-tastic Chocolate Chip",
				"Enchanted Book Bundle (Quantum III)", "Quantum III Book Bundle", "Quantum 3 Book Bundle",
				"Enchanted Book Bundle (The One)", "The One Book Bundle",
				"Ananke Feathers", "Ananke's Feather",
				"Bottle of Jyrre", "Blood God Crest",
				"McGrubber's Burger", "McGrubber's Burger (Variant)", "Mcgrubbers Burger", "McGrubbers Burger",
				"Legendary Scatha", "Epic Scatha", "Rare Scatha", "Uncommon Scatha");
		// Removed dyes.
		addDeny("Bingo Blue Dye", "Chocolate Dye", "Emerald Dye", "Jade Dye", "Pure Black Dye", "Pure Blue Dye",
				"Pure White Dye", "Pure Yellow Dye", "Sangria Dye");
		// Removed holiday items.
		addDeny("Skill XP Boost I Potion", "Skill XP Boost II Potion", "Skill XP Boost III Potion",
				"Skill XP Boost Potion", "Ice Rune", "Battle Disc", "Winter Disc",
				"Snow Minion I", "Snow Minion", "Grinch Minion Skin", "Gingerbread Man Minion Skin",
				"Santa Minion Skin", "Nutcracker (Furniture)", "Nutcracker", "Present Stack",
				"Tall Holiday Tree", "Gift the Fish", "Snow Suit Helmet", "Snow Suit Chestplate",
				"Snow Suit Leggings", "Snow Suit Boots", "Snow Suit Piece", "Golden Gift", "Winter Sack",
				"Krampus Helmet", "Fragmented Cryopowder", "Winter Island", "Snowman Pet");

		rename("Recombobulator", "Recombobulator 3000");
		rename("Auto Recombobulator", "Auto Recombobulator 3000");
		rename("Magmarizer VI", "Pyroclasm VI");
		rename("Scatha Pet", "Scatha");
		rename("Common Scatha", "Scatha");
	}

	private static void addDeny(String... names) {
		for (String n : names) {
			String k = normalize(n);
			if (!k.isEmpty()) DENY.add(k);
		}
	}

	private static void rename(String oldName, String newName) {
		RENAMES.put(normalize(oldName), newName);
	}

	private static Path file;
	private static long lastModified = Long.MIN_VALUE;
	private static long lastCheckMs = 0L;
	/** prices.txt is only stat'ed once per second instead of on every lookup. */
	private static final long CHECK_INTERVAL_MS = 1000L;

	private static final String DEFAULT_FILE = """
			# Coin Toss Overlay - precios para elegir el item mas caro
			# ------------------------------------------------------------------
			# Cuando Hypixel manda varios resultados del 50/50 a la vez, el mod
			# muestra una sola moneda: la del item con el precio mas alto.
			#
			# Lista APROXIMADA de referencia. Editala: se recarga sola en el
			# siguiente 50/50, incluso con el juego abierto.
			#
			# Formato:  Nombre del item = precio
			#   - Solo importa el orden relativo (numero mas alto = mas caro).
			#   - Si una linea NO lleva "=", se usa el orden del archivo.
			#   - No distingue mayusculas e ignora apostrofes, guiones, estrellas
			#     y prefijos de reforge: "Heroic Hyperion" encuentra "Hyperion".
			#   - Los items que no estan en la lista valen 0.
			#
			# Si un item no se detecta, agrega una linea con el nombre EXACTO que
			# aparece en el chat (sin colores ni numeros de cantidad).
			# ------------------------------------------------------------------

			Shattered Locket = 632000000
			Necron's Handle = 429000000
			Legendary Ender Dragon = 420000000
			Shadow Warp = 201000000
			Implosion = 200000000
			Wither Impact = 200000000
			Dark Claymore = 195000000
			Wither Shield = 187000000
			Primordial Eye = 155000000
			Legendary Bal = 100000000
			Chimera I = 100000000
			Overflux Capacitor = 100000000
			Judgement Core = 83300000
			Fatal Tempo I = 80000000
			Quick Claw = 70000000
			Giant's Sword = 52000000
			Aurora Staff = 50000000
			Wheel of Fate = 50000000
			High Class Archfiend Dice = 30000000
			Wither Chestplate = 30000000
			Overload I = 30000000
			Shadow Fury = 25000000
			Wither Leggings = 25000000
			Looting VII = 25000000
			Daedalus Stick = 25000000
			Shriveled Wasp = 21000000
			Necron's Chestplate = 20000000
			Warden Heart = 20000000
			Midas Jewel = 20000000
			Digested Mosquito = 20000000
			Wither Helmet = 20000000
			Paragon Shard = 20000000
			Primordial Shard = 20000000
			Soul of the Omega = 20000000
			Ever Regenerating Heart = 15000000
			Ensnared Snail = 10000000
			Legendary Flying Fish = 18500000
			Giant Killer VII = 15000000
			Molten Belt = 15000000
			Strong Mana 5 = 15000000
			Aurora Chestplate = 15000000
			Sharpness VII = 15000000
			Necron's Leggings = 15000000
			Fifth Master Star = 15000000
			Strong Mana V = 15000000
			Wither Boots = 15000000
			Giant Tooth = 15000000
			Duplex I = 15000000
			Crimson Chestplate = 15000000
			Crimson Leggings = 12000000
			Recombobulator 3000 = 12000000
			Aurora Leggings = 12000000
			Auto Recombobulator 3000 = 10000000
			Terror Chestplate = 10000000
			Ferocious Mana V = 10000000
			Protection VII = 10000000
			Aurora Helmet = 10000000
			Fourth Master Star = 10000000
			Epic Ender Dragon = 10000000
			Power VII = 10000000
			Molten Cloak = 10000000
			Crimson Helmet = 10000000
			Ferocious Mana 5 = 10000000
			Molten Necklace = 10000000
			Inferno I = 10000000
			Mana Vampire V = 10000000
			One For All I = 10000000
			Hardened Mana 5 = 8000000
			Aurora Boots = 8000000
			Molten Bracelet = 8000000
			Ice Spray Wand = 8000000
			Third Master Star = 8000000
			Precursor Eye = 8000000
			Crimson Boots = 8000000
			Fervor Chestplate = 8000000
			Terror Leggings = 8000000
			Hardened Mana V = 8000000
			Livid Dagger = 7000000
			Terror Helmet = 7000000
			Hollow Chestplate = 6000000
			Fervor Leggings = 6000000
			Terror Boots = 6000000
			Fervor Helmet = 5000000
			Shadow Assassin Chestplate = 5000000
			Hollow Leggings = 5000000
			Burning Kuudra Core = 5000000
			Last Breath = 5000000
			Second Master Star = 5000000
			Summoning Ring = 5000000
			Fire Aspect III = 5000000
			Hollow Helmet = 4000000
			Fervor Boots = 4000000
			Hollow Boots = 3000000
			Spirit Shortbow = 3000000
			Shadow Assassin Leggings = 3000000
			Exceedingly Rare Ender Artifact Upgrader = 3000000
			First Master Star = 3000000
			Hellstorm Wand = 3000000
			Necromancer Lord Chestplate = 3000000
			Wither Catalyst = 2680000
			Gemstone Mixture = 2080000
			Soulweaver Gloves = 2000000
			Legendary Megalodon = 2000000
			Kuudra Mandible = 2000000
			Master Skull Tier 5 = 2000000
			Necromancer Lord Leggings = 2000000
			Etherwarp Merger = 2000000
			Void Conqueror Enderman Skin = 2000000
			Wither Cloak Sword = 2000000
			Wither Blood = 2000000
			Shadow Assassin Cloak = 2000000
			Diamond Atom = 2000000
			Shadow Assassin Helmet = 2000000
			Spirit Wing = 2000000
			Spirit Mask = 2000000
			Master Skull Tier V = 2000000
			Fuming Potato Book = 1850000
			Shadow Assassin Boots = 1500000
			Necromancer Lord Helmet = 1500000
			Summoning Eye = 1390000
			Mandraa = 1000000
			Master Skull Tier IV = 1000000
			Baby Yeti = 1000000
			Pocket Espresso Machine = 1000000
			Precursor Gear = 1000000
			Ananke Feather = 1000000
			Fel Skull = 1000000
			Tormentor = 1000000
			Adaptive Blade = 1000000
			Ananke Shard = 1000000
			Spirit Sword = 1000000
			Subzero Inverter = 1000000
			Spirit Boots = 1000000
			Necromancer Lord Boots = 1000000
			Hollow Wand = 1000000
			Sadan's Brooch = 1000000
			Spirit Bone = 1000000
			Adaptive Chestplate = 1000000
			Treasure Talisman = 1000000
			Spirit Pet = 1000000
			Wilson's Engineering Plans = 1000000
			Master Skull Tier 4 = 1000000
			Adaptive Leggings = 700000
			Pyroclasm VI = 500000
			Fiery Burst Rune = 500000
			Emperor's Skull = 500000
			Epic Megalodon = 500000
			Spirit Stone = 500000
			Titanoboa Shed = 500000
			Master Skull Tier III = 500000
			Great White Shark Tooth = 500000
			Minos Relic = 500000
			Legendary Tarantula = 500000
			Legendary Magma Cube = 500000
			Fly Swatter = 500000
			Dwarf Turtle Shelmet = 500000
			Lucky Clover Core = 500000
			Legendary Slug = 500000
			Adaptive Helmet = 500000
			Legendary Rat = 500000
			Bonzo's Mask = 500000
			Epic Enderman = 500000
			Tier Boost Core = 500000
			Couture Rune = 500000
			Couture Rune I = 500000
			Epic Flying Fish = 500000
			Travel Scroll to Dragon's Nest = 500000
			Tarantula Talisman = 500000
			Snake Eyes = 500000
			Aspect of the Dragon = 500000
			Scythe Blade = 500000
			Adaptive Belt = 500000
			Master Skull Tier 3 = 500000
			Legendary Golem = 500000
			Bonzo's Staff = 500000
			Adaptive Boots = 400000
			Endstone Idol = 300000
			Tarantula Catalyst = 300000
			Master Skull Tier 2 = 300000
			Master Skull Tier II = 300000
			Revenant Catalyst = 300000
			Beheaded Horror = 300000
			Brimstone Handle = 200000
			Octopus Tendril = 200000
			Tiger Shark Tooth = 200000
			Flash I = 200000
			Water Hydra Head = 200000
			Snake Rune = 200000
			Darkness Within Rune = 200000
			Tiki Mask = 200000
			Master Skull Tier I = 150000
			Master Skull Tier 1 = 150000
			Pointy Eye = 100000
			Reinforced Netting = 100000
			Spooky Hook = 100000
			Beady Eyes = 100000
			Strong Wolf Catalyst = 100000
			Arachne's Necklace = 100000
			Isopod Husk = 100000
			End Rune = 100000
			Singed Powder = 100000
			Broken Radar = 100000
			Nature Spirit = 100000
			Fire in a Bottle = 100000
			Manti-core = 100000
			Epic Magma Cube = 100000
			Bookworm's Favorite Book = 100000
			Vampire Fang = 100000
			Shredded Sinew = 100000
			Severed Hand = 100000
			Squeaky Mousemat = 100000
			Epic Slug = 100000
			Farming For Dummies = 100000
			Dragon Claw = 100000
			Arack = 100000
			Pesterminator I = 100000
			Enchant Rune = 100000
			Arachne's Gloves = 100000
			Scuttler Shell = 100000
			Cretan Urn = 100000
			Epic Tarantula = 100000
			Severed Pincer = 100000
			Spirit Rune = 100000
			Festering Maggot = 100000
			Fire Protection VI = 100000
			Chain of End Times = 100000
			Squid Pet = 100000
			Flaming Fist = 100000
			Ink Splat = 100000
			Mound of Seagrass = 100000
			Epic Bal = 100000
			Shredded Line = 100000
			Dragon Horn = 100000
			Crown of Green = 100000
			Flying Pig = 100000
			Burnt Texts = 100000
			Epic Golem = 100000
			Vial of Venom = 100000
			Arachne's Chestplate = 100000
			Distant Echo = 100000
			Antique Remedies = 100000
			Runebook = 100000
			Big Brain III = 100000
			Arachne's Belt = 100000
			True Ice = 100000
			Arachne's Leggings = 100000
			Arachne's Fang = 100000
			Radioactive Vial = 100000
			Sinful Dice = 100000
			Green Bandana = 100000
			Hilt of Revelations = 100000
			Guardian Pet = 100000
			Rare Flying Fish = 100000
			Squeaky Toy = 100000
			Deep Sea Orb = 100000
			Seared Escargot = 100000
			Bowl Of Fresh Air = 100000
			Flawless Gemstone = 100000
			Chirping Stereo = 100000
			Pack Master Shard = 100000
			Packmaster Shard = 100000
			Slayen't Ring = 100000
			Enderman Cortex Rewriter = 100000
			Furball = 100000
			Rare Enderman = 100000
			Arachne's Cloak = 100000
			Arachne's Helmet = 100000
			Vicious III = 100000
			Brain Food = 100000
			Blue Shark Tooth = 100000
			Fateful Stinger = 100000
			Plasma Nucleus = 100000
			Shimmering Wool = 100000
			Arachne's Boots = 100000
			Magma Core = 100000
			Vibrant Coral = 100000
			Atmospheric Filter = 100000
			Crochet Tiger Plushie = 100000
			Water Hyacinth = 100000
			Troubled Bubble = 100000
			Red Claw Egg = 100000
			Hound Pet = 100000
			Walnut = 100000
			Lucky Hoof = 100000
			Potato Talisman = 50000
			Harvesting VI = 50000
			Smite VI = 50000
			Ice Cold I = 50000
			Frozen Scute = 50000
			Caged Wisp = 50000
			Prince's Crown Jewel = 50000
			Potato Spreading = 50000
			Critical VI = 50000
			Pickonimbus 2000 = 50000
			Uncommon Enderman = 50000
			Dwarven O's Gemstone Grahams = 50000
			Fortune IV = 50000
			Sunset I = 50000
			Nurse Shark Tooth = 50000
			Claw Fossil = 50000
			Lapidary I = 50000
			Wriggling Larva = 50000
			Endstone Idol = 50000
			Counter Strike V = 50000
			Precious Pearl = 50000
			Bane of Arthropods VI = 50000
			Enchanted Baked Potato = 50000
			Littlefoots Fluff = 50000
			Littlefoot's Fluff = 50000
			Scatha = 50000
			Recall Potion = 50000
			Dwarven O's Metallic Minis = 50000
			Rare Foraging Growth Boost = 50000
			Locust Larva = 50000
			Clipped Wings = 50000
			Jaderald = 50000
			Dragon Scale = 50000
			Enchanted Cooked Porkchop = 50000
			Dwarven O's Block Bran = 50000
			Archfiend Dice = 50000
			Edible Seaweed = 50000
			Common Enderman = 50000
			Mantid Claw = 50000
			Helix Fossil = 50000
			# --- Dyes (added) ---
			Aquamarine Dye = 100000
			Archfiend Dye = 100000
			Bone Dye = 100000
			Brass Dye = 100000
			Brick Red Dye = 100000
			Byzantium Dye = 100000
			Carmine Dye = 100000
			Celadon Dye = 100000
			Celeste Dye = 100000
			Cyclamen Dye = 100000
			Dark Purple Dye = 100000
			Dung Dye = 100000
			Flame Dye = 100000
			Fossil Dye = 100000
			Frostbitten Dye = 100000
			Holly Dye = 100000
			Iceberg Dye = 100000
			Livid Dye = 100000
			Mango Dye = 100000
			Matcha Dye = 100000
			Midnight Dye = 100000
			Mocha Dye = 100000
			Mythological Dye = 100000
			Nadeshiko Dye = 100000
			Necron Dye = 100000
			Nyanza Dye = 100000
			Pearlescent Dye = 100000
			Pelt Dye = 100000
			Periwinkle Dye = 100000
			Secret Dye = 100000
			Tentacle Dye = 100000
			Treasure Dye = 100000
			Wild Strawberry Dye = 100000

			# --- Extra items (added, if missing) ---
			Bobbin Scriptures = 100000
			Scarf's Studies = 100000
			Spirit Bow = 3000000
			Dark Orb = 1000000
			Sixth Master Star = 15000000
			Seventh Master Star = 30000000
			Scythe Blade = 500000
			Severed Hand = 100000
			Revenant Catalyst = 300000
			Tarantula Web = 100000
			End Stone Idol = 50000
			Void Conqueror Enderman Skin = 2000000
			Red Claw Egg = 100000
			Grizzly Bait = 100000

			# --- Requested ensure-present items ---
			Magma Lord Fragment = 1000000
			Radioactive Vial = 100000
			Flash I = 200000
			Epic Ender Dragon = 10000000
			Legendary Ender Dragon = 420000000
			Epic EXP Boost = 100000
			Epic Combat EXP Boost = 100000
			Epic Fishing EXP Boost = 100000
			Bal = 100000000
			Enderman = 500000
			Hound = 100000
			""";

	private Prices() {
	}

	/** Removes the "Enchanted Book (X)" wrapper, keeping just the enchant name. */
	public static String unwrapEnchantedBook(String value) {
		if (value == null) return "";
		String s = value.trim();
		if (s.length() > 16 && s.regionMatches(true, 0, "Enchanted Book (", 0, 16) && s.endsWith(")")) {
			String inner = s.substring(16, s.length() - 1).trim();
			if (!inner.isEmpty()) return inner;
		}
		return s;
	}

	/** Creates the config file (first run) and loads it. */
	public static void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("prices.txt");

			if (!Files.exists(file)) {
				Files.writeString(file, DEFAULT_FILE, StandardCharsets.UTF_8);
			}

			reloadIfNeeded();
		} catch (Exception exception) {
			LOGGER.warn("Could not read the price list, using the built-in one", exception);
			parse(List.of(DEFAULT_FILE.split("\\R")));
		}
	}

	/** Price of an item, or 0 when it is not listed. */
	public static long of(String itemName) {
		reloadIfNeeded();

		String key = canonical(itemName);

		if (key.isEmpty() || isDenied(key)) {
			return 0L;
		}

		Long exact = PRICES.get(key);

		if (exact != null) {
			return exact;
		}

		// Reforges / extra words: keep the longest configured name contained in it.
		long best = 0L;
		int bestLength = -1;

		for (Map.Entry<String, Long> entry : PRICES.entrySet()) {
			String name = entry.getKey();

			if (name.length() >= 4 && key.contains(name) && name.length() > bestLength) {
				best = entry.getValue();
				bestLength = name.length();
			}
		}

		return best;
	}

	/** Whether this item is in the configured list. */
	public static boolean isKnown(String itemName) {
		return of(itemName) > 0L;
	}

	/** Finds the configured item name contained in a text, preferring the longest match. */
	public static String findKnownInText(String text) {
		reloadIfNeeded();
		String haystack = normalize(text);
		if (haystack.isEmpty() || isDenied(haystack)) return "";
		String best = "";
		for (String name : PRICES.keySet()) {
			if (name.length() < 4) continue;
			if (DENY.contains(name)) continue;
			if (haystack.contains(name) && name.length() > best.length()) {
				best = name;
			}
		}
		return best;
	}

	private static void reloadIfNeeded() {
		if (file == null) {
			return;
		}
		long nowMs = System.currentTimeMillis();
		if (nowMs - lastCheckMs < CHECK_INTERVAL_MS) {
			return;
		}
		lastCheckMs = nowMs;

		try {
			long modified = Files.getLastModifiedTime(file).toMillis();

			if (modified == lastModified) {
				return;
			}

			lastModified = modified;
			parse(Files.readAllLines(file, StandardCharsets.UTF_8));
		} catch (IOException exception) {
			LOGGER.warn("Could not reload the price list", exception);
		}
	}

	private static void parse(List<String> lines) {
		PRICES.clear();
		DISPLAY.clear();
		long implicit = 1_000_000_000L;

		for (String raw : lines) {
			String line = raw.trim();

			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}

			String name;
			long price;
			int eq = line.indexOf('=');

			if (eq >= 0) {
				name = line.substring(0, eq).trim();
				price = parsePrice(line.substring(eq + 1).trim());
			} else {
				// No explicit price: honour the order of the file.
				name = line;
				price = implicit;
				implicit -= 1_000_000L;
			}

			if (name.isEmpty() || price <= 0L) continue;

			name = unwrapEnchantedBook(name);
			String k = normalize(name);
			if (k.isEmpty() || isDenied(k)) continue;

			String renamed = RENAMES.get(k);
			if (renamed != null) {
				k = normalize(renamed);
				name = renamed;
				if (k.isEmpty() || isDenied(k)) continue;
			}

			Long prev = PRICES.get(k);
			if (prev == null) {
				PRICES.put(k, price);
				DISPLAY.put(k, name);
			} else if (price > prev) {
				// Old alias and current name both present: keep the highest value.
				PRICES.put(k, price);
			}
		}

		if (PRICES.isEmpty()) {
			parse(List.of(DEFAULT_FILE.split("\\R")));
		}
	}

	private static long parsePrice(String value) {
		try {
			return Long.parseLong(value.replace(",", "").replace("_", "").replace(".", "").trim());
		} catch (NumberFormatException exception) {
			return 0L;
		}
	}

	private static boolean isDenied(String normalizedKey) {
		if (normalizedKey == null || normalizedKey.isEmpty()) return false;
		for (String d : DENY) {
			if (d.isEmpty()) continue;
			if (normalizedKey.equals(d) || (d.length() >= 4 && normalizedKey.contains(d))) return true;
		}
		return false;
	}

	private static String normalize(String value) {
		if (value == null) {
			return "";
		}

		// Colours, stars, brackets, apostrophes and dashes are ignored, so
		// "Heroic Necron's Handle *****" still matches "Necron's Handle".
		String s = unwrapEnchantedBook(value).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
		s = s.replaceAll("\\b1\\b$", "i");
		s = s.replaceAll("\\b2\\b$", "ii");
		s = s.replaceAll("\\b3\\b$", "iii");
		s = s.replaceAll("\\b4\\b$", "iv");
		s = s.replaceAll("\\b5\\b$", "v");
		s = s.replaceAll("\\b6\\b$", "vi");
		s = s.replaceAll("\\b7\\b$", "vii");
		return s;
	}

	/** normalize() + alias resolution (Recombobulator -> Recombobulator 3000, etc.). */
	private static String canonical(String value) {
		String k = normalize(value);
		String renamed = RENAMES.get(k);
		return renamed == null ? k : normalize(renamed);
	}

	/** Items currently loaded, for debugging / menu. */
	public static List<String> names() {
		reloadIfNeeded();
		return new ArrayList<>(PRICES.keySet());
	}

	/** Display name for a normalized key (best effort). */
	public static String displayName(String normalizedKeyOrName) {
		reloadIfNeeded();
		String k = canonical(normalizedKeyOrName);
		String v = DISPLAY.get(k);
		if (v != null && !v.isEmpty()) return unwrapEnchantedBook(v);
		// fallback: title-case-ish from key
		if (k.isEmpty()) return normalizedKeyOrName == null ? "" : unwrapEnchantedBook(normalizedKeyOrName);
		String[] parts = k.split(" ");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (sb.length() > 0) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0)));
			if (p.length() > 1) sb.append(p.substring(1));
		}
		return sb.toString();
	}

	/** Exposed normalizer for dedupe keys. */
	public static final class PricesKey {
		private PricesKey() {}
		public static String normalize(String value) {
			return Prices.canonical(value);
		}
	}
}
