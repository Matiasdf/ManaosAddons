package com.cointoss;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import net.minecraft.ChatFormatting;

/** Rarity/color helpers for SkyBlock item names. */
public final class Rarity {
	private static final Map<String, ChatFormatting> EXPLICIT = new HashMap<>();
	static {
		// --- The End ---
		put("Ender Pearl", ChatFormatting.WHITE);
		put("Enchanted Ender Pearl", ChatFormatting.GREEN);
		put("End Stone", ChatFormatting.WHITE);
		put("Enchanted End Stone", ChatFormatting.GREEN);
		put("Obsidian", ChatFormatting.WHITE);
		put("Enchanted Obsidian", ChatFormatting.GREEN);
		put("Ender Armor", ChatFormatting.BLUE);
		put("Ender Necklace", ChatFormatting.BLUE);
		put("Ender Cloak", ChatFormatting.BLUE);
		put("Ender Gauntlet", ChatFormatting.BLUE);
		put("End Stone Rose", ChatFormatting.GOLD);
		put("Crystal Fragment", ChatFormatting.DARK_PURPLE);
		put("Aspect of the Dragons", ChatFormatting.GOLD);
		put("Aspect of the Dragon", ChatFormatting.GOLD); // alias in catalog
		put("Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Dragon Scale", ChatFormatting.BLUE);
		put("Dragon Claw", ChatFormatting.BLUE);
		put("Dragon Horn", ChatFormatting.DARK_PURPLE);
		put("Dragon Armor", ChatFormatting.GOLD);
		put("Ender Dragon Pet", ChatFormatting.GOLD);
		put("Legendary Ender Dragon", ChatFormatting.GOLD);
		put("Epic Ender Dragon", ChatFormatting.DARK_PURPLE);
		put("Tier Boost Core", ChatFormatting.GOLD);

		// --- Revenant Horror ---
		put("Revenant Flesh", ChatFormatting.GREEN);
		put("Revenant Viscera", ChatFormatting.BLUE);
		put("Foul Flesh", ChatFormatting.BLUE);
		put("Pestilence Rune", ChatFormatting.BLUE);
		put("Undead Catalyst", ChatFormatting.BLUE);
		put("Beheaded Horror", ChatFormatting.DARK_PURPLE);
		put("Revenant Catalyst", ChatFormatting.DARK_PURPLE);
				put("Smite VI", ChatFormatting.BLUE);
		put("Scythe Blade", ChatFormatting.GOLD);
		put("Warden Heart", ChatFormatting.GOLD);
		put("Revenant Fragment", ChatFormatting.DARK_PURPLE);
		// user-added
		put("Shredded Sinew", ChatFormatting.GOLD);
		put("Severed Hand", ChatFormatting.GOLD);
		put("Festering Maggot", ChatFormatting.DARK_PURPLE);

		// --- Tarantula Broodfather ---
		put("Tarantula Web", ChatFormatting.GREEN);
		put("Tarantula Silk", ChatFormatting.BLUE);
		put("Spider Catalyst", ChatFormatting.BLUE);
		put("Tarantula Catalyst", ChatFormatting.BLUE);
				put("Bane of Arthropods VI", ChatFormatting.BLUE);
		put("Fly Swatter", ChatFormatting.DARK_PURPLE);
		put("Tarantula Talisman", ChatFormatting.BLUE);
		put("Tarantula Artifact", ChatFormatting.DARK_PURPLE);
		put("Digested Mosquito", ChatFormatting.GOLD);
		put("Bite Rune", ChatFormatting.BLUE);
		put("Tarantula Fragment", ChatFormatting.DARK_PURPLE);

		// --- Sven Packmaster ---
		put("Wolf Tooth", ChatFormatting.GREEN);
		put("Golden Tooth", ChatFormatting.BLUE);
		put("Hamster Wheel", ChatFormatting.BLUE);
		put("Spirit Rune", ChatFormatting.BLUE);
				put("Critical VI", ChatFormatting.BLUE);
		put("Red Claw Egg", ChatFormatting.DARK_PURPLE);
		put("Couture Rune", ChatFormatting.GOLD);
		put("Overflux Capacitor", ChatFormatting.DARK_PURPLE);
		put("Sven Fragment", ChatFormatting.DARK_PURPLE);
		put("Grizzly Bait", ChatFormatting.BLUE);
		put("Wolf Talisman", ChatFormatting.GREEN);
		put("Wolf Ring", ChatFormatting.BLUE);

		// --- Voidgloom Seraph ---
		put("Null Sphere", ChatFormatting.GREEN);
		put("Null Ovoid", ChatFormatting.BLUE);
		put("Summoning Eye", ChatFormatting.DARK_PURPLE);
		put("Twilight Arrow Poison", ChatFormatting.GREEN);
		put("Absolute Ender Pearl", ChatFormatting.BLUE);
		put("Judgement Core", ChatFormatting.GOLD);
		put("Voidgloom Fragment", ChatFormatting.DARK_PURPLE);
		put("Sinful Dice", ChatFormatting.DARK_PURPLE);
		put("End Rune", ChatFormatting.DARK_PURPLE);
		put("Etherwarp Merger", ChatFormatting.GOLD);
		put("Ender Slayer VII", ChatFormatting.GOLD);
		put("Enchant Rune", ChatFormatting.GOLD);
		put("Transmission Tuner", ChatFormatting.DARK_PURPLE);
		put("End Stone Idol", ChatFormatting.GOLD); // keep as in existing list; color reasonable
		put("Endstone Idol", ChatFormatting.GOLD);

		// --- Inferno Demonlord ---
		put("Derelict Ashe", ChatFormatting.GREEN);
		put("Molten Powder", ChatFormatting.BLUE);
		put("Blaze Ashes", ChatFormatting.GREEN);
		put("Archfiend Dice", ChatFormatting.GOLD);
		put("High Class Archfiend Dice", ChatFormatting.GOLD);
		put("Wilson's Engineering Plans", ChatFormatting.GOLD);
		put("Wilsons Engineering Plans", ChatFormatting.GOLD);
		put("Subzero Inverter", ChatFormatting.GOLD);
		put("Fire Aspect III", ChatFormatting.WHITE);
		put("Duplex I", ChatFormatting.LIGHT_PURPLE);
		put("Fatal Tempo I", ChatFormatting.GOLD);
		put("Inferno Fragment", ChatFormatting.DARK_PURPLE);
		put("Inferno Vertex", ChatFormatting.GOLD);
		put("Apex", ChatFormatting.LIGHT_PURPLE);
		put("Gabagool Distillate", ChatFormatting.BLUE);

		// --- Riftstalker (kept for rarity map completeness only; catalog removes) ---
		put("Bloodbadge", ChatFormatting.BLUE);
		put("Vampiric Timecharm", ChatFormatting.BLUE);
		put("Hemovibe", ChatFormatting.DARK_PURPLE);
		put("Uncommon Vampire Fang", ChatFormatting.BLUE);
		put("Rare Vampire Fang", ChatFormatting.DARK_PURPLE);
		put("Vampire Dentist Relic", ChatFormatting.GOLD);

		// --- Catacombs ---
		put("Bonzo's Mask", ChatFormatting.BLUE);
		put("Bonzo's Staff", ChatFormatting.BLUE);
		put("Bonzo Fragment", ChatFormatting.BLUE);
		put("Scarf's Studies", ChatFormatting.BLUE);
		put("Adaptive Blade", ChatFormatting.DARK_PURPLE);
		put("Adaptive Armor", ChatFormatting.DARK_PURPLE);
		put("Adaptive Belt", ChatFormatting.DARK_PURPLE);
		put("Adaptive Chestplate", ChatFormatting.DARK_PURPLE);
		put("Adaptive Leggings", ChatFormatting.DARK_PURPLE);
		put("Adaptive Helmet", ChatFormatting.DARK_PURPLE);
		put("Adaptive Boots", ChatFormatting.DARK_PURPLE);
		put("Spirit Wing", ChatFormatting.GOLD);
		put("Spirit Bone", ChatFormatting.GOLD);
		put("Spirit Stone", ChatFormatting.GOLD);
		put("Spirit Bow", ChatFormatting.GOLD);
		put("Spirit Pet", ChatFormatting.GOLD);
		put("Shadow Assassin Chestplate", ChatFormatting.GOLD);
		put("Shadow Assassin Leggings", ChatFormatting.GOLD);
		put("Shadow Assassin Boots", ChatFormatting.GOLD);
		put("Shadow Assassin Helmet", ChatFormatting.GOLD);
		put("Shadow Assassin Cloak", ChatFormatting.DARK_PURPLE);
		put("Livid Dagger", ChatFormatting.GOLD);
		put("Shadow Fury", ChatFormatting.GOLD);
		put("Last Breath", ChatFormatting.GOLD);
		put("Giant's Sword", ChatFormatting.GOLD);
		put("Necron's Handle", ChatFormatting.GOLD);
		put("Necrons Handle", ChatFormatting.GOLD);
		put("Wither Shield", ChatFormatting.DARK_PURPLE);
		put("Implosion", ChatFormatting.DARK_PURPLE);
		put("Shadow Warp", ChatFormatting.DARK_PURPLE);
		put("Precursor Eye", ChatFormatting.GOLD);
		put("Dark Claymore", ChatFormatting.GOLD);
		put("Necron's Blade", ChatFormatting.GOLD);
		put("Warden Helmet", ChatFormatting.GOLD);
		put("Bigfoot's Lasso", ChatFormatting.GOLD);
		put("Diamante's Handle", ChatFormatting.DARK_PURPLE);
		put("Sadan's Brooch", ChatFormatting.DARK_PURPLE);
		put("Master Skull - Tier 1", ChatFormatting.WHITE);
		put("Master Skull Tier 1", ChatFormatting.WHITE);
		put("Master Skull Tier I", ChatFormatting.WHITE);
		put("Master Skull - Tier 2", ChatFormatting.WHITE);
		put("Master Skull Tier 2", ChatFormatting.WHITE);
		put("Master Skull Tier II", ChatFormatting.WHITE);
		put("Master Skull - Tier 3", ChatFormatting.GREEN);
		put("Master Skull Tier 3", ChatFormatting.GREEN);
		put("Master Skull Tier III", ChatFormatting.GREEN);
		put("Master Skull - Tier 4", ChatFormatting.GREEN);
		put("Master Skull Tier 4", ChatFormatting.GREEN);
		put("Master Skull Tier IV", ChatFormatting.GREEN);
		put("Master Skull - Tier 5", ChatFormatting.BLUE);
		put("Master Skull Tier 5", ChatFormatting.BLUE);
		put("Master Skull Tier V", ChatFormatting.BLUE);
		put("First Master Star", ChatFormatting.DARK_PURPLE);
		put("Second Master Star", ChatFormatting.DARK_PURPLE);
		put("Third Master Star", ChatFormatting.DARK_PURPLE);
		put("Fourth Master Star", ChatFormatting.DARK_PURPLE);
		put("Fifth Master Star", ChatFormatting.DARK_PURPLE);

		// --- Arachne ---
		put("Soul String", ChatFormatting.WHITE);
		put("Arachne Fragment", ChatFormatting.GREEN);
		put("Enchanted String", ChatFormatting.GREEN);
		put("Luxurious Spool", ChatFormatting.BLUE);
		put("Dark Queen's Soul", ChatFormatting.DARK_PURPLE);
		put("Tarantula Pet", ChatFormatting.GOLD);

		// --- Fishing ---
		put("Raw Fish", ChatFormatting.WHITE);
		put("Raw Salmon", ChatFormatting.WHITE);
		put("Raw Cod", ChatFormatting.WHITE);
		put("Raw Pufferfish", ChatFormatting.WHITE);
		put("Prismarine Shard", ChatFormatting.WHITE);
		put("Prismarine Crystals", ChatFormatting.WHITE);
		put("Sponge", ChatFormatting.WHITE);
		put("Lily Pad", ChatFormatting.WHITE);
		put("Ink Sac", ChatFormatting.WHITE);
		put("Enchanted Wet Sponge", ChatFormatting.GREEN);
		put("Enchanted Cooked Fish", ChatFormatting.GREEN);
		put("Enchanted Shark Fin", ChatFormatting.BLUE);
		put("Nurse Shark Tooth", ChatFormatting.BLUE);
		put("Blue Shark Tooth", ChatFormatting.BLUE);
		put("Tiger Shark Tooth", ChatFormatting.DARK_PURPLE);
		put("Great White Shark Tooth", ChatFormatting.GOLD);
		put("Deep Sea Orb", ChatFormatting.DARK_PURPLE);
		put("Radioactive Vial", ChatFormatting.LIGHT_PURPLE);
		put("Lucky Clover Core", ChatFormatting.GOLD);
		put("Yeti Rod", ChatFormatting.GOLD);
		put("Water Hydra Head", ChatFormatting.DARK_PURPLE);
		put("Emperor's Skull", ChatFormatting.GOLD);
		put("Deep Sea Protector", ChatFormatting.DARK_PURPLE);
		put("Baby Yeti", ChatFormatting.WHITE);
		put("Baby Yeti Pet", ChatFormatting.WHITE);
		put("Ammonite Pet", ChatFormatting.GOLD);
		put("Magma Lord Fragment", ChatFormatting.GOLD);

		// --- Park ---
		put("Enchanted Dark Oak Log", ChatFormatting.GREEN);
		put("Enchanted Jungle Log", ChatFormatting.GREEN);
		put("Enchanted Acacia Log", ChatFormatting.GREEN);
		put("Weak Wolf Catalyst", ChatFormatting.BLUE);
		put("Hound Pet", ChatFormatting.WHITE);
		put("Hound", ChatFormatting.WHITE);
		put("Travel Scroll to the Howling Cave", ChatFormatting.DARK_PURPLE);

		// --- Spooky ---
		put("Green Candy", ChatFormatting.GREEN);
		put("Purple Candy", ChatFormatting.DARK_PURPLE);
		put("Spooky Fragment", ChatFormatting.BLUE);
		put("Werewolf Skin", ChatFormatting.BLUE);
		put("Candy Relic", ChatFormatting.GOLD);
		put("Bat Talisman", ChatFormatting.GREEN);
		put("Candy Artifact", ChatFormatting.DARK_PURPLE);

		// --- Private island / normal mobs ---
		put("Rotten Flesh", ChatFormatting.WHITE);
		put("Bone", ChatFormatting.WHITE);
		put("String", ChatFormatting.WHITE);
		put("Spider Eye", ChatFormatting.WHITE);
		put("Gunpowder", ChatFormatting.WHITE);
		put("Slimeball", ChatFormatting.WHITE);
		put("Glowstone Dust", ChatFormatting.WHITE);
		put("Redstone", ChatFormatting.WHITE);
		put("Glass Bottle", ChatFormatting.WHITE);
		put("Poisonous Potato", ChatFormatting.WHITE);
		put("Potato", ChatFormatting.WHITE);
		put("Carrot", ChatFormatting.WHITE);

		// --- Diana / Mythological (user additions) ---
		put("Daedalus Stick", ChatFormatting.GOLD);
		put("Chimera I", ChatFormatting.LIGHT_PURPLE);
		put("Minos Relic", ChatFormatting.DARK_PURPLE);
		put("Dwarf Turtle Shelmet", ChatFormatting.BLUE);
		put("Crown of Greed", ChatFormatting.GOLD);
		put("Molten Belt", ChatFormatting.GOLD);
		put("Molten Bracelet", ChatFormatting.GOLD);
		put("Molten Cloak", ChatFormatting.GOLD);
		put("Molten Necklace", ChatFormatting.GOLD);
		put("Griffin Feather", ChatFormatting.BLUE);
		put("Washed-up Souvenir", ChatFormatting.DARK_PURPLE);
		put("Shimmering Wool", ChatFormatting.GOLD);
		put("Manti-Core", ChatFormatting.GOLD);

		// --- Frozen corpses / glacite ---
		put("Shattered Locket", ChatFormatting.GOLD);
		put("Caged Wisp", ChatFormatting.GOLD);
		put("Frozen Scute", ChatFormatting.GOLD);
		put("Skeleton Key", ChatFormatting.GOLD);
		put("Ice Cold I", ChatFormatting.WHITE);
		// --- Misc / pets existing ---
		put("Flash I", ChatFormatting.LIGHT_PURPLE);
		put("Furball", ChatFormatting.BLUE);
		put("Scatha", ChatFormatting.WHITE);
		put("Golden Dragon", ChatFormatting.GOLD);
		// --- User-requested explicit rarities / additions ---
		// User overrides (latest)
		put("Arachne's Belt", ChatFormatting.BLUE);
		put("Arachne's Cloak", ChatFormatting.BLUE);
		put("Arachne's Gloves", ChatFormatting.BLUE);
		put("Arachne's Necklace", ChatFormatting.BLUE);
		put("Arachne's Fang", ChatFormatting.GREEN);
		put("Aurora Staff", ChatFormatting.GOLD);
		put("Beady Eyes", ChatFormatting.BLUE);
		put("Bookworm's Favorite Book", ChatFormatting.BLUE);
		put("Brimstone Handle", ChatFormatting.DARK_PURPLE);
		put("Broken Radar", ChatFormatting.BLUE);
		put("Burnt Texts", ChatFormatting.GOLD);
		put("Fateful Stinger", ChatFormatting.GOLD);
		put("Bobbin Scriptures", ChatFormatting.BLUE);
		put("Scuttler Shell", ChatFormatting.LIGHT_PURPLE);
		put("Severed Pincer", ChatFormatting.GOLD);
		put("Magma Core", ChatFormatting.BLUE);
		put("Experiment the Fish", ChatFormatting.RED);
		put("Guardian Pet", ChatFormatting.GOLD);
		put("Pyroclasm VI", ChatFormatting.BLUE);
		put("Ice Cold I", ChatFormatting.WHITE);
		put("Revenant Flesh", ChatFormatting.GREEN);
		put("Arachne's Helmet", ChatFormatting.BLUE);
		put("Arachne's Chestplate", ChatFormatting.BLUE);
		put("Arachne's Leggings", ChatFormatting.BLUE);
		put("Arachne's Boots", ChatFormatting.BLUE);
		put("Arack", ChatFormatting.DARK_PURPLE);
		put("Atmospheric Filter", ChatFormatting.BLUE);
		put("Epic EXP Boost", ChatFormatting.DARK_PURPLE);
		put("Epic Combat EXP Boost", ChatFormatting.DARK_PURPLE);
		put("Epic Fishing EXP Boost", ChatFormatting.DARK_PURPLE);
		put("Bal", ChatFormatting.WHITE);
		put("Bal Pet", ChatFormatting.WHITE);
		put("Megalodon", ChatFormatting.WHITE);
		put("Enderman", ChatFormatting.WHITE);
		put("Travel Scroll to Dragon's Nest", ChatFormatting.BLUE);
		put("Washed-up Souvenir", ChatFormatting.DARK_PURPLE);
		put("Hilt of Revelations", ChatFormatting.BLUE);
				put("Paragon Shard", ChatFormatting.GOLD);
		put("Red Scarf", ChatFormatting.BLUE);
		put("Bite Rune", ChatFormatting.BLUE);
		put("Darkness Within Rune", ChatFormatting.DARK_PURPLE);
		put("Fiery Burst Rune", ChatFormatting.GOLD);
		put("Lavatears Rune", ChatFormatting.DARK_PURPLE);
		put("Endersnake Rune", ChatFormatting.DARK_PURPLE);
		put("Enchant Rune", ChatFormatting.GOLD);
		put("Legion I", ChatFormatting.LIGHT_PURPLE);
		put("Bonzo Shard", ChatFormatting.DARK_PURPLE);
		put("Warped Stone", ChatFormatting.BLUE);
		put("Pearlescent Dye", ChatFormatting.GOLD);
		put("Power VII", ChatFormatting.DARK_PURPLE);
		put("Dragon Essence", ChatFormatting.DARK_PURPLE);
		put("Protector Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Old Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Wise Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Unstable Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Young Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Strong Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Superior Dragon Fragment", ChatFormatting.DARK_PURPLE);
		put("Protector Dragon Helmet", ChatFormatting.GOLD);
		put("Protector Dragon Chestplate", ChatFormatting.GOLD);
		put("Protector Dragon Leggings", ChatFormatting.GOLD);
		put("Protector Dragon Boots", ChatFormatting.GOLD);
		put("Old Dragon Helmet", ChatFormatting.GOLD);
		put("Old Dragon Chestplate", ChatFormatting.GOLD);
		put("Old Dragon Leggings", ChatFormatting.GOLD);
		put("Old Dragon Boots", ChatFormatting.GOLD);
		put("Wise Dragon Helmet", ChatFormatting.GOLD);
		put("Wise Dragon Chestplate", ChatFormatting.GOLD);
		put("Wise Dragon Leggings", ChatFormatting.GOLD);
		put("Wise Dragon Boots", ChatFormatting.GOLD);
		put("Unstable Dragon Helmet", ChatFormatting.GOLD);
		put("Unstable Dragon Chestplate", ChatFormatting.GOLD);
		put("Unstable Dragon Leggings", ChatFormatting.GOLD);
		put("Unstable Dragon Boots", ChatFormatting.GOLD);
		put("Young Dragon Helmet", ChatFormatting.GOLD);
		put("Young Dragon Chestplate", ChatFormatting.GOLD);
		put("Young Dragon Leggings", ChatFormatting.GOLD);
		put("Young Dragon Boots", ChatFormatting.GOLD);
		put("Strong Dragon Helmet", ChatFormatting.GOLD);
		put("Strong Dragon Chestplate", ChatFormatting.GOLD);
		put("Strong Dragon Leggings", ChatFormatting.GOLD);
		put("Strong Dragon Boots", ChatFormatting.GOLD);
		put("Superior Dragon Helmet", ChatFormatting.GOLD);
		put("Superior Dragon Chestplate", ChatFormatting.GOLD);
		put("Superior Dragon Leggings", ChatFormatting.GOLD);
		put("Superior Dragon Boots", ChatFormatting.GOLD);
		put("Ultimate Jerry I", ChatFormatting.LIGHT_PURPLE);
		put("Ultimate Jerry II", ChatFormatting.LIGHT_PURPLE);
		put("Ultimate Jerry III", ChatFormatting.LIGHT_PURPLE);
		put("Bank I", ChatFormatting.LIGHT_PURPLE);
		put("Bank II", ChatFormatting.LIGHT_PURPLE);
		put("Bank III", ChatFormatting.LIGHT_PURPLE);
				put("Feather Falling VI", ChatFormatting.BLUE);
		put("Feather Falling VII", ChatFormatting.DARK_PURPLE);
				put("Infinite Quiver VI", ChatFormatting.BLUE);
		put("Infinite Quiver VII", ChatFormatting.DARK_PURPLE);
		put("Combo I", ChatFormatting.LIGHT_PURPLE);
		put("Combo II", ChatFormatting.LIGHT_PURPLE);
		put("No Pain No Gain I", ChatFormatting.LIGHT_PURPLE);
		put("No Pain No Gain II", ChatFormatting.LIGHT_PURPLE);
		put("Necromancer's Brooch", ChatFormatting.BLUE);
		put("Rejuvenate I", ChatFormatting.WHITE);
		put("Rejuvenate II", ChatFormatting.WHITE);
		put("Rejuvenate III", ChatFormatting.WHITE);
		put("Ultimate Wise I", ChatFormatting.LIGHT_PURPLE);
		put("Ultimate Wise II", ChatFormatting.LIGHT_PURPLE);
		put("Wisdom I", ChatFormatting.LIGHT_PURPLE); // mythic (drops)
		put("Wisdom II", ChatFormatting.LIGHT_PURPLE); // mythic (drops)
		put("Wisdom III", ChatFormatting.LIGHT_PURPLE); // mythic
		put("Wisdom IV", ChatFormatting.LIGHT_PURPLE); // mythic
		put("Wisdom V", ChatFormatting.LIGHT_PURPLE); // mythic
		put("Last Stand I", ChatFormatting.LIGHT_PURPLE);
		put("Last Stand II", ChatFormatting.LIGHT_PURPLE);
				put("Lethality VI", ChatFormatting.BLUE);
		put("Overload I", ChatFormatting.WHITE); // requested common
		put("Swarm I", ChatFormatting.DARK_PURPLE);
		put("Soul Eater I", ChatFormatting.LIGHT_PURPLE);
		put("One For All I", ChatFormatting.LIGHT_PURPLE);
		put("Rend II", ChatFormatting.LIGHT_PURPLE);
		put("Rend I", ChatFormatting.WHITE); // requested common
		put("Thunderlord VII", ChatFormatting.DARK_PURPLE);
		put("Giant Killer VII", ChatFormatting.DARK_PURPLE);
		put("Balloon Snake", ChatFormatting.BLUE);
		put("Red Nose", ChatFormatting.BLUE);
		put("Hot Potato Book", ChatFormatting.DARK_PURPLE);
		put("Fuming Potato Book", ChatFormatting.DARK_PURPLE);
		put("Recombobulator 3000", ChatFormatting.GOLD);
		put("Auto Recombobulator 3000", ChatFormatting.GOLD);
		put("Suspicious Vial", ChatFormatting.BLUE);
		put("Dark Orb", ChatFormatting.DARK_PURPLE);
		put("Fel Skull", ChatFormatting.GOLD);
		put("Precursor Gear", ChatFormatting.DARK_PURPLE);
		put("Soulweaver Gloves", ChatFormatting.DARK_PURPLE);
		put("Summoning Ring", ChatFormatting.DARK_PURPLE);
		put("Necromancer Sword", ChatFormatting.GOLD);
		put("Necromancer Lord Helmet", ChatFormatting.GOLD);
		put("Necromancer Lord Chestplate", ChatFormatting.GOLD);
		put("Necromancer Lord Leggings", ChatFormatting.GOLD);
		put("Necromancer Lord Boots", ChatFormatting.GOLD);
		put("Spirit Boots", ChatFormatting.DARK_PURPLE);
		put("Spirit Sword", ChatFormatting.DARK_PURPLE);
		put("Spirit Shortbow", ChatFormatting.GOLD);
		put("Spirit Mask", ChatFormatting.DARK_PURPLE);
		put("Wither Catalyst", ChatFormatting.BLUE);
		put("Wither Blood", ChatFormatting.BLUE);
		put("Wither Cloak Sword", ChatFormatting.DARK_PURPLE);
		put("Wither Helmet", ChatFormatting.GOLD);
		put("Wither Chestplate", ChatFormatting.GOLD);
		put("Wither Leggings", ChatFormatting.GOLD);
		put("Wither Boots", ChatFormatting.GOLD);
		put("Wither Armor", ChatFormatting.GOLD);
		put("Goldor the Fish", ChatFormatting.RED);
		put("Maxor the Fish", ChatFormatting.RED);
		put("Storm the Fish", ChatFormatting.RED);
		put("Apex Dragon Shard", ChatFormatting.GOLD);
		put("Power Dragon Shard", ChatFormatting.GOLD);
		// Inferno / slayer extras
		put("Sharpness VII", ChatFormatting.DARK_PURPLE);
				put("Smoldering VI", ChatFormatting.BLUE);
		put("Scorched Books", ChatFormatting.LIGHT_PURPLE);
		put("Inferno Demonlord Shard", ChatFormatting.DARK_PURPLE);
		put("Lavatears Rune", ChatFormatting.DARK_PURPLE);
		put("Mana Disintegrator", ChatFormatting.BLUE);
		put("Kelvin Inverter", ChatFormatting.BLUE);
		put("Scorched Power Crystal", ChatFormatting.DARK_PURPLE);
		put("Fine Opal Gemstone", ChatFormatting.BLUE);
		put("Enchanted Blaze Powder", ChatFormatting.GREEN);
		put("Bundle of Magma Arrows", ChatFormatting.DARK_PURPLE);
		put("Wisp's Ice-Flavored Water I Splash Potion", ChatFormatting.WHITE);
		put("Fiery Burst Rune", ChatFormatting.GOLD);
		// Voidgloom extras
		put("Exceedingly Rare Ender Artifact Upgrade", ChatFormatting.GOLD);
		put("Pocket Espresso Machine", ChatFormatting.WHITE);
		put("Handy Blood Chalice", ChatFormatting.WHITE);
		put("Void Conqueror Enderman Skin", ChatFormatting.DARK_PURPLE);
		put("Endersnake Rune", ChatFormatting.DARK_PURPLE);
		put("Big Brain III", ChatFormatting.WHITE);
		put("Mana Steal I", ChatFormatting.WHITE);
		put("Smarty Pants I", ChatFormatting.WHITE);
		put("Hazmat Enderman", ChatFormatting.GOLD);
		put("Null Atom", ChatFormatting.BLUE);
		// Sven extras
		put("Plasma Nucleus", ChatFormatting.GOLD);
		put("Soul of the Omega", ChatFormatting.GOLD);
		put("Nature Spirit", ChatFormatting.GOLD);
		put("Pointy Eye", ChatFormatting.GOLD);
		put("Bowl of Fresh Air", ChatFormatting.DARK_PURPLE);
		put("Slayen't Ring", ChatFormatting.DARK_PURPLE);
		put("Ever Regenerating Heart", ChatFormatting.GOLD);
				put("Butcher VI", ChatFormatting.BLUE);
		put("Packmaster Shard", ChatFormatting.GOLD);
		// Tarantula extras
		put("Primordial Eye", ChatFormatting.GOLD);
		put("Shriveled Wasp", ChatFormatting.GOLD);
		put("Ensnared Snail", ChatFormatting.GOLD);
		put("Vial of Venom", ChatFormatting.DARK_PURPLE);
		put("Darkness Within Rune", ChatFormatting.DARK_PURPLE);
		put("Toxic Arrow Poison", ChatFormatting.GREEN);
		put("Primordial Shard", ChatFormatting.GOLD);
		// Kuudra extras
		put("Fatal Tempo I", ChatFormatting.LIGHT_PURPLE);
		put("Inferno I", ChatFormatting.LIGHT_PURPLE);
		put("Ananke Shard", ChatFormatting.GOLD);
		put("Ananke Feather", ChatFormatting.BLUE);
		put("Daemon Shard", ChatFormatting.GOLD);
		put("Lord Jawbus Shard", ChatFormatting.GOLD);
		put("Moltenfish Shard", ChatFormatting.GOLD);
		put("Cinderbat Shard", ChatFormatting.GOLD);
		put("Taurus Shard", ChatFormatting.GOLD);
		put("XYZ Shard", ChatFormatting.DARK_PURPLE);
		put("Hellwisp Shard", ChatFormatting.GOLD);
		put("Barbarian Duke X Shard", ChatFormatting.DARK_PURPLE);
		put("Fire Eel Shard", ChatFormatting.DARK_PURPLE);
		put("Flare Shard", ChatFormatting.DARK_PURPLE);
		put("Lava Flame Shard", ChatFormatting.BLUE);
		put("Kada Knight Shard", ChatFormatting.BLUE);
		put("Matcho Shard", ChatFormatting.BLUE);
		put("Wither Spectre Shard", ChatFormatting.BLUE);
		put("Magma Slug Shard", ChatFormatting.GREEN);
		put("Bezal Shard", ChatFormatting.WHITE);
		put("Hollow Wand", ChatFormatting.GOLD);
		put("Mandraa", ChatFormatting.DARK_PURPLE);
		put("Tormentor", ChatFormatting.GOLD);
		put("Dusty Travel Scroll to the Kuudra Skull", ChatFormatting.BLUE);
		put("Kuudra Tentacle", ChatFormatting.DARK_PURPLE);
		put("Strong Vitality V", ChatFormatting.GREEN);
		put("Hardened Vitality V", ChatFormatting.GREEN);
		put("Vivacious Vitality V", ChatFormatting.GREEN);
		put("Vampiric Vitality V", ChatFormatting.GREEN);
		put("Looting VII", ChatFormatting.DARK_PURPLE);
		put("Wheel of Fate", ChatFormatting.BLUE);
		put("Kuudra Mandible", ChatFormatting.DARK_PURPLE);
		put("Vicious Vitality V", ChatFormatting.GREEN);
		// Mythological / fishing / frozen corpse extras
		put("Mythological Dye", ChatFormatting.GOLD);
		put("Brain Food", ChatFormatting.DARK_PURPLE);
		put("Antique Remedies", ChatFormatting.DARK_PURPLE);
		put("Cretan Urn", ChatFormatting.DARK_PURPLE);
		put("Crochet Tiger Plushie", ChatFormatting.DARK_PURPLE);
		put("Hilt of Revelations", ChatFormatting.BLUE);
		put("Tiki Mask", ChatFormatting.GOLD);
		put("Titanoboa Shed", ChatFormatting.GOLD);
		put("Emperor's Skull", ChatFormatting.BLUE);
		put("Megalodon Pet", ChatFormatting.WHITE);
		put("Magma Core", ChatFormatting.BLUE);
		put("Tungsten Key", ChatFormatting.DARK_PURPLE);
		put("Umber Key", ChatFormatting.DARK_PURPLE);
		put("Littlefoot Fluff", ChatFormatting.GOLD);
		put("Dwarven O's Metallic Minis", ChatFormatting.GOLD);
		put("Refined Tungsten", ChatFormatting.DARK_PURPLE);
		put("Refined Umber", ChatFormatting.DARK_PURPLE);
		put("Blue Goblin Egg", ChatFormatting.BLUE);
		put("Green Goblin Egg", ChatFormatting.GREEN);
		put("Red Goblin Egg", ChatFormatting.BLUE);
		put("Yellow Goblin Egg", ChatFormatting.BLUE);
		put("Goblin Egg", ChatFormatting.BLUE);
		put("Suspicious Scrap", ChatFormatting.BLUE);
		put("Dead Man's Chestplate", ChatFormatting.BLUE);
		put("Fine Aquamarine Gemstone", ChatFormatting.BLUE);
		put("Fine Citrine Gemstone", ChatFormatting.BLUE);
		put("Fine Onyx Gemstone", ChatFormatting.BLUE);
		put("Fine Peridot Gemstone", ChatFormatting.BLUE);
		put("Bejeweled Handle", ChatFormatting.BLUE);
		put("Enchanted Glacite", ChatFormatting.GREEN);
		put("Enchanted Tungsten", ChatFormatting.GREEN);
		put("Enchanted Umber", ChatFormatting.GREEN);
		put("Glacite Jewel", ChatFormatting.BLUE);
		put("Flawed Aquamarine Gemstone", ChatFormatting.GREEN);
		put("Flawed Citrine Gemstone", ChatFormatting.GREEN);
		put("Flawed Onyx Gemstone", ChatFormatting.GREEN);
		put("Flawed Peridot Gemstone", ChatFormatting.GREEN);
		put("Flawless Aquamarine Gemstone", ChatFormatting.DARK_PURPLE);
		put("Flawless Citrine Gemstone", ChatFormatting.DARK_PURPLE);
		put("Flawless Onyx Gemstone", ChatFormatting.DARK_PURPLE);
		put("Flawless Peridot Gemstone", ChatFormatting.DARK_PURPLE);
		put("Mithril Plate", ChatFormatting.BLUE);
		put("Tungsten Plate", ChatFormatting.BLUE);
		put("Umber Plate", ChatFormatting.BLUE);
		put("Glacite Amalgamation", ChatFormatting.DARK_PURPLE);
		// Kuudra armor (all helmets/chestplates/leggings/boots legendary per user)
		put("Aurora Helmet", ChatFormatting.GOLD); put("Aurora Chestplate", ChatFormatting.GOLD); put("Aurora Leggings", ChatFormatting.GOLD); put("Aurora Boots", ChatFormatting.GOLD);
		put("Crimson Helmet", ChatFormatting.GOLD); put("Crimson Chestplate", ChatFormatting.GOLD); put("Crimson Leggings", ChatFormatting.GOLD); put("Crimson Boots", ChatFormatting.GOLD);
		put("Terror Helmet", ChatFormatting.GOLD); put("Terror Chestplate", ChatFormatting.GOLD); put("Terror Leggings", ChatFormatting.GOLD); put("Terror Boots", ChatFormatting.GOLD);
		put("Fervor Helmet", ChatFormatting.GOLD); put("Fervor Chestplate", ChatFormatting.GOLD); put("Fervor Leggings", ChatFormatting.GOLD); put("Fervor Boots", ChatFormatting.GOLD);
		put("Hollow Helmet", ChatFormatting.GOLD); put("Hollow Chestplate", ChatFormatting.GOLD); put("Hollow Leggings", ChatFormatting.GOLD); put("Hollow Boots", ChatFormatting.GOLD);
		put("Flaming Chestplate", ChatFormatting.BLUE);
		put("Taurus Helmet", ChatFormatting.BLUE);
		put("Slug Boots", ChatFormatting.BLUE);
		put("Blade of the Volcano", ChatFormatting.BLUE);
		put("Staff of the Volcano", ChatFormatting.BLUE);
		put("Moogma Leggings", ChatFormatting.BLUE);
		put("Pitchin' Koi", ChatFormatting.BLUE);
		put("Master Skull - Tier 1", ChatFormatting.WHITE);
		put("Master Skull Tier 1", ChatFormatting.WHITE);
		put("Master Skull Tier I", ChatFormatting.WHITE);
		put("Master Skull - Tier 2", ChatFormatting.WHITE);
		put("Master Skull Tier 2", ChatFormatting.WHITE);
		put("Master Skull Tier II", ChatFormatting.WHITE);
		put("Master Skull - Tier 3", ChatFormatting.GREEN);
		put("Master Skull Tier 3", ChatFormatting.GREEN);
		put("Master Skull Tier III", ChatFormatting.GREEN);
		put("Master Skull - Tier 4", ChatFormatting.GREEN);
		put("Master Skull Tier 4", ChatFormatting.GREEN);
		put("Master Skull Tier IV", ChatFormatting.GREEN);
		put("Master Skull - Tier 5", ChatFormatting.BLUE);
		put("Master Skull Tier 5", ChatFormatting.BLUE);
		put("Master Skull Tier V", ChatFormatting.BLUE);
		put("Refined Mithril", ChatFormatting.DARK_PURPLE);
		put("Refined Titanium", ChatFormatting.GOLD);
		put("Refined Tungsten", ChatFormatting.DARK_PURPLE);
		put("Refined Umber", ChatFormatting.DARK_PURPLE);
		put("First Strike V", ChatFormatting.GREEN);
		put("Life Steal V", ChatFormatting.GREEN);
		put("Triple-Strike V", ChatFormatting.GREEN);
		put("Triple Strike V", ChatFormatting.GREEN);
		put("Drain V", ChatFormatting.GREEN);
		put("Golden Bounty", ChatFormatting.GOLD);
		put("Gold Bottle Cap", ChatFormatting.GOLD);
		put("Fateful Stinger", ChatFormatting.GOLD);
		put("Chain of the End Times", ChatFormatting.GOLD);
		put("Troubled Bubble", ChatFormatting.GOLD);
		put("Vibrant Coral", ChatFormatting.GOLD);
		put("Octopus Tendril", ChatFormatting.GOLD);
		put("Severed Pincer", ChatFormatting.GOLD);
		put("A Beginner's Guide to Pesthunting", ChatFormatting.GOLD);
		put("A Beginners Guide to Pesthunting", ChatFormatting.GOLD);
		put("Metaphysical Serum", ChatFormatting.DARK_PURPLE);
		put("Fire Protection VII", ChatFormatting.DARK_PURPLE);
		put("Projectile Protection VII", ChatFormatting.DARK_PURPLE);
		put("Blast Protection VII", ChatFormatting.DARK_PURPLE);
		put("Protection VII", ChatFormatting.DARK_PURPLE);
		put("Magma Urchin", ChatFormatting.DARK_PURPLE);
		put("Vicious III", ChatFormatting.WHITE);
		put("Counter-Strike V", ChatFormatting.GREEN);
				put("Fire Protection VI", ChatFormatting.BLUE);
				put("Projectile Protection VI", ChatFormatting.BLUE);
				put("Blast Protection VI", ChatFormatting.BLUE);
		put("Fire Protection V", ChatFormatting.GREEN);
		put("Projectile Protection V", ChatFormatting.GREEN);
		put("Blast Protection V", ChatFormatting.GREEN);		// Kuudra items explicit
		put("Inferno I", ChatFormatting.LIGHT_PURPLE);
		put("Ananke Shard", ChatFormatting.GOLD);
		put("Hellstorm Wand", ChatFormatting.GOLD);
		put("Tormentor", ChatFormatting.GOLD);
		put("Ananke Feather", ChatFormatting.BLUE);
		put("Burning Kuudra Core", ChatFormatting.BLUE);

		// Defaults from user-provided list (ONLY if absent; never override explicit/user-set rarities)
		putIfAbsent("Matcha Dye", ChatFormatting.GOLD);
		putIfAbsent("Brick Red Dye", ChatFormatting.GOLD);
		putIfAbsent("Celeste Dye", ChatFormatting.GOLD);
		putIfAbsent("Byzantium Dye", ChatFormatting.GOLD);
		putIfAbsent("Flame Dye", ChatFormatting.GOLD);
		putIfAbsent("Necron Dye", ChatFormatting.GOLD);
		putIfAbsent("Livid Dye", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Celadon Dye", ChatFormatting.GOLD);
		putIfAbsent("Archfiend Dye", ChatFormatting.GOLD);
		putIfAbsent("Mango Dye", ChatFormatting.GOLD);
		putIfAbsent("Tentacle Dye", ChatFormatting.GOLD);
		putIfAbsent("Fossil Dye", ChatFormatting.GOLD);
		putIfAbsent("Aquamarine Dye", ChatFormatting.GOLD);
		putIfAbsent("Iceberg Dye", ChatFormatting.GOLD);
		putIfAbsent("Pelt Dye", ChatFormatting.GOLD);
		putIfAbsent("Frostbitten Dye", ChatFormatting.GOLD);
		putIfAbsent("Periwinkle Dye", ChatFormatting.GOLD);
		putIfAbsent("Bone Dye", ChatFormatting.GOLD);
		putIfAbsent("Nyanza Dye", ChatFormatting.GOLD);
		putIfAbsent("Mocha Dye", ChatFormatting.GOLD);
		putIfAbsent("Wild Strawberry Dye", ChatFormatting.GOLD);
		putIfAbsent("Cyclamen Dye", ChatFormatting.GOLD);
		putIfAbsent("Holly Dye", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Pearlescent Dye", ChatFormatting.GOLD);
		putIfAbsent("Carmine Dye", ChatFormatting.GOLD);
		putIfAbsent("Dung Dye", ChatFormatting.GOLD);
		putIfAbsent("Midnight Dye", ChatFormatting.GOLD);
		putIfAbsent("Nadeshiko Dye", ChatFormatting.GOLD);
		putIfAbsent("Secret Dye", ChatFormatting.GOLD);
		putIfAbsent("Mythological Dye", ChatFormatting.GOLD);
		putIfAbsent("Warden Heart", ChatFormatting.GOLD);
		putIfAbsent("Judgement Core", ChatFormatting.GOLD);
		putIfAbsent("Overflux Capacitor", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Yoggie", ChatFormatting.GOLD);
		putIfAbsent("Kuudra Mandible", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Kuudra Tentacle", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Wheel of Fate", ChatFormatting.BLUE);
		putIfAbsent("Burning Kuudra Core", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Scorched Books", ChatFormatting.BLUE);
		putIfAbsent("Scorched Power Crystal", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Null Atom", ChatFormatting.BLUE);
		putIfAbsent("Null Sphere", ChatFormatting.BLUE);
		putIfAbsent("Raw Soulflow", ChatFormatting.BLUE);
		putIfAbsent("Twilight Arrow Poison", ChatFormatting.BLUE);
		putIfAbsent("Foul Flesh", ChatFormatting.BLUE);
		putIfAbsent("Revenant Viscera", ChatFormatting.BLUE);
		putIfAbsent("Revenant Flesh", ChatFormatting.GREEN);
		putIfAbsent("Tarantula Silk", ChatFormatting.BLUE);
		putIfAbsent("Tarantula Web", ChatFormatting.GREEN);
		putIfAbsent("Toxic Arrow Poison", ChatFormatting.BLUE);
		putIfAbsent("Wolf Tooth", ChatFormatting.GREEN);
		putIfAbsent("Hamster Wheel", ChatFormatting.BLUE);
		putIfAbsent("Spirit Bone", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Spirit Wing", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Apex Dragon Shard", ChatFormatting.GOLD);
		putIfAbsent("Power Dragon Shard", ChatFormatting.GOLD);
		putIfAbsent("Inferno Demonlord Shard", ChatFormatting.GOLD);
		putIfAbsent("Crown of Greed", ChatFormatting.GOLD);
		putIfAbsent("Washed-up Souvenir", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Megalodon", ChatFormatting.WHITE);
		putIfAbsent("Hound", ChatFormatting.WHITE);
		putIfAbsent("Radioactive Vial", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Deep Sea Orb", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Magma Core", ChatFormatting.GOLD);
		putIfAbsent("Water Hydra Head", ChatFormatting.GOLD);
		putIfAbsent("Bonzo's Staff", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Bonzo's Mask", ChatFormatting.BLUE);
		putIfAbsent("Master Skull - Tier 1", ChatFormatting.WHITE);
		putIfAbsent("Master Skull - Tier 2", ChatFormatting.GREEN);
		putIfAbsent("Master Skull - Tier 3", ChatFormatting.BLUE);
		putIfAbsent("Master Skull - Tier 4", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Master Skull - Tier 5", ChatFormatting.BLUE);
		putIfAbsent("Recombobulator 3000", ChatFormatting.GOLD);
		putIfAbsent("Auto Recombobulator 3000", ChatFormatting.GOLD);
		putIfAbsent("Fuming Potato Book", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Hot Potato Book", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Last Breath", ChatFormatting.GOLD);
		putIfAbsent("Shadow Fury", ChatFormatting.GOLD);
		putIfAbsent("Giant's Sword", ChatFormatting.GOLD);
		putIfAbsent("Necron's Handle", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Dark Claymore", ChatFormatting.GOLD);
		putIfAbsent("Implosion", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Shadow Warp", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Wither Shield", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Precursor Eye", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Bank I", ChatFormatting.BLUE);
		putIfAbsent("Bank II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Bank III", ChatFormatting.GOLD);
		putIfAbsent("Wisdom I", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Wisdom II", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Wisdom III", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Wisdom IV", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Wisdom V", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Last Stand I", ChatFormatting.BLUE);
		putIfAbsent("Last Stand II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Rejuvenate I", ChatFormatting.BLUE);
		putIfAbsent("Rejuvenate II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Rejuvenate III", ChatFormatting.GOLD);
		putIfAbsent("Combo I", ChatFormatting.BLUE);
		putIfAbsent("Combo II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Ultimate Jerry I", ChatFormatting.BLUE);
		putIfAbsent("Ultimate Jerry II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Ultimate Jerry III", ChatFormatting.GOLD);
		putIfAbsent("Ultimate Wise I", ChatFormatting.BLUE);
		putIfAbsent("Ultimate Wise II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("No Pain No Gain I", ChatFormatting.BLUE);
		putIfAbsent("No Pain No Gain II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("One For All I", ChatFormatting.GOLD);
		putIfAbsent("Soul Eater I", ChatFormatting.GOLD);
		putIfAbsent("Legion I", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Overload I", ChatFormatting.WHITE);
		putIfAbsent("Swarm I", ChatFormatting.DARK_PURPLE);
				putIfAbsent("Feather Falling VI", ChatFormatting.BLUE);
		putIfAbsent("Feather Falling VII", ChatFormatting.DARK_PURPLE);
				putIfAbsent("Infinite Quiver VI", ChatFormatting.BLUE);
		putIfAbsent("Infinite Quiver VII", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Rend II", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Rend I", ChatFormatting.WHITE);
				putIfAbsent("Lethality VI", ChatFormatting.BLUE);
		putIfAbsent("First Master Star", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Second Master Star", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Third Master Star", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Fourth Master Star", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Fifth Master Star", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Goldor the Fish", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Maxor the Fish", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Storm the Fish", ChatFormatting.LIGHT_PURPLE);
		putIfAbsent("Wither Catalyst", ChatFormatting.BLUE);
		putIfAbsent("Wither Blood", ChatFormatting.BLUE);
		putIfAbsent("Wither Cloak Sword", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Wither Helmet", ChatFormatting.GOLD);
		putIfAbsent("Wither Chestplate", ChatFormatting.GOLD);
		putIfAbsent("Wither Leggings", ChatFormatting.GOLD);
		putIfAbsent("Wither Boots", ChatFormatting.GOLD);
		putIfAbsent("Necromancer Sword", ChatFormatting.GOLD);
		putIfAbsent("Necromancer Lord Helmet", ChatFormatting.GOLD);
		putIfAbsent("Necromancer Lord Chestplate", ChatFormatting.GOLD);
		putIfAbsent("Necromancer Lord Leggings", ChatFormatting.GOLD);
		putIfAbsent("Necromancer Lord Boots", ChatFormatting.GOLD);
		putIfAbsent("Spirit Boots", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Spirit Sword", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Spirit Shortbow", ChatFormatting.GOLD);
		putIfAbsent("Spirit Mask", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Summoning Ring", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Soulweaver Gloves", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Fel Skull", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Precursor Gear", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Dark Orb", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Suspicious Vial", ChatFormatting.BLUE);
		putIfAbsent("Balloon Snake", ChatFormatting.BLUE);
		putIfAbsent("Red Nose", ChatFormatting.BLUE);
		putIfAbsent("Adaptive Chestplate", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Adaptive Leggings", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Adaptive Helmet", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Adaptive Boots", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Adaptive Belt", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Adaptive Blade", ChatFormatting.DARK_PURPLE);
		putIfAbsent("Scarf's Studies", ChatFormatting.BLUE);
		putIfAbsent("Red Scarf", ChatFormatting.BLUE);	}

	private Rarity() {}

	private static void put(String name, ChatFormatting c) {
		EXPLICIT.put(norm(name), c);
	}

	private static void putIfAbsent(String name, ChatFormatting c) {
		EXPLICIT.putIfAbsent(norm(name), c);
	}

	/**
	 * Returns the drop-category rarity colour for an item, or {@code null} when
	 * the item has no known entry in the rarity table/fallbacks.
	 */
	public static ChatFormatting knownColor(String itemName) {
		String k = norm(itemName);
		if (k.isEmpty()) return null;
		ChatFormatting explicit = EXPLICIT.get(k);
		if (explicit != null) return explicit;

		// All dragon fragments are Epic.
		if (k.contains("dragon fragment")) return ChatFormatting.DARK_PURPLE;

		// Dyes: all legendary, except Holly and Livid
		if (isDyeName(k)) {
			if (k.contains("holly dye") || k.contains("livid dye")) return ChatFormatting.DARK_PURPLE; // epic
			return ChatFormatting.GOLD; // legendary
		}

		// Generic fallbacks for known names not in explicit list
		if (k.contains("master skull")) {
			if (k.endsWith(" 5") || k.endsWith(" v") || k.contains("tier 5") || k.contains("tier v")) return ChatFormatting.BLUE; // rare
			if (k.endsWith(" 4") || k.endsWith(" iv") || k.contains("tier 4") || k.contains("tier iv")) return ChatFormatting.GREEN; // uncommon
			if (k.endsWith(" 3") || k.endsWith(" iii") || k.contains("tier 3") || k.contains("tier iii")) return ChatFormatting.GREEN; // uncommon
			return ChatFormatting.WHITE; // tier 1/2 common
		}
		if (k.matches(".*\\bvii\\b.*")) return ChatFormatting.DARK_PURPLE; // VII epic (fallback)
		if (k.matches(".*\\bvi\\b.*")) return ChatFormatting.BLUE; // all VI rare (requested)
		if (k.matches(".*\\bv\\b.*")) return ChatFormatting.GREEN; // all V uncommon except explicit mythics above (requested)
		if (k.matches(".*\\biv\\b.*")) return ChatFormatting.WHITE; // all IV common (fallback)
		if (k.contains("warden heart") || k.contains("judgement core")) return ChatFormatting.GOLD;
		if (k.contains("necron") && (k.contains("handle") || k.contains("blade"))) return ChatFormatting.GOLD;
		if (k.contains("recombobulator")) return ChatFormatting.GOLD;
		if (k.contains("hot potato book") || k.contains("fuming potato book")) return ChatFormatting.DARK_PURPLE;
		if (k.contains("master star")) return ChatFormatting.DARK_PURPLE;
		if (k.contains("magma lord")) return ChatFormatting.GOLD;
		if (k.contains("dye")) return ChatFormatting.GOLD;
		if (k.contains("enchanted book")) return ChatFormatting.DARK_PURPLE;
		// Gemstone tiers (fallback)
		if (k.startsWith("flawless ") && k.endsWith(" gemstone")) return ChatFormatting.DARK_PURPLE; // epic
		if (k.startsWith("fine ") && k.endsWith(" gemstone")) return ChatFormatting.BLUE; // rare
		if (k.startsWith("flawed ") && k.endsWith(" gemstone")) return ChatFormatting.GREEN; // uncommon
		if (k.startsWith("rough ") && k.endsWith(" gemstone")) return ChatFormatting.WHITE; // common
		return null;
	}

	/** Rarity colour for an item, defaulting to common (white) when unknown. */
	public static ChatFormatting color(String itemName) {
		ChatFormatting c = knownColor(itemName);
		return c == null ? ChatFormatting.WHITE : c;
	}

	/** Higher = rarer. */
	public static int rank(String itemName) {
		ChatFormatting c = color(itemName);
		return switch (c) {
			case LIGHT_PURPLE -> 6; // mythic
			case GOLD -> 5; // legendary
			case DARK_PURPLE -> 4; // epic
			case BLUE -> 3; // rare
			case GREEN -> 2; // uncommon
			case WHITE, GRAY -> 1; // common
			default -> 1;
		};
	}

	/** Same colour as {@link #color(String)} but as ARGB for the GUI. */
	public static int argb(String itemName, float alpha) {
		return argb(color(itemName), alpha);
	}

	private static boolean isDyeName(String normalized) {
		return normalized.endsWith(" dye") || (normalized.endsWith("dye") && normalized.contains(" "));
	}

	/** Converts a Minecraft chat colour to ARGB. */
	public static int argb(ChatFormatting fmt, float alpha) {
		int rgb = switch (fmt) {
			case LIGHT_PURPLE -> 0xFF55FF;
			case GOLD -> 0xFFAA00;
			case DARK_PURPLE -> 0xAA00AA;
			case BLUE -> 0x5555FF;
			case AQUA -> 0x55FFFF;
			case GREEN -> 0x55FF55;
			case RED -> 0xFF5555;
			case YELLOW -> 0xFFFF55;
			case GRAY -> 0xAAAAAA;
			case DARK_GRAY -> 0x555555;
			case WHITE -> 0xFFFFFF;
			default -> 0xFFFFFF;
		};
		return (Math.round(Paint.clamp(alpha, 0f, 1f) * 255) << 24) | rgb;
	}

	private static String norm(String v) {
		if (v == null) return "";
		// Drop stack quantities ("Revenant Flesh x2", "Protector Dragon Fragment x3") so
		// rarity is resolved from the item name itself.
		String plain = ItemNames.unwrapEnchantedBook(v).replaceAll("(?i)\\s+x\\d{1,4}\\s*[.!]*$", "");
		return plain.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
	}
}
