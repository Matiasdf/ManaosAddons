package com.cointoss;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Curated catalog of 50/50-relevant SkyBlock items, grouped for the menu.
 * Names must match the configured/known item names (Prices normalize handles minor differences).
 */
public final class ItemCatalog {
	public record Item(String name, String source) { public Item(String name){ this(name,""); } }
	public record Group(String nameEs, String nameEn, String source, List<Item> items) { public Group(String nameEs,String nameEn,List<Item> items){ this(nameEs,nameEn,"",items);}
		public String name() { return I18n.es() ? nameEs : nameEn; }
	}
	public record Category(String nameEs, String nameEn, List<Group> groups) {
		public String name() { return I18n.es() ? nameEs : nameEn; }
	}

	private static List<Category> CATS;

	private ItemCatalog() {}

	/**
	 * Searches the whole catalog by name (normalized, every whitespace-separated token
	 * must match). Results are de-duplicated and sorted by rarity, highest first.
	 * Each result carries its resolved source for display in the Drops menu.
	 */
	public static List<Item> search(String query) {
		String normalized = Config.normItem(query);
		if (normalized.isEmpty()) return new ArrayList<>();
		String[] tokens = normalized.split(" ");
		List<Item> out = new ArrayList<>();
		for (SearchEntry entry : searchIndex()) {
			boolean ok = true;
			for (String token : tokens) {
				if (!token.isEmpty() && !entry.key().contains(token)) { ok = false; break; }
			}
			if (!ok) continue;
			out.add(new Item(entry.item().name(), entry.source()));
		}
		out.sort(Comparator.comparingInt((Item it) -> Rarity.rank(it.name())).reversed()
				.thenComparing(it -> it.name().toLowerCase(java.util.Locale.ROOT)));
		return out;
	}

	private record SearchEntry(Item item, String key, String source) {}

	private static List<SearchEntry> SEARCH_INDEX;

	/** Pre-normalized, de-duplicated catalog once; searches never re-run regexes per item. */
	private static synchronized List<SearchEntry> searchIndex() {
		if (SEARCH_INDEX == null) {
			List<SearchEntry> idx = new ArrayList<>();
			java.util.Set<String> seen = new java.util.HashSet<>();
			for (Category c : categories()) {
				for (Group g : c.groups()) {
					for (Item it : g.items()) {
						String key = Config.normItem(it.name());
						if (key.isEmpty() || !seen.add(key)) continue;
						String src = (it.source() == null || it.source().isEmpty()) ? g.source() : it.source();
						idx.add(new SearchEntry(it, key, src == null ? "" : src));
					}
				}
			}
			SEARCH_INDEX = idx;
		}
		return SEARCH_INDEX;
	}

	public static synchronized List<Category> categories() {
		if (CATS == null) CATS = build();
		return CATS;
	}


	/** True when the item exists in the drops catalog. */
	public static boolean contains(String itemName) {
		String k = Prices.PricesKey.normalize(itemName);
		if (k.isEmpty()) return false;
		for (Category c : categories()) {
			for (Group g : c.groups()) {
				for (Item it : g.items()) {
					if (k.equals(Prices.PricesKey.normalize(it.name()))) return true;
				}
			}
		}
		return false;
	}
	private static Item i(String n) { return new Item(n, ""); }
	private static Item i(String n, String src) { return new Item(n, src); }
	private static Group g(String es, String en, Item... items) { return new Group(es, en, "", sortRarity(Arrays.asList(items))); }
	private static Group g(String es, String en, String source, Item... items) { return new Group(es, en, source, sortRarity(Arrays.asList(items))); }
	// group without rarity sort (keeps explicit order)
	private static Group go(String es, String en, String source, Item... items) { return new Group(es, en, source, Arrays.asList(items)); }
	private static Category c(String es, String en, Group... groups) { return new Category(es, en, Arrays.asList(groups)); }

	private static List<Item> sortRarity(List<Item> items) {
		List<Item> out = new ArrayList<>(items);
		out.sort(Comparator.comparingInt((Item it) -> Rarity.rank(it.name())).reversed()
				.thenComparing(it -> it.name().toLowerCase()));
		return out;
	}

	private static List<Category> build() {
		List<Category> out = new ArrayList<>();

		out.add(c("Slayers", "Slayers",
			go("Revenant Horror", "Revenant Horror", "Zombie Slayer (Revenant Horror)",
				i("Matcha Dye"), i("Warden Heart"), i("Severed Hand"), i("Shredded Sinew"), i("Scythe Blade"), i("Festering Maggot"),
				i("Revenant Horror Skull"), i("Revenant Catalyst"), i("Smite VI"),
				i("Beheaded Horror"), i("Undead Catalyst"), i("Pestilence Rune"), i("Revenant Viscera"), i("Foul Flesh"), i("Revenant Flesh"),
				i("Paragon Shard")),
			go("Tarantula Broodfather", "Tarantula Broodfather", "Spider Slayer (Tarantula Broodfather)",
				i("Brick Red Dye"),
				i("Primordial Eye"),
				i("Shriveled Wasp"),
				i("Ensnared Snail"),
				i("Vial of Venom"),
				i("Digested Mosquito"),
				i("Paragon Shard"),
				i("Bite Rune"),
				i("Bane of Arthropods VI"),
				i("Fly Swatter"),
				i("Tarantula Talisman"),
				i("Darkness Within Rune"),
				i("Tarantula Catalyst"),
				i("Spider Catalyst"),
				i("Primordial Shard"),
				i("Toxic Arrow Poison"),
				i("Tarantula Silk"),
				i("Tarantula Web")),
			go("Sven Packmaster", "Sven Packmaster", "Wolf Slayer (Sven Packmaster)",
				i("Celeste Dye"),
				i("Plasma Nucleus"),
				i("Soul of the Omega"),
				i("Nature Spirit"),
				i("Pointy Eye"),
				i("Overflux Capacitor"),
				i("Bowl of Fresh Air"),
				i("Slayen't Ring"),
				i("Couture Rune"),
				// Park items moved here (middle-ish) - skip Wolf Tooth/Golden Tooth duplicates
				i("Enchanted Dark Oak Log"),
				i("Enchanted Jungle Log"),
				i("Enchanted Acacia Log"),
				i("Weak Wolf Catalyst"),
				i("Hound"),
				i("Travel Scroll to the Howling Cave"),
				i("Ever Regenerating Heart"),
				i("Red Claw Egg"),
				i("Paragon Shard"),
				i("Spirit Rune"),
				i("Critical VI"),
				i("Butcher VI"),
				i("Furball"),
				i("Packmaster Shard"),
				i("Golden Tooth"),
				i("Hamster Wheel"),
				i("Wolf Tooth")),
			go("Voidgloom Seraph", "Voidgloom Seraph", "Enderman Slayer (Voidgloom Seraph)",
				i("Enderman"),
				i("Byzantium Dye"),
				i("Judgement Core"),
				i("Exceedingly Rare Ender Artifact Upgrade"),
				i("Enchant Rune"),
				i("End Stone Idol"),
				i("Paragon Shard"),
				i("Etherwarp Merger"),
				i("Pocket Espresso Machine"),
				i("End Rune"),
				i("Handy Blood Chalice"),
				i("Sinful Dice"),
				i("Void Conqueror Enderman Skin"),
				i("Endersnake Rune"),
				i("Big Brain III"),
				i("Mana Steal I"),
				i("Smarty Pants I"),
				i("Transmission Tuner"),
				i("Summoning Eye"),
				i("Hazmat Enderman"),
				i("Twilight Arrow Poison"),
				i("Null Atom"),
				i("Null Sphere")),
			go("Inferno Demonlord", "Inferno Demonlord", "Blaze Slayer (Inferno Demonlord)",
				i("Flame Dye"),
				i("Sharpness VII"),
				i("High Class Archfiend Dice"),
				i("Archfiend Dice"),
				i("Paragon Shard"),
				i("Subzero Inverter"),
				i("Wilson's Engineering Plans"),
				i("Fiery Burst Rune"),
				i("Smoldering VI"),
				i("Scorched Books"),
				i("Duplex I"),
				i("Inferno Demonlord Shard"),
				i("Lavatears Rune"),
				i("Mana Disintegrator"),
				i("Kelvin Inverter"),
				i("Scorched Power Crystal"),
				i("Fine Opal Gemstone"),
				i("Enchanted Blaze Powder"),
				i("Bundle of Magma Arrows"),
				i("Wisp's Ice-Flavored Water I Splash Potion"),
				i("Gabagool Distillate"),
				i("Derelict Ashe"))
		));

		out.add(c("Dungeons", "Dungeons",
			go("F1/M1 - Bonzo", "F1/M1 - Bonzo", "Catacombs F1/M1 (Bonzo)",
				i("Bonzo's Staff"), i("Ultimate Jerry I"), i("Master Skull - Tier 1"), i("Fuming Potato Book"),
				i("Bank I"), i("Recombobulator 3000"), i("Bonzo's Mask"), i("Balloon Snake"), i("Red Nose"),
				i("Hot Potato Book"), i("Feather Falling VI"), i("Infinite Quiver VI"), i("Combo I"),
				i("No Pain No Gain I"), i("Necromancer's Brooch"), i("Rejuvenate I"), i("Bonzo Shard")),
			go("F2/M2 - Scarf", "F2/M2 - Scarf", "Catacombs F2/M2 (Scarf)",
				i("Red Scarf"), i("Adaptive Blade"), i("Bank I"), i("Master Skull - Tier 2"), i("Recombobulator 3000"),
				i("Adaptive Belt"), i("Fuming Potato Book"), i("Scarf's Studies"), i("Hot Potato Book"),
				i("Combo I"), i("No Pain No Gain I"), i("Necromancer's Brooch"), i("Ultimate Wise I"), i("Rejuvenate I")),
			go("F3/M3 - Professor", "F3/M3 - Professor", "Catacombs F3/M3 (The Professor)",
				i("Adaptive Chestplate"), i("Adaptive Leggings"), i("First Master Star"), i("Ultimate Jerry II"),
				i("Adaptive Helmet"), i("Adaptive Boots"), i("Fuming Potato Book"), i("Master Skull - Tier 3"),
				i("Combo I"), i("No Pain No Gain I"), i("Bank II"), i("Ultimate Wise I"), i("Wisdom I"),
				i("Last Stand I"), i("Rejuvenate II")),
			go("F4/M4 - Thorn", "F4/M4 - Thorn", "Catacombs F4/M4 (Thorn)",
				i("Spirit Mask"), i("Spirit Boots"), i("Spirit Shortbow"), i("Spirit Sword"), i("Spirit Pet"),
				i("Ultimate Jerry II"), i("Second Master Star"), i("Spirit Wing"), i("Spirit Bone"), i("Spirit Stone"),
				i("Rend II"), i("Rend I"), i("Master Skull - Tier 3"), i("Recombobulator 3000"), i("Fuming Potato Book"),
				i("No Pain No Gain I"), i("Hot Potato Book"), i("Bank II"), i("Ultimate Wise I"), i("Wisdom I"),
				i("Combo I"), i("Last Stand I"), i("Rejuvenate II")),
			go("F5/M5 - Livid", "F5/M5 - Livid", "Catacombs F5/M5 (Livid)",
				i("Livid Dye"), i("Shadow Fury"), i("Last Breath"), i("Shadow Assassin Chestplate"), i("Third Master Star"),
				i("Warped Stone"), i("Ultimate Jerry III"), i("Shadow Assassin Cloak"), i("Shadow Assassin Leggings"),
				i("Master Skull - Tier 4"), i("Recombobulator 3000"), i("Shadow Assassin Helmet"), i("Bank III"),
				i("Wisdom II"), i("Shadow Assassin Boots"), i("Fuming Potato Book"), i("Legion I"), i("Overload I"),
				i("Lethality VI"), i("Combo II"), i("No Pain No Gain II"), i("Dark Orb"), i("Ultimate Wise II"),
				i("Last Stand II"), i("Rejuvenate III")),
			go("F6/M6 - Sadan", "F6/M6 - Sadan", "Catacombs F6/M6 (Sadan)",
				i("Precursor Eye"), i("Giant's Sword"), i("Necromancer Lord Chestplate"), i("Fourth Master Star"),
				i("Giant Killer VII"), i("Summoning Ring"), i("Master Skull - Tier 4"), i("Fel Skull"),
				i("Necromancer Sword"), i("Necromancer Lord Leggings"), i("Soulweaver Gloves"), i("Necromancer Lord Helmet"),
				i("Sadan's Brooch"), i("Ultimate Jerry III"), i("Giant Tooth"), i("Necromancer Lord Boots"),
				i("Wisdom II"), i("Ultimate Wise II"), i("Fuming Potato Book"), i("Combo II"), i("Last Stand II"),
				i("Rejuvenate III")),
			go("F7/M7 - Wither", "F7/M7 - Wither", "Catacombs F7/M7 (Necron/Wither Lords)",
				i("Necron Dye"), i("Dark Claymore"), i("Goldor the Fish"), i("Maxor the Fish"), i("Storm the Fish"),
				i("Thunderlord VII"), i("Necron's Handle"), i("Implosion"), i("Shadow Warp"), i("Wither Shield"),
				i("Master Skull - Tier 5"), i("Fifth Master Star"), i("Auto Recombobulator 3000"), i("Wither Chestplate"),
				i("One For All I"), i("Wither Leggings"), i("Feather Falling VII"), i("Wither Cloak Sword"),
				i("Wither Blood"), i("Wither Helmet"), i("Wither Boots"), i("Wither Catalyst"), i("No Pain No Gain II"),
				i("Fuming Potato Book"), i("Bank III"), i("Wisdom II"), i("Recombobulator 3000"), i("Ultimate Jerry III"),
				i("Soul Eater I"), i("Hot Potato Book"), i("Ultimate Wise II"), i("Combo II"), i("Last Stand II"),
				i("Rejuvenate III"), i("Infinite Quiver VII"), i("Precursor Gear"), i("Apex Dragon Shard"), i("Power Dragon Shard"))
		));

		out.add(c("The End / Dragones", "The End / Dragons",
			go("The End", "The End", "The End / Dragon fights",
				i("Legendary Ender Dragon"), i("Epic Ender Dragon"),
				i("Pearlescent Dye"),
				i("Power VII"),
				i("Tier Boost Core"),
				i("Protector Dragon Fragment"),
				i("Old Dragon Fragment"),
				i("Wise Dragon Fragment"),
				i("Unstable Dragon Fragment"),
				i("Young Dragon Fragment"),
				i("Strong Dragon Fragment"),
				i("Superior Dragon Fragment"),
				i("Protector Dragon Helmet"), i("Protector Dragon Chestplate"), i("Protector Dragon Leggings"), i("Protector Dragon Boots"),
				i("Old Dragon Helmet"), i("Old Dragon Chestplate"), i("Old Dragon Leggings"), i("Old Dragon Boots"),
				i("Wise Dragon Helmet"), i("Wise Dragon Chestplate"), i("Wise Dragon Leggings"), i("Wise Dragon Boots"),
				i("Unstable Dragon Helmet"), i("Unstable Dragon Chestplate"), i("Unstable Dragon Leggings"), i("Unstable Dragon Boots"),
				i("Young Dragon Helmet"), i("Young Dragon Chestplate"), i("Young Dragon Leggings"), i("Young Dragon Boots"),
				i("Strong Dragon Helmet"), i("Strong Dragon Chestplate"), i("Strong Dragon Leggings"), i("Strong Dragon Boots"),
				i("Superior Dragon Helmet"), i("Superior Dragon Chestplate"), i("Superior Dragon Leggings"), i("Superior Dragon Boots"),
				i("Dragon Horn"),
				i("Dragon Scale"),
				i("Dragon Claw"),
				i("Aspect of the Dragons"),
				i("Travel Scroll to Dragon's Nest"),
				i("Ender Pearl"),
				i("Enchanted Ender Pearl"))
		));

		out.add(c("Kuudra", "Kuudra",
			go("Kuudra", "Kuudra", "Kuudra boss (Crimson Isle)",
				i("Fatal Tempo I"),
				i("Inferno I"),
				i("Ananke Shard"),
				i("Hellstorm Wand"),
				i("Tormentor"),
				i("Ananke Feather"),
				i("Burning Kuudra Core"),
				i("Daemon Shard"),
				i("Lord Jawbus Shard"),
				i("Moltenfish Shard"),
				i("Cinderbat Shard"),
				i("Taurus Shard"),
				i("Hollow Wand"),
				i("Aurora Staff"),
				i("Mandraa"),
				i("Molten Belt"),
				i("Molten Bracelet"),
				i("Molten Cloak"),
				i("Molten Necklace"),
				i("XYZ Shard"),
				i("Hellwisp Shard"),
				i("Barbarian Duke X Shard"),
				i("Fire Eel Shard"),
				i("Flare Shard"),
				i("Lava Flame Shard"),
				i("Kuudra Mandible"),
				i("Dusty Travel Scroll to the Kuudra Skull"),
				i("Wheel of Fate"),
				i("Kuudra Tentacle"),
				i("Strong Vitality V"),
				i("Hardened Vitality V"),
				i("Vivacious Vitality V"),
				i("Vampiric Vitality V"),
				i("Aurora Boots"),
				i("Aurora Chestplate"),
				i("Aurora Helmet"),
				i("Aurora Leggings"),
				i("Crimson Boots"),
				i("Crimson Chestplate"),
				i("Crimson Helmet"),
				i("Crimson Leggings"),
				i("Fervor Boots"),
				i("Fervor Chestplate"),
				i("Fervor Helmet"),
				i("Fervor Leggings"),
				i("Hollow Boots"),
				i("Hollow Chestplate"),
				i("Hollow Helmet"),
				i("Hollow Leggings"),
				i("Terror Boots"),
				i("Terror Chestplate"),
				i("Terror Helmet"),
				i("Terror Leggings"),
				i("Kada Knight Shard"),
				i("Matcho Shard"),
				i("Wither Spectre Shard"),
				i("Magma Slug Shard"),
				i("Bezal Shard"))
		));

		out.add(c("Mythologic Ritual", "Mythologic Ritual",
			go("Mythologic Ritual", "Mythologic Ritual", "Mythologic Ritual (Diana)",
				i("Mythological Dye"),
				i("Crown of Greed"),
				i("Shimmering Wool"),
				i("Fateful Stinger"),
				i("Manti-Core"),
				i("Chimera I"),
				i("Brain Food"),
				i("Looting VII"),
				i("Minos Relic"),
				i("Daedalus Stick"),
				i("Dwarf Turtle Shelmet"),
				i("Antique Remedies"),
				i("Cretan Urn"),
				i("Washed-up Souvenir"),
				i("Crochet Tiger Plushie"),
				i("Hilt of Revelations"))
		));

		out.add(c("Pesca", "Fishing",
			g("Fishing Drops", "Fishing Drops", "Fishing / Sea Creatures",
				i("Epic Combat EXP Boost"),
				i("Epic Fishing EXP Boost"),
				i("Charm I"),
				i("Flaming Chestplate"),
				i("Taurus Helmet"),
				i("Slug Boots"),
				i("Blade of the Volcano"),
				i("Staff of the Volcano"),
				i("Moogma Leggings"),
				i("Pitchin' Koi"),
				i("Tiki Mask"),
				i("Titanoboa Shed"),
				i("Emperor's Skull"),
				i("Great White Shark Tooth"),
				i("Tiger Shark Tooth"),
				i("Blue Shark Tooth"),
				i("Nurse Shark Tooth"),
				i("Megalodon"),
				i("Magma Lord Fragment"),
				i("Deep Sea Orb"),
				i("Radioactive Vial"),
				i("Water Hydra Head"),
				i("Magma Core"),
				i("Baby Yeti"),
				i("Werewolf Skin"),
				i("Purple Candy"),
				i("Green Candy"),
				// Añadidos a Pesca (se ordenan por rareza automáticamente)
				i("Carmine Dye"),
				i("Aquamarine Dye"),
				i("Iceberg Dye"),
				i("Bobbin Scriptures"),
				i("Burnt Texts"),
				i("Scuttler Shell"),
				i("Severed Pincer"),
				i("Brimstone Handle"),
				i("Broken Radar"),
				i("Pyroclasm VI"))
		));

		// One full dyes category (all dyes). Slayer dyes also appear in slayer groups above (same name = fused toggle).
		out.add(c("Dyes", "Dyes",
			go("Todos los Dyes", "All Dyes", "Dyes (all sources)",
				i("Matcha Dye"),
				i("Brick Red Dye"),
				i("Celeste Dye"),
				i("Byzantium Dye"),
				i("Flame Dye"),
				i("Necron Dye"),
				i("Livid Dye"),
				i("Celadon Dye"),
				i("Archfiend Dye"),
				i("Mango Dye"),
				i("Tentacle Dye"),
				i("Fossil Dye"),
				i("Aquamarine Dye"),
				i("Iceberg Dye"),
				i("Pelt Dye"),
				i("Frostbitten Dye"),
				i("Periwinkle Dye"),
				i("Bone Dye"),
				i("Nyanza Dye"),
				i("Mocha Dye"),
				i("Wild Strawberry Dye"),
				i("Cyclamen Dye"),
				i("Holly Dye"),
				i("Pearlescent Dye"),
				i("Carmine Dye"),
				i("Dung Dye"),
				i("Midnight Dye"),
				i("Nadeshiko Dye"),
				i("Secret Dye"),
				i("Mythological Dye"))
		));

		out.add(c("Mesa de Experimentos", "Experimentation Table",
			go("Experimentation Table", "Experimentation Table", "Experimentation Table (Enchanting)",
				i("Nadeshiko Dye"),
				i("First Strike V"),
				i("Power VII"),
				i("Prosecute VI"),
				i("Cubism VI"),
				i("Life Steal V"),
				i("Golden Bounty"),
				i("Giant Killer VII"),
				i("Sharpness VII"),
				i("Triple-Strike V"),
				i("Protection VII"),
				i("Cleave VI"),
				i("Snipe IV"),
				i("Drain V"),
				i("Growth VII"),
				i("Execute VI"),
				i("Titan Killer VII"),
				i("Gold Bottle Cap"),
				i("End Stone Idol"),
				i("Severed Hand"),
				i("Fateful Stinger"),
				i("Chain of the End Times"),
				i("Troubled Bubble"),
				i("Vibrant Coral"),
				i("Ensnared Snail"),
				i("Pointy Eye"),
				i("Nature Spirit"),
				i("Gravity VI"),
				i("Thunderlord VII"),
				i("Thunderbolt VII"),
				i("Fire Protection VII"),
				i("Projectile Protection VII"),
				i("Blast Protection VII"),
				i("Octopus Tendril"),
				i("Severed Pincer"),
				i("A Beginner's Guide to Pesthunting"),
				i("Metaphysical Serum"),
				i("Growth VI"),
				i("Protection VI"),
				i("Sharpness VI"),
				i("Life Steal IV"),
				i("Drain IV"),
				i("Giant Killer VI"),
				i("Scavenger V"),
				i("Venomous VI"),
				i("Titanic Experience Bottle"),
				i("Ender Slayer VI"),
				i("Respite III"),
				i("Butcher VI"),
				i("Titan Killer VI"),
				i("Power VI"),
				i("Thunderbolt VI"),
				i("Woodsplitter VI"),
				i("Fire Protection VI"),
				i("Blast Protection VI"),
				i("Projectile Protection VI"),
				i("Experiment the Fish"),
				i("Guardian Pet"))
		));
out.add(c("Mineshaft / Cadáveres", "Mineshaft / Frozen Corpses",
			go("Frozen Corpses / Glacite", "Frozen Corpses / Glacite", "Glacite Mineshafts / Frozen Corpses",
				i("Shattered Locket"),
				i("Caged Wisp"),
				i("Frozen Scute"),
				i("Skeleton Key"),
				i("Tungsten Key"),
				i("Umber Key"),
				i("Littlefoot Fluff"),
				i("Tungsten Plate"),
				i("Umber Plate"),
				i("Mithril Plate"),
				i("Dwarven O's Metallic Minis"),
				i("Glacite Amalgamation"),
				i("Refined Tungsten"),
				i("Refined Umber"),
				i("Refined Mithril"),
				i("Refined Titanium"),
				i("Flawless Aquamarine Gemstone"),
				i("Flawless Citrine Gemstone"),
				i("Flawless Onyx Gemstone"),
				i("Flawless Peridot Gemstone"),
				i("Blue Goblin Egg"),
				i("Ice Cold I"),
				i("Suspicious Scrap"),
				i("Dead Man's Chestplate"),
				i("Fine Aquamarine Gemstone"),
				i("Fine Citrine Gemstone"),
				i("Fine Onyx Gemstone"),
				i("Fine Peridot Gemstone"),
				i("Bejeweled Handle"),
				i("Enchanted Glacite"),
				i("Enchanted Tungsten"),
				i("Enchanted Umber"),
				i("Green Goblin Egg"),
				i("Red Goblin Egg"),
				i("Yellow Goblin Egg"),
				i("Goblin Egg"),
				i("Glacite Jewel"),
				i("Flawed Aquamarine Gemstone"),
				i("Flawed Citrine Gemstone"),
				i("Flawed Onyx Gemstone"),
				i("Flawed Peridot Gemstone"),
				i("Scatha"))
		));

		out.add(buildAllKnownCategory());
		return out;
	}

	private static Category buildAllKnownCategory() {
		java.util.List<String> keys = Prices.names();
		java.util.ArrayList<String> displays = new java.util.ArrayList<>();
		for (String k : keys) {
			if (k == null || k.trim().isEmpty()) continue;
			displays.add(Prices.displayName(k));
		}
		displays.sort(Comparator.comparingInt((String n) -> Rarity.rank(n)).reversed().thenComparing(String.CASE_INSENSITIVE_ORDER));
		java.util.List<Group> groups = new java.util.ArrayList<>();
		int chunk = 30;
		int total = displays.size();
		for (int start = 0; start < total; start += chunk) {
			int end = Math.min(total, start + chunk);
			java.util.List<Item> items = new java.util.ArrayList<>();
			for (int j = start; j < end; j++) items.add(i(displays.get(j)));
			String labelEs = "Todos " + (start + 1) + "-" + end;
			String labelEn = "All " + (start + 1) + "-" + end;
			groups.add(g(labelEs, labelEn, items.toArray(new Item[0])));
		}
		if (groups.isEmpty()) {
			groups.add(g("Vacío", "Empty"));
		}
		return new Category("Todos (prices.txt)", "All (prices.txt)", groups);
	}
}