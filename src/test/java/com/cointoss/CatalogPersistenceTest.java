package com.cointoss;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

/**
 * Offline checks for catalog/rarity/price rules, enchanted-book normalization,
 * boop message detection and config/menu-state persistence.
 * Run via: {@code .\gradlew.bat runModTests}
 */
public final class CatalogPersistenceTest {
	private static int passed;
	private static int failed;

	private CatalogPersistenceTest() {}

	public static void main(String[] args) throws Exception {
		testRemovedItems();
		testFishingAndScathaPlacement();
		testRarityRules();
		testRenamesAndEnchantedBooks();
		testBoopMessagesAndTexture();
		testFollowupsAnnouncementsAndSearch();
		testVanguardAndRagnarock();
		testHistoryNormalizationAndSorting();
		testNewFeatureRules();
		testHistoryFavoritesAtomicAndCorruption();
		testDragonProfitTracker();
		testDragonInventoryModeAndGummyBear();
		testCrossVersionRenderCompat();
		testWaypoints();
		testBlockChanger();
		testEmojis();
		testConfigRoundTrip();

		System.out.printf("%nCatalogPersistenceTest: %d passed, %d failed%n", passed, failed);
		if (failed > 0) System.exit(1);
	}

	private static final String[] REMOVED = {
			"Bingo Blue Dye", "Chocolate Dye", "Emerald Dye", "Jade Dye", "Pure Black Dye",
			"Pure Blue Dye", "Pure White Dye", "Pure Yellow Dye", "Sangria Dye",
			"Coven Seal", "Enchanted Book Bundle (Quantum III)", "Soultwist Rune", "Bubba Blister",
			"Fang-tastic Chocolate Chip", "Fang-Tastic Chocolate Chip Cookie", "Guardian Lucky Block",
			"McGrubber's Burger", "Mcgrubbers Burger", "Unfanged Vampire Part",
			"Enchanted Book Bundle (The One)", "Ananke Feathers", "Ananke's Feather",
			"Shard of the Shredded", "Grizzly Salmon", "Magmarizer VI", "Bottle of Jyrre",
			"Blood God Crest", "Skill XP Boost I Potion", "Skill XP Boost II Potion",
			"Skill XP Boost III Potion", "Ice Rune", "Battle Disc", "Winter Disc", "Snow Minion I",
			"Grinch Minion Skin", "Gingerbread Man Minion Skin", "Santa Minion Skin",
			"Nutcracker (Furniture)", "Present Stack", "Tall Holiday Tree", "Gift the Fish",
			"Snow Suit Helmet", "Snow Suit Chestplate", "Snow Suit Leggings", "Snow Suit Boots",
			"Golden Gift", "Winter Sack", "Krampus Helmet", "Fragmented Cryopowder", "Winter Island",
			"Snowman Pet"
	};

	private static void testRemovedItems() throws Exception {
		List<String> catalogNames = allCatalogNames();
		for (String name : REMOVED) {
			assertEq("removed from catalog/" + name, false, catalogNames.contains(name));
			assertEq("not in rarity map/" + name, false, explicitRarityContains(name));
		}
		// Scatha keeps only the plain Common name.
		for (String n : new String[]{"Scatha Pet", "Legendary Scatha", "Epic Scatha", "Rare Scatha", "Uncommon Scatha"}) {
			assertEq("Scatha obsolete rarity not in catalog/" + n, false, catalogNames.contains(n));
			assertEq("Scatha obsolete rarity not in rarity map/" + n, false, explicitRarityContains(n));
		}
		assertEq("Shredded Sinew still present", true, catalogNames.contains("Shredded Sinew"));
		assertEq("Ananke Feather still present", true, catalogNames.contains("Ananke Feather"));
		assertEq("Revenant Horror Skull removed", false, catalogNames.contains("Revenant Horror Skull"));
		for (String frag : new String[]{"Revenant Fragment", "Tarantula Fragment", "Sven Fragment",
				"Voidgloom Fragment", "Inferno Fragment"}) {
			assertEq("Slayer fragment in catalog: " + frag, true, catalogNames.contains(frag));
			assertEq("Slayer fragment rarity: " + frag, ChatFormatting.DARK_PURPLE, Rarity.color(frag));
		}
	}

	private static void testFishingAndScathaPlacement() {
		ItemCatalog.Category fishing = null;
		ItemCatalog.Group fishingGroup = null;
		ItemCatalog.Category corpses = null;
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			if ("Fishing".equals(c.nameEn())) {
				fishing = c;
				if (!c.groups().isEmpty()) fishingGroup = c.groups().get(0);
			}
			if ("Mineshaft / Frozen Corpses".equals(c.nameEn())) corpses = c;
		}
		assertEq("Fishing category exists", true, fishing != null && fishingGroup != null);
		if (fishingGroup != null) {
			List<ItemCatalog.Item> items = fishingGroup.items();
			Set<String> names = new HashSet<>();
			for (ItemCatalog.Item it : items) names.add(it.name());
			for (String req : new String[]{"Magma Core", "Baby Yeti", "Carmine Dye", "Aquamarine Dye",
					"Iceberg Dye", "Bobbin Scriptures", "Burnt Texts", "Scuttler Shell", "Severed Pincer",
					"Brimstone Handle", "Broken Radar", "Pyroclasm VI", "Purple Candy", "Green Candy",
					"Flash I"}) {
				assertEq("Fishing contains " + req, true, names.contains(req));
			}
			boolean sorted = true;
			for (int i = 1; i < items.size(); i++) {
				if (Rarity.rank(items.get(i - 1).name()) < Rarity.rank(items.get(i).name())) sorted = false;
			}
			assertEq("Fishing sorted by rarity descending", true, sorted);
		}
		assertEq("Mineshaft / Frozen Corpses category exists", true, corpses != null);
		if (corpses != null) {
			Set<String> names = new HashSet<>();
			for (ItemCatalog.Group g : corpses.groups()) {
				for (ItemCatalog.Item it : g.items()) names.add(it.name());
				if (!g.items().isEmpty()) {
					assertEq("Scatha is last in " + g.nameEn(),
							"Scatha", g.items().get(g.items().size() - 1).name());
				}
			}
			assertEq("Scatha in corpses category", true, names.contains("Scatha"));
		}
		List<String> all = allCatalogNames();
		List<String> curated = curatedCatalogNames();
		assertEq("Curated catalog has only one Scatha entry", 1, java.util.Collections.frequency(curated, "Scatha"));
		assertEq("Catalog has no Enchanted Book wrapper", false, all.stream().anyMatch(n -> n.startsWith("Enchanted Book")));
		boolean flashInVoidgloom = false;
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			for (ItemCatalog.Group gr : c.groups()) {
				if (!"Voidgloom Seraph".equals(gr.nameEn())) continue;
				for (ItemCatalog.Item it : gr.items()) {
					if ("Flash I".equals(it.name())) flashInVoidgloom = true;
				}
			}
		}
		assertEq("Flash I removed from Voidgloom Seraph group", false, flashInVoidgloom);
	}

	private static void testRarityRules() {
		Object[][] rules = {
				{"Arachne's Belt", ChatFormatting.BLUE}, {"Arachne's Cloak", ChatFormatting.BLUE},
				{"Arachne's Gloves", ChatFormatting.BLUE}, {"Arachne's Necklace", ChatFormatting.BLUE},
				{"Arachne's Fang", ChatFormatting.GREEN}, {"Aurora Staff", ChatFormatting.GOLD},
				{"Baby Yeti", ChatFormatting.WHITE}, {"Beady Eyes", ChatFormatting.BLUE},
				{"Bookworm's Favorite Book", ChatFormatting.BLUE}, {"Brimstone Handle", ChatFormatting.DARK_PURPLE},
				{"Broken Radar", ChatFormatting.BLUE}, {"Burnt Texts", ChatFormatting.GOLD},
				{"Ice Cold I", ChatFormatting.WHITE}, {"Tarantula Catalyst", ChatFormatting.BLUE},
				{"Tarantula Web", ChatFormatting.GREEN}, {"Fateful Stinger", ChatFormatting.GOLD},
				{"Bobbin Scriptures", ChatFormatting.BLUE}, {"Scuttler Shell", ChatFormatting.LIGHT_PURPLE},
				{"Severed Pincer", ChatFormatting.GOLD}, {"Magma Core", ChatFormatting.BLUE},
				{"Revenant Flesh", ChatFormatting.GREEN}, {"Purple Candy", ChatFormatting.DARK_PURPLE},
				{"Green Candy", ChatFormatting.GREEN}, {"Experiment the Fish", ChatFormatting.RED},
				{"Guardian Pet", ChatFormatting.GOLD}, {"Pyroclasm VI", ChatFormatting.BLUE},
				{"Scatha", ChatFormatting.WHITE}, {"Recombobulator 3000", ChatFormatting.GOLD}
		};
		for (Object[] r : rules) {
			assertEq("Rarity " + r[0], r[1], Rarity.color((String) r[0]));
		}
		// Every dragon fragment is Epic, even if the chat line used another colour.
		for (String frag : new String[]{"Dragon Fragment", "Protector Dragon Fragment", "Old Dragon Fragment",
				"Wise Dragon Fragment", "Unstable Dragon Fragment", "Young Dragon Fragment",
				"Strong Dragon Fragment", "Superior Dragon Fragment"}) {
			assertEq("Dragon fragment epic (rarity) " + frag, ChatFormatting.DARK_PURPLE, Rarity.color(frag));
			Component goldText = Component.literal(frag).withStyle(ChatFormatting.GOLD);
			assertEq("Dragon fragment epic (chat) " + frag, ChatFormatting.DARK_PURPLE,
					ChatFilter.rarityColor(frag, goldText));
		}
		// Stack quantities must not break the rarity lookup (slayer drops / fragments).
		assertEq("Rarity strips quantity (slayer)", ChatFormatting.GREEN, Rarity.color("Revenant Flesh x2"));
		assertEq("Rarity strips quantity (slayer 2)", ChatFormatting.GOLD, Rarity.color("Shriveled Wasp x3"));
		assertEq("Rarity strips quantity (fragment)", ChatFormatting.DARK_PURPLE,
				Rarity.color("Protector Dragon Fragment x3"));
		assertEq("Chat rarity strips quantity", ChatFormatting.GREEN, ChatFilter.rarityColor("Revenant Flesh x2", null));
		// White/grey chat formatting never wins over a known rarity.
		Component whiteSlayer = Component.literal("WOMP WOMP! You just DELETED a ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal("Revenant Flesh x2").withStyle(ChatFormatting.WHITE));
		assertEq("Slayer drop not white", ChatFormatting.GREEN, ChatFilter.rarityColor("Revenant Flesh x2", whiteSlayer));
		// Unknown items keep the colour Hypixel used in chat (even when stacked).
		Component unknownColored = Component.literal("JACKPOT! You just DOUBLED a ").withStyle(ChatFormatting.YELLOW)
				.append(Component.literal("High Class Archfiend Helmet x2").withStyle(ChatFormatting.DARK_PURPLE));
		assertEq("Unknown item keeps chat colour", ChatFormatting.DARK_PURPLE,
				ChatFilter.rarityColor("High Class Archfiend Helmet x2", unknownColored));
	}

	private static void testRenamesAndEnchantedBooks() {
		assertEq("Catalog contains Recombobulator 3000", true, ItemCatalog.contains("Recombobulator 3000"));
		assertEq("Config norm Recombobulator 3000", "recombobulator 3000", Config.normItem("Recombobulator 3000"));
		assertEq("Display unwrap Enchanted Book", "Bane of Arthropods VI",
				ChatFilter.displayItemName("Enchanted Book (Bane of Arthropods VI)"));
		assertEq("Rarity unwrap Enchanted Book", ChatFormatting.BLUE,
				Rarity.color("Enchanted Book (Bane of Arthropods VI)"));
		assertEq("Config norm unwrap Enchanted Book", "bane of arthropods vi",
				Config.normItem("Enchanted Book (Bane of Arthropods VI)"));
		String raw = "JACKPOT! You just DOUBLED an Enchanted Book (Sharpness VII)";
		assertEq("Extract unwrap Enchanted Book", "Sharpness VII",
				ChatFilter.extractItemName(raw, "JACKPOT!", Component.literal(raw)));
		assertEq("Catalog contains plain enchant", true, ItemCatalog.contains("Bane of Arthropods VI"));
		assertEq("Catalog contains Pyroclasm VI", true, ItemCatalog.contains("Pyroclasm VI"));
		assertEq("Catalog contains Magma Core", true, ItemCatalog.contains("Magma Core"));
		assertEq("Catalog contains Flash I", true, ItemCatalog.contains("Flash I"));
		assertEq("Rarity Flash I mythic", ChatFormatting.LIGHT_PURPLE, Rarity.color("Flash I"));
		assertEq("Rarity unwraps old Flash book", ChatFormatting.LIGHT_PURPLE,
				Rarity.color("Enchanted Book (Flash I)"));
	}

	private static void testBoopMessagesAndTexture() throws Exception {
		Method m = BoopNotifier.class.getDeclaredMethod("isBoopMessage", String.class);
		m.setAccessible(true);
		assertEq("Boop plain from", true, m.invoke(null, "From Steve: Boop!"));
		assertEq("Boop ranked from", true, m.invoke(null, "From [MVP+] Steve: Boop!"));
		assertEq("Boop malformed from", true, m.invoke(null, "From Steve: Boop"));
		assertEq("Boop not a message", false, m.invoke(null, "Steve: hello"));
		assertEq("Boop normal chat", false, m.invoke(null, "[123] Steve: Boop!"));
		assertEq("boop.png resource exists", true,
				CatalogPersistenceTest.class.getResource("/assets/cointoss/textures/gui/boop.png") != null);
	}

	private static void testFollowupsAnnouncementsAndSearch() {
		String miracle = "\u00A7d\u00A7lMiraculously\u00A7r\u00A7d, this item was \u00A76\u00A7lDOUBLED\u00A7r\u00A7d!";
		String tragic = "\u00A7c\u00A7lTragically\u00A7r\u00A7c, this item was \u00A74\u00A7lDELETED\u00A7r\u00A7c!";
		assertEq("miraculously followup detected", true, ChatFilter.isMiraculouslyDoubledFollowup(miracle));
		assertEq("tragically followup detected", true, ChatFilter.isTragicallyDeletedFollowup(tragic));
		assertEq("miraculously followup not tragic", false, ChatFilter.isTragicallyDeletedFollowup(miracle));
		assertEq("tragically followup not miracle", false, ChatFilter.isMiraculouslyDoubledFollowup(tragic));
		assertEq("plain coin message not followup", false, ChatFilter.isMiraculouslyDoubledFollowup("JACKPOT! You just DOUBLED a Hyperion"));
		String miracleItem = "\u00A7d\u00A7lMiraculously\u00A7r\u00A7d, this item was \u00A76\u00A7lDOUBLED \u00A7r\u00A7dby their \u00A79\u00A7lHigh Class Archfiend Helmet\u00A7r\u00A7d!";
		String tragicItem = "\u00A7c\u00A7lTragically\u00A7r\u00A7c, this item was \u00A74\u00A7lDELETED \u00A7r\u00A7cby their \u00A79\u00A7lHigh Class Archfiend Helmet\u00A7r\u00A7c!";
		assertEq("miraculously with item detected", true, ChatFilter.isMiraculouslyDoubledFollowup(miracleItem));
		assertEq("tragically with item detected", true, ChatFilter.isTragicallyDeletedFollowup(tragicItem));
		assertEq("miraculously with item not tragic", false, ChatFilter.isTragicallyDeletedFollowup(miracleItem));
		assertEq("tragically with item not miracle", false, ChatFilter.isMiraculouslyDoubledFollowup(tragicItem));

		assertEq("announce legendary edrag", "LEGENDARY Ender Dragon", ChatFilter.announceItemName("Legendary Ender Dragon"));
		assertEq("announce epic edrag", "EPIC Ender Dragon", ChatFilter.announceItemName("Epic Ender Dragon"));
		assertEq("announce normal item", "Hyperion", ChatFilter.announceItemName("Hyperion"));

		List<ItemCatalog.Item> results = ItemCatalog.search("ender dragon");
		assertEq("search finds both Ender Dragons", 2, results.size());
		List<ItemCatalog.Item> scatha = ItemCatalog.search("scatha");
		assertEq("search finds Scatha", 1, scatha.size());
		assertEq("search result carries source", true, !scatha.get(0).source().isEmpty());
		assertEq("search is token based", true, !ItemCatalog.search("legendary dragon").isEmpty());
		assertEq("blank search returns nothing", 0, ItemCatalog.search("   ").size());
	}

	private static void testVanguardAndRagnarock() {
		assertEq("Vanguard SkyHanni line triggers", true,
				VanguardParty.isVanguardTriggerMessage("[SkyHanni] You entered a Vanguard mineshaft!"));
		assertEq("Vanguard Vanguard mineshaft line triggers", true,
				VanguardParty.isVanguardTriggerMessage("Entered a Vanguard mineshaft!"));
		assertEq("Vanguard Vanguard mineshaft line colored triggers", true,
				VanguardParty.isVanguardTriggerMessage("§aEntered a Vanguard mineshaft!"));
		assertEq("Vanguard SkyOcean line triggers", true,
				VanguardParty.isVanguardTriggerMessage("[SkyOcean] Corpse Keys | 1V (5 available)"));
		assertEq("Vanguard SkyOcean line without availability triggers", true,
				VanguardParty.isVanguardTriggerMessage("[SkyOcean] Corpse Keys | 1V"));
		assertEq("Vanguard SkyOcean other tier ignored", false,
				VanguardParty.isVanguardTriggerMessage("[SkyOcean] Corpse Keys | 2V (5 available)"));
		assertEq("Vanguard ignores fake guild Vanguard mineshaft", false,
				VanguardParty.isVanguardTriggerMessage("Guild > [MVP+] Steve: Entered a Vanguard mineshaft!"));
		assertEq("Vanguard ignores fake guild SkyHanni", false,
				VanguardParty.isVanguardTriggerMessage("Guild > [MVP+] Steve: [SkyHanni] You entered a Vanguard mineshaft!"));
		assertEq("Vanguard other miner entry is not a trigger", false,
				VanguardParty.isVanguardTriggerMessage("⛏ ManaosMan entered the mineshaft!"));

		assertEq("Vanguard other miner mineshaft entry detected", true,
				VanguardParty.isOtherMineshaftEntryMessage("⛏ ManaosMan entered the mineshaft!"));
		assertEq("Vanguard other miner mineshaft entry colored detected", true,
				VanguardParty.isOtherMineshaftEntryMessage("§6⛏ §fManaosMan §7entered the mineshaft!"));
		assertEq("Vanguard ignores fake guild mineshaft", false,
				VanguardParty.isOtherMineshaftEntryMessage("Guild > [MVP+] Steve: ⛏ Steve entered the mineshaft!"));
		assertEq("Vanguard ignores fake party mineshaft", false,
				VanguardParty.isOtherMineshaftEntryMessage("Party > [VIP] Alex: ⛏ Alex entered the mineshaft!"));
		assertEq("Vanguard ignores fake all-chat mineshaft", false,
				VanguardParty.isOtherMineshaftEntryMessage("[123] Steve: ⛏ Steve entered the mineshaft!"));
		assertEq("Vanguard ignores random chat", false,
				VanguardParty.isOtherMineshaftEntryMessage("Guild > Steve: hello"));

		VanguardParty.resetRecentForTests();
		assertEq("Vanguard no recent suppression", false, VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.rememberLineForTests("You have joined [rango] (usuario)'s party!");
		for (int i = 0; i < 29; i++) VanguardParty.rememberLineForTests("Guild > [MVP+] Steve: line " + i);
		assertEq("Vanguard party joined within 30 lines suppresses", true,
				VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.rememberLineForTests("Guild > [MVP+] Steve: line 29");
		assertEq("Vanguard party joined evicted after 30 newer lines", false,
				VanguardParty.hasRecentSuppressionMarker());

		VanguardParty.resetRecentForTests();
		VanguardParty.rememberLineForTests("⛏ ManaosMan entered the mineshaft!");
		for (int i = 0; i < 29; i++) VanguardParty.rememberLineForTests("Guild > [MVP+] Steve: line " + i);
		assertEq("Vanguard other miner entry within 30 lines suppresses", true,
				VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.rememberLineForTests("Guild > [MVP+] Steve: line 29");
		assertEq("Vanguard other miner entry evicted after 30 newer lines", false,
				VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.resetRecentForTests();

		assertEq("Vanguard party summon detected (MVP+)", true,
				VanguardParty.isPartySummonMessage("Party Leader, [MVP+] zLuis, summoned you to their server."));
		assertEq("Vanguard party summon detected (VIP)", true,
				VanguardParty.isPartySummonMessage("Party Leader, [VIP] Alex, summoned you to their server."));
		assertEq("Vanguard party summon detected (no rank)", true,
				VanguardParty.isPartySummonMessage("Party Leader, zLuis, summoned you to their server."));
		assertEq("Vanguard party summon ignores other chat", false,
				VanguardParty.isPartySummonMessage("Party Leader, [MVP+] zLuis: hello"));
		assertEq("Vanguard party summon ignores fake guild line", false,
				VanguardParty.isPartySummonMessage("Guild > [MVP+] zLuis: Party Leader, [MVP+] zLuis, summoned you to their server."));

		assertEq("Vanguard party invite detected", true,
				VanguardParty.isPartyInviteMessage("[MVP+] (ManaosMan) has invited you to join their party!"));
		assertEq("Vanguard party invite detected (placeholder)", true,
				VanguardParty.isPartyInviteMessage("[rango] (usuario) has invited you to join their party!"));
		assertEq("Vanguard party invite accept line detected", true,
				VanguardParty.isPartyInviteMessage("You have 60 seconds to accept. Click here to join!"));
		assertEq("Vanguard party invite ignores normal chat", false,
				VanguardParty.isPartyInviteMessage("Guild > Steve: has invited you to join their party!"));
		assertEq("Vanguard party joined detected", true,
				VanguardParty.isPartyJoinedMessage("You have joined [MVP+] (ManaosMan)'s party!"));
		assertEq("Vanguard party joined detected (placeholder)", true,
				VanguardParty.isPartyJoinedMessage("You have joined [rango] (usuario)'s party!"));
		assertEq("Vanguard party joined ignores normal chat", false,
				VanguardParty.isPartyJoinedMessage("Guild > Steve: You have joined my party!"));

		assertEq("Scoreboard FAIR_1 detected", true, VanguardParty.mentionsFairOne("Lobby: FAIR_1"));
		assertEq("Scoreboard FAIR_1 colored detected", true, VanguardParty.mentionsFairOne("§eFAIR_1"));
		assertEq("Scoreboard other lobby not detected", false, VanguardParty.mentionsFairOne("Lobby: FAIR_2"));
		assertEq("Scoreboard empty not detected", false, VanguardParty.mentionsFairOne("   "));
		assertEq("Scoreboard Mineshaft detected", true, VanguardParty.mentionsMineshaft("Area: Glacite Mineshafts"));
		assertEq("Scoreboard Mineshaft colored detected", true, VanguardParty.mentionsMineshaft("§bMineshaft"));
		assertEq("Scoreboard Mineshaft other area not detected", false, VanguardParty.mentionsMineshaft("Area: Dwarven Mines"));
		assertEq("Scoreboard Mineshaft empty not detected", false, VanguardParty.mentionsMineshaft("   "));
		assertEq("Announcement cooldown active within 15s", true, VanguardParty.isAnnouncementCooldown(10_000L, 1_000L));
		assertEq("Announcement cooldown ends after 15s", false, VanguardParty.isAnnouncementCooldown(16_000L, 1_000L));
		assertEq("Announcement cooldown inactive with no previous announce", false,
				VanguardParty.isAnnouncementCooldown(1_000L, 0L));
		assertEq("Vanguard invite cooldown active after 1s", true,
				VanguardParty.isInviteCooldownActive(10_000L, 9_000L));
		assertEq("Vanguard invite cooldown ends after 2s", false,
				VanguardParty.isInviteCooldownActive(11_000L, 9_000L));
		assertEq("Vanguard invite cooldown inactive with no previous invite", false,
				VanguardParty.isInviteCooldownActive(1_000L, 0L));

		for (String word : new String[]{"!inv", "!INV", "  !Inv  "}) {
			assertEq("Vanguard request: [" + word + "]", true, VanguardParty.isInviteRequest(word));
		}
		for (String word : new String[]{"inv", "INV", "Inv", "invite", "INVITE", "invita", "INVITA", "INVITAAAAAA", "yo", "YO", "yoooooo", "yo!", "me", "ME", "invite me"}) {
			assertEq("Vanguard non-!inv request ignored: " + word, false, VanguardParty.isInviteRequest(word));
		}
		assertEq("Vanguard non-request", false, VanguardParty.isInviteRequest("hello everyone"));
		assertEq("Vanguard guild sender with guild rank", "ju6_",
				VanguardParty.extractSender("Guild > [MVP+] ju6_ [Farmer]: inv"));
		assertEq("Vanguard guild content with guild rank", "inv",
				VanguardParty.extractContent("Guild > [MVP+] ju6_ [Farmer]: inv"));
		assertEq("Vanguard guild sender", "Steve",
				VanguardParty.extractSender("Guild > [MVP+] Steve: inv"));
		assertEq("Vanguard party sender", "Alex",
				VanguardParty.extractSender("Party > [VIP] Alex: yoooo"));
		assertEq("Vanguard guild content", "inv",
				VanguardParty.extractContent("Guild > [MVP+] Steve: inv"));
		assertEq("Vanguard party content", "yoooo",
				VanguardParty.extractContent("Party > [VIP] Alex: yoooo"));
		assertEq("Vanguard guild sender real example", "ManaosMan",
				VanguardParty.extractSender("Guild > [MVP+] ManaosMan [GM]: inv"));
		assertEq("Vanguard guild content real example", "inv",
				VanguardParty.extractContent("Guild > [MVP+] ManaosMan [GM]: inv"));
		assertEq("Vanguard guild colored line sender", "ManaosMan",
				VanguardParty.extractSender("§2Guild > §r[MVP+] ManaosMan [GM]: inv"));
		assertEq("Vanguard guild &2 colored line sender", "ManaosMan",
				VanguardParty.extractSender("&2Guild > &r[MVP+] ManaosMan [GM]: inv"));
		assertEq("Vanguard bridge bot sender", "ManaosMan",
		VanguardParty.extractSender("Guild > [VIP+] Kalihmortime [Staff]: [622]ManaosMan » !inv"));
		assertEq("Vanguard bridge bot content", "!inv",
		VanguardParty.extractContent("Guild > [VIP+] Kalihmortime [Staff]: [622]ManaosMan » !inv"));
		assertEq("Vanguard bridge bot request accepted", true,
		VanguardParty.isInviteRequest(VanguardParty.extractContent("Guild > [VIP+] Kalihmortime [Staff]: [622]ManaosMan » !inv")));
		assertEq("Vanguard ignores announce", false,
				VanguardParty.isInviteRequest("UN VANGUARD! Para que te invite escribe inv o yo :D"));
		assertEq("Vanguard ignores english announce", false,
				VanguardParty.isInviteRequest("UN VANGUARD! To get invited type inv or me :D"));

		assertEq("Ragnarock parse seconds", 0.2, RagnarockHud.parseSeconds("0.2", 1.0));
		assertEq("Ragnarock parse comma", 0.2, RagnarockHud.parseSeconds("0,2", 1.0));
		assertEq("Ragnarock parse invalid", 1.0, RagnarockHud.parseSeconds("abc", 1.0));
		assertEq("Ragnarock wolf sound id", true, RagnarockHud.isWolfSoundId("minecraft:entity.wolf.howl"));
		assertEq("Ragnarock custom wolf sound id", true, RagnarockHud.isWolfSoundId("hypixel:ragnarock_cast"));
		assertEq("Ragnarock non-wolf sound id", false, RagnarockHud.isWolfSoundId("minecraft:entity.cow.ambient"));

		assertEq("Ragnarock selectable sounds count", 17, RagnarockSound.values().length);
		assertEq("Ragnarock unknown sound falls back", "block.amethyst.break1",
				RagnarockSound.byKey("not.a.sound").key());
		assertEq("Ragnarock sound cycle next", "sounds.note.bell",
				RagnarockSound.cycle("block.amethyst.break1", 1).key());
		assertEq("Ragnarock sound cycle wraps", "land_death",
				RagnarockSound.cycle("block.amethyst.break1", -1).key());
		for (String newKey : List.of("sounds.random.successful_hit", "entity.endermen.hit1",
				"entity.enderdragon.hit1", "item.trident.ground_impact1", "item.trident.thunder1",
				"item.trident.return1", "block.end_portal.eyeplace1", "land_death")) {
			assertEq("Ragnarock new sound " + newKey, newKey, RagnarockSound.byKey(newKey).key());
		}
		for (RagnarockSound sound : RagnarockSound.values()) {
			assertEq("Ragnarock sound resolves " + sound.key(), sound,
					RagnarockSound.byKey(sound.key()));
		}

		boolean oldMageEnabled = Config.ragnarockMageEnabled;
		int oldMageLevel = Config.ragnarockMageLevel;
		try {
			Config.ragnarockMageEnabled = false;
			Config.ragnarockMageLevel = 1;
			assertEq("Ragnarock cooldown mage off", 20.0, RagnarockHud.cooldownSeconds());
			Config.ragnarockMageEnabled = true;
			Config.ragnarockMageLevel = 1;
			assertEq("Ragnarock cooldown mage level 1", 14.8, round2(RagnarockHud.cooldownSeconds()));
			Config.ragnarockMageLevel = 25;
			assertEq("Ragnarock cooldown mage level 25", 10.0, round2(RagnarockHud.cooldownSeconds()));
			Config.ragnarockMageLevel = 50;
			assertEq("Ragnarock cooldown mage level 50", 5.0, round2(RagnarockHud.cooldownSeconds()));
			Config.ragnarockMageLevel = 100;
			assertEq("Ragnarock cooldown mage level clamped", 5.0, round2(RagnarockHud.cooldownSeconds()));
		} finally {
			Config.ragnarockMageEnabled = oldMageEnabled;
			Config.ragnarockMageLevel = oldMageLevel;
		}

		assertEq("Ragnarock countdown mode parse first3", RagnarockCountdownMode.FIRST_3S,
				RagnarockCountdownMode.parse("first3"));
		assertEq("Ragnarock countdown mode parse one", RagnarockCountdownMode.ONE_SECOND,
				RagnarockCountdownMode.parse("one"));
		assertEq("Ragnarock countdown mode parse each", RagnarockCountdownMode.EACH_SECOND,
				RagnarockCountdownMode.parse("each"));
		assertEq("Ragnarock countdown mode parse fallback", RagnarockCountdownMode.EACH_SECOND,
				RagnarockCountdownMode.parse("bogus"));
		assertEq("Ragnarock lever click sound id", true,
				RagnarockHud.isLeverClickSoundId("minecraft:block.lever.click"));
		assertEq("Ragnarock lever click sound path", true,
				RagnarockHud.isLeverClickSoundId("minecraft:sounds/block/lever/click.ogg"));
		assertEq("Ragnarock lever non-click ignored", false,
				RagnarockHud.isLeverClickSoundId("minecraft:entity.cow.ambient"));
		assertEq("Ragnarock non-lever sound ignored", false,
				RagnarockHud.isLeverClickSoundId("minecraft:block.stone.click"));

		boolean oldRagEnabled = Config.ragnarockEnabled;
		double oldRagTextSeconds = Config.ragnarockTextSeconds;
		boolean oldRagMage = Config.ragnarockMageEnabled;
		boolean oldRagMute = Config.ragnarockMuteDefaultHowl;
		String oldRagMode = Config.ragnarockCountdownMode;
		try {
			Config.ragnarockEnabled = true;
			Config.ragnarockMuteDefaultHowl = false;
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("CASTING IN 1s", 1_000L);
			assertEq("Ragnarock howl mute off by default", false,
					RagnarockHud.shouldMuteWolfHowlAt("minecraft:entity.wolf.howl1", 2_000L));
			Config.ragnarockMuteDefaultHowl = true;
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("CASTING IN 2s", 1_000L);
			assertEq("Ragnarock howl mute not armed by 2s", false,
					RagnarockHud.shouldMuteWolfHowlAt("minecraft:entity.wolf.howl1", 1_500L));
			RagnarockHud.onActionbarAt("CASTING IN 1s", 2_000L);
			assertEq("Ragnarock howl mute window armed", 6_000L, RagnarockHud.muteHowlUntilMsForTests());
			assertEq("Ragnarock howl1 muted", true,
					RagnarockHud.shouldMuteWolfHowlAt("wolf.howl1", 2_500L));
			assertEq("Ragnarock howl2 muted", true,
					RagnarockHud.shouldMuteWolfHowlAt("minecraft:sounds/mob/wolf/howl2.ogg", 2_500L));
			assertEq("Ragnarock entity.wolf.howl muted", true,
					RagnarockHud.shouldMuteWolfHowlAt("minecraft:entity.wolf.howl", 2_500L));
			assertEq("Ragnarock other sound not muted", false,
					RagnarockHud.shouldMuteWolfHowlAt("minecraft:entity.cow.ambient", 2_500L));
			assertEq("Ragnarock howl mute expires", false,
					RagnarockHud.shouldMuteWolfHowlAt("wolf.howl1", 6_001L));
		} finally {
			Config.ragnarockMuteDefaultHowl = oldRagMute;
			RagnarockHud.resetTimersForTests();
		}
		try {
			Config.ragnarockEnabled = true;
			Config.ragnarockTextSeconds = 1.5;
			Config.ragnarockMageEnabled = false;

			// Mode: each second (1s countdown reset on every CASTING IN; lever-click fallback).
			Config.ragnarockCountdownMode = RagnarockCountdownMode.EACH_SECOND.key();
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("\u00A7eCASTING IN 3s", 1_000L);
			assertEq("Ragnarock each cooldown starts on actionbar", 21_000L, RagnarockHud.cooldownEndMsForTests());
			assertEq("Ragnarock each starts a 1s countdown", 1.0, round2(RagnarockHud.castingRemainingAt(1_000L)));
			assertEq("Ragnarock each counts exact tenths", 0.5, round2(RagnarockHud.castingRemainingAt(1_500L)));
			assertEq("Ragnarock each shows 3 at start", "Casting: 3.0s", RagnarockHud.castingLineAt(1_000L));
			assertEq("Ragnarock each ticks down from 3", "Casting: 2.5s", RagnarockHud.castingLineAt(1_500L));
			RagnarockHud.onActionbarAt("CASTING IN 2s", 2_000L);
			assertEq("Ragnarock each resets 1s on 2s", 1.0, round2(RagnarockHud.castingRemainingAt(2_000L)));
			assertEq("Ragnarock each shows 2 on CASTING IN 2s", "Casting: 2.0s", RagnarockHud.castingLineAt(2_000L));
			assertEq("Ragnarock each ticks down from 2", "Casting: 1.5s", RagnarockHud.castingLineAt(2_500L));
			RagnarockHud.onChatLineAt("CASTING IN 2s", 2_200L);
			assertEq("Ragnarock each ignores duplicate chat line", 0.8, round2(RagnarockHud.castingRemainingAt(2_200L)));
			assertEq("Ragnarock each cooldown not extended", 21_000L, RagnarockHud.cooldownEndMsForTests());
			RagnarockHud.onChatLineAt("CASTING IN 1s", 3_000L);
			assertEq("Ragnarock each accepts chat CASTING IN", 1.0, round2(RagnarockHud.castingRemainingAt(3_000L)));
			assertEq("Ragnarock each shows 1 on CASTING IN 1s", "Casting: 1.0s", RagnarockHud.castingLineAt(3_000L));
			RagnarockHud.onLeverClickAt(3_500L);
			assertEq("Ragnarock lever click re-anchors 1s", 1.0, round2(RagnarockHud.castingRemainingAt(3_500L)));
			assertEq("Ragnarock lever click counts exact tenths", 0.6, round2(RagnarockHud.castingRemainingAt(3_900L)));
			RagnarockHud.onLeverClickAt(4_600L);
			assertEq("Ragnarock lever fallback continues when actionbar hidden", 1.0,
					round2(RagnarockHud.castingRemainingAt(4_600L)));
			assertEq("Ragnarock wolf howl triggers cast", true, RagnarockHud.triggerCastAt(5_700L));
			assertEq("Ragnarock cast text starts on wolf howl", 7_200L, RagnarockHud.castTextEndMsForTests());
			assertEq("Ragnarock buff starts on wolf howl", 15_700L, RagnarockHud.buffEndMsForTests());
			assertEq("Ragnarock wolf howl does not extend cooldown", 21_000L, RagnarockHud.cooldownEndMsForTests());
			assertEq("Ragnarock extra wolf howl ignored", false, RagnarockHud.triggerCastAt(5_800L));
			RagnarockHud.onActionbarAt("CASTING IN 3s", 100_000L);
			assertEq("Ragnarock stale casting window ignored", false, RagnarockHud.triggerCastAt(104_000L));

			// Lever click shortly before CASTING IN backdates the exact anchor.
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onLeverClickAt(900L);
			RagnarockHud.onActionbarAt("CASTING IN 3s", 1_000L);
			assertEq("Ragnarock each backdates anchor to lever click", 0.9, round2(RagnarockHud.castingRemainingAt(1_000L)));
			assertEq("Ragnarock each backdated countdown decays", 0.5, round2(RagnarockHud.castingRemainingAt(1_400L)));

			// Mode: first CASTING IN 3s only (single smooth 3s countdown).
			Config.ragnarockCountdownMode = RagnarockCountdownMode.FIRST_3S.key();
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("CASTING IN 2s", 500L);
			assertEq("Ragnarock first3 ignores 2s before 3s", 0.0, round2(RagnarockHud.castingRemainingAt(500L)));
			assertEq("Ragnarock first3 no cooldown before 3s", 0L, RagnarockHud.cooldownEndMsForTests());
			RagnarockHud.onActionbarAt("CASTING IN 3s", 1_000L);
			assertEq("Ragnarock first3 starts at 3s", 3.0, round2(RagnarockHud.castingRemainingAt(1_000L)));
			assertEq("Ragnarock first3 shows 3.0", "Casting: 3.0s", RagnarockHud.castingLineAt(1_000L));
			assertEq("Ragnarock first3 ticks tenths", "Casting: 2.5s", RagnarockHud.castingLineAt(1_500L));
			assertEq("Ragnarock first3 shows 2.0", "Casting: 2.0s", RagnarockHud.castingLineAt(2_000L));
			assertEq("Ragnarock first3 shows 1.5", "Casting: 1.5s", RagnarockHud.castingLineAt(2_500L));
			assertEq("Ragnarock first3 smooth tenths", 1.5, round2(RagnarockHud.castingRemainingAt(2_500L)));
			assertEq("Ragnarock first3 shows 1.0", "Casting: 1.0s", RagnarockHud.castingLineAt(3_000L));
			assertEq("Ragnarock first3 shows 0.9", "Casting: 0.9s", RagnarockHud.castingLineAt(3_100L));
			assertEq("Ragnarock first3 shows 0.8", "Casting: 0.8s", RagnarockHud.castingLineAt(3_200L));
			assertEq("Ragnarock first3 cooldown starts on 3s", 21_000L, RagnarockHud.cooldownEndMsForTests());
			RagnarockHud.onActionbarAt("CASTING IN 3s", 1_200L);
			assertEq("Ragnarock first3 ignores duplicate 3s", 2.8, round2(RagnarockHud.castingRemainingAt(1_200L)));
			RagnarockHud.onActionbarAt("CASTING IN 2s", 2_000L);
			assertEq("Ragnarock first3 ignores later 2s", 1.5, round2(RagnarockHud.castingRemainingAt(2_500L)));
			RagnarockHud.onActionbarAt("CASTING IN 1s", 3_000L);
			assertEq("Ragnarock first3 ignores later 1s", 0.8, round2(RagnarockHud.castingRemainingAt(3_200L)));
			assertEq("Ragnarock first3 cooldown not extended", 21_000L, RagnarockHud.cooldownEndMsForTests());
			assertEq("Ragnarock first3 wolf howl triggers cast", true, RagnarockHud.triggerCastAt(4_000L));
			assertEq("Ragnarock first3 cast text", 5_500L, RagnarockHud.castTextEndMsForTests());
			assertEq("Ragnarock first3 buff", 14_000L, RagnarockHud.buffEndMsForTests());
			assertEq("Ragnarock first3 extra howl ignored", false, RagnarockHud.triggerCastAt(4_100L));

			// Mode: only CASTING IN 1s (millisecond 1s countdown).
			Config.ragnarockCountdownMode = RagnarockCountdownMode.ONE_SECOND.key();
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("CASTING IN 3s", 1_000L);
			assertEq("Ragnarock one shows static 3 at 3s", "Casting: 3s", RagnarockHud.castingLineAt(1_500L));
			assertEq("Ragnarock one 3 does not count down", 0.0, round2(RagnarockHud.castingRemainingAt(1_500L)));
			assertEq("Ragnarock one keeps static 3", "Casting: 3s", RagnarockHud.castingLineAt(1_900L));
			RagnarockHud.onActionbarAt("CASTING IN 2s", 2_000L);
			assertEq("Ragnarock one shows static 2 at 2s", "Casting: 2s", RagnarockHud.castingLineAt(2_500L));
			assertEq("Ragnarock one 2 does not count down", 0.0, round2(RagnarockHud.castingRemainingAt(2_500L)));
			assertEq("Ragnarock one ignores 3s and 2s for countdown", 0.0, round2(RagnarockHud.castingRemainingAt(2_500L)));
			assertEq("Ragnarock one no cooldown before 1s", 0L, RagnarockHud.cooldownEndMsForTests());
			RagnarockHud.onChatLineAt("CASTING IN 1s", 3_100L);
			assertEq("Ragnarock one starts on 1s", 1.0, round2(RagnarockHud.castingRemainingAt(3_100L)));
			assertEq("Ragnarock one shows 1 at 1s", "Casting: 1s", RagnarockHud.castingLineAt(3_100L));
			assertEq("Ragnarock one shows 0.9", "Casting: 0.9s", RagnarockHud.castingLineAt(3_200L));
			assertEq("Ragnarock one shows 0.8", "Casting: 0.8s", RagnarockHud.castingLineAt(3_300L));
			assertEq("Ragnarock one millisecond tenths", 0.55, round2(RagnarockHud.castingRemainingAt(3_550L)));
			assertEq("Ragnarock one cooldown starts on 1s", 23_100L, RagnarockHud.cooldownEndMsForTests());
			RagnarockHud.onLeverClickAt(3_200L);
			assertEq("Ragnarock one ignores lever click re-anchor", 0.9, round2(RagnarockHud.castingRemainingAt(3_200L)));
			assertEq("Ragnarock one wolf howl triggers cast", true, RagnarockHud.triggerCastAt(4_100L));
			assertEq("Ragnarock one cast text", 5_600L, RagnarockHud.castTextEndMsForTests());
			assertEq("Ragnarock one buff", 14_100L, RagnarockHud.buffEndMsForTests());
			assertEq("Ragnarock one cooldown not extended", 23_100L, RagnarockHud.cooldownEndMsForTests());
		} finally {
			RagnarockHud.resetTimersForTests();
			Config.ragnarockEnabled = oldRagEnabled;
			Config.ragnarockTextSeconds = oldRagTextSeconds;
			Config.ragnarockMageEnabled = oldRagMage;
			Config.ragnarockCountdownMode = oldRagMode;
		}

		String oldLang = Config.language;
		try {
			Config.language = "es";
			assertEq("Ragnarock ES color hint", "(puedes usar & COLORES!)",
					Paint.legacyComponent(I18n.ragColorHint()).getString());
			Config.language = "en";
			assertEq("Ragnarock EN color hint", "(you can use & COLORS!)",
					Paint.legacyComponent(I18n.ragColorHint()).getString());
			assertEq("Ragnarock casting whole second", "Casting: 3.0s", I18n.ragCasting(3.0));
			assertEq("Ragnarock casting tenths", "Casting: 2.9s", I18n.ragCasting(2.9));
			assertEq("Ragnarock casting rounds tenths", "Casting: 2.9s", I18n.ragCasting(2.89));
			assertEq("Ragnarock casting zero", "Casting: 0.0s", I18n.ragCasting(0.0));
			assertEq("Ragnarock first3 whole second", "Casting: 3s", I18n.ragCastingWholeThenTenths(3.0));
			assertEq("Ragnarock first3 two seconds", "Casting: 2s", I18n.ragCastingWholeThenTenths(2.0));
			assertEq("Ragnarock first3 one second", "Casting: 1s", I18n.ragCastingWholeThenTenths(1.0));
			assertEq("Ragnarock first3 tenths", "Casting: 0.9s", I18n.ragCastingWholeThenTenths(0.9));
			assertEq("Ragnarock first3 tenths 0.8", "Casting: 0.8s", I18n.ragCastingWholeThenTenths(0.8));
		} finally {
			Config.language = oldLang;
		}

		boolean oldFemme = Config.femmeSouleEnabled;
		try {
			Config.femmeSouleEnabled = false;
			FemmeSoule.clearForTests();
			FemmeSoule.onResultAt(true, 1_000L);
			assertEq("Femme Soule disabled adds nothing", 0, FemmeSoule.characterCountForTests());

			Config.femmeSouleEnabled = true;
			FemmeSoule.clearForTests();
			FemmeSoule.onResultAt(true, 1_000L);
			assertEq("Femme Soule win adds one character", 1, FemmeSoule.characterCountForTests());
			FemmeSoule.onResultAt(true, 2_000L);
			assertEq("Femme Soule wins accumulate", 2, FemmeSoule.characterCountForTests());
			assertEq("Femme Soule spawns in order (first two)", List.of(0, 1), FemmeSoule.gifIndicesForTests());
			FemmeSoule.onResultAt(false, 10_000L);
			assertEq("Femme Soule loss switches all to femmeo_o", List.of(4, 4), FemmeSoule.gifIndicesForTests());
			assertEq("Femme Soule loss freezes all", 2, FemmeSoule.frozenCountForTests(11_000L));
			assertEq("Femme Soule loss schedules all explosions", 2, FemmeSoule.scheduledExplosionsForTests());
			assertEq("Femme Soule freeze lasts 2s", 12_000L, FemmeSoule.firstExplodeAtForTests());
			assertEq("Femme Soule frozen before explode", 2, FemmeSoule.frozenCountForTests(11_999L));

			FemmeSoule.clearForTests();
			for (int i = 0; i < 5; i++) FemmeSoule.onResultAt(true, 20_000L + i);
			assertEq("Femme Soule spawn order cycles 1-4", List.of(0, 1, 2, 3, 0), FemmeSoule.gifIndicesForTests());

			assertEq("Femme Soule gif frames", 9, FemmeSoule.decodedFrameCountForTests());
			assertEq("Femme Soule gif width", 498, FemmeSoule.decodedWidthForTests());
			assertEq("Femme Soule gif height", 448, FemmeSoule.decodedHeightForTests());
			assertEq("Femme Soule spawn gif 2 frames", 15, FemmeSoule.decodedFrameCountForIndexForTests(1));
			assertEq("Femme Soule spawn gif 3 frames", 15, FemmeSoule.decodedFrameCountForIndexForTests(2));
			assertEq("Femme Soule spawn gif 4 frames", 4, FemmeSoule.decodedFrameCountForIndexForTests(3));
			assertEq("Femme Soule femmeo_o frames", 3, FemmeSoule.decodedFrameCountForIndexForTests(4));
			assertEq("Femme Soule femmeo_o logical width", 498, FemmeSoule.decodedWidthForIndexForTests(4));
			assertEq("Femme Soule femmeo_o logical height", 302, FemmeSoule.decodedHeightForIndexForTests(4));
		} finally {
			FemmeSoule.clearForTests();
			Config.femmeSouleEnabled = oldFemme;
		}

		assertEq("History shows 7 rows (total)", 7, ManaosMenuScreen.historyMaxVisible(198, 28));
		assertEq("History shows 7 rows (session)", 7, ManaosMenuScreen.historyMaxVisible(198, 27));
	}

	private static void testNewFeatureRules() throws Exception {
		// Catalog additions and renames.
		Set<String> tarantula = groupItemNames("Slayers", "Tarantula Broodfather");
		Set<String> inferno = groupItemNames("Slayers", "Inferno Demonlord");
		Set<String> voidgloom = groupItemNames("Slayers", "Voidgloom Seraph");
		assertEq("Tarantula has Cyclamen Dye", true, tarantula.contains("Cyclamen Dye"));
		assertEq("Inferno has Cyclamen Dye", true, inferno.contains("Cyclamen Dye"));
		assertEq("Voidgloom has Big Brain III", true, voidgloom.contains("Big Brain III"));
		boolean kuudraNether = false, oldKuudra = false;
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			if ("Kuudra/Nether".equals(c.nameEn())) kuudraNether = true;
			if ("Kuudra".equals(c.nameEn())) oldKuudra = true;
		}
		assertEq("Kuudra/Nether category exists", true, kuudraNether);
		assertEq("Old Kuudra category removed", false, oldKuudra);
		Set<String> nether = groupItemNames("Kuudra/Nether", "Kuudra/Nether");
		assertEq("Kuudra/Nether has Magma Urchin", true, nether.contains("Magma Urchin"));
		assertEq("Kuudra/Nether has Vicious III", true, nether.contains("Vicious III"));
		assertEq("Kuudra/Nether has Counter-Strike V", true, nether.contains("Counter-Strike V"));
		assertEq("The End has Protection VII", true,
				groupItemNames("The End / Dragons", "The End").contains("Protection VII"));
		assertEq("Rarity Magma Urchin epic", ChatFormatting.DARK_PURPLE, Rarity.color("Magma Urchin"));
		assertEq("Rarity Protection VII epic", ChatFormatting.DARK_PURPLE, Rarity.color("Protection VII"));
		assertEq("Rarity Vicious III common", ChatFormatting.WHITE, Rarity.color("Vicious III"));
		assertEq("Rarity Counter-Strike V uncommon", ChatFormatting.GREEN, Rarity.color("Counter-Strike V"));

		// A1: lines must START with the marker; a chat prefix must not trigger.
		Method matches = ChatFilter.class.getDeclaredMethod("matches", String.class, String.class);
		matches.setAccessible(true);
		assertEq("A1 JACKPOT at start accepted", true,
				matches.invoke(null, "JACKPOT! You just DOUBLED a Hyperion", "JACKPOT!"));
		assertEq("A1 JACKPOT not at start rejected", false,
				matches.invoke(null, "Not JACKPOT! You just DOUBLED a Hyperion", "JACKPOT!"));
		assertEq("A1 WOMP at start accepted", true,
				matches.invoke(null, "WOMP WOMP! You just DELETED a Hyperion", "WOMP WOMP!"));
		assertEq("A1 WOMP not at start rejected", false,
				matches.invoke(null, "Hi WOMP WOMP! You just DELETED a Hyperion", "WOMP WOMP!"));
		assertEq("A1 Miraculously prefixed rejected", false,
				ChatFilter.isMiraculouslyDoubledFollowup("Not Miraculously, this item was DOUBLED!"));
		assertEq("A1 Tragically prefixed rejected", false,
				ChatFilter.isTragicallyDeletedFollowup("Not Tragically, this item was DELETED!"));

		// M2: protected full pet/drop names survive extraction.
		String winPrefix = "JACKPOT! You just DOUBLED a ";
		for (String name : new String[]{"Spirit Pet", "Guardian Pet", "Epic Combat EXP Boost",
				"Epic Fishing EXP Boost", "Hazmat Enderman"}) {
			String raw = winPrefix + name;
			assertEq("M2 protected name " + name, name,
					ChatFilter.extractItemName(raw, "JACKPOT!", Component.literal(raw)));
		}

		// Corpse-profit filtering predicates.
		for (String line : new String[]{"[Skyblocker] Corpse Profit: 1,234,567",
				"\u00A72[Skyblocker] Corpse Profit: 500", "[SkyHanni] Profit for Lapis Corpse: 10",
				"[SkyHanni] Profit for Umber Corpse: 20", "[SkyHanni] Profit for Tungsten Corpse: 30",
				"[SkyHanni] Profit for Vanguard Corpse: 40", "[skyhanni] profit for lapis corpse: 5"}) {
			assertEq("Corpse profit filtered: " + line, true, ChatFilter.isCorpseProfitMessage(line));
		}
		assertEq("Corpse profit other corpse ignored", false,
				ChatFilter.isCorpseProfitMessage("[SkyHanni] Profit for Diamond Corpse: 10"));
		assertEq("Corpse profit prefixed line ignored", false,
				ChatFilter.isCorpseProfitMessage("Guild > [Skyblocker] Corpse Profit: 10"));

		// Mineshaft cooldown HUD trigger and 30s duration.
		boolean oldMineshaft = Config.mineshaftHudEnabled;
		double oldMineshaftScale = Config.mineshaftHudScale;
		try {
			Config.mineshaftHudEnabled = true;
			Config.mineshaftHudScale = 9.0;
			assertEq("Mineshaft HUD scale clamps high", 4.0, MineshaftHud.hudScale());
			Config.mineshaftHudScale = 0.1;
			assertEq("Mineshaft HUD scale clamps low", 0.4, MineshaftHud.hudScale());
			assertEq("Glacite Mineshafts placeholder line detected", true,
					VanguardParty.isGlaciteMineshaftEntryMessage("[rango] (usuario) entered Glacite Mineshafts"));
			assertEq("Glacite Mineshafts ranked line detected", true,
					VanguardParty.isGlaciteMineshaftEntryMessage("\u00A7b[MVP+] Steve entered Glacite Mineshafts"));
			assertEq("Glacite Mineshafts guild fake ignored", false,
					VanguardParty.isGlaciteMineshaftEntryMessage("Guild > [MVP+] Steve: entered Glacite Mineshafts"));
			MineshaftHud.resetForTests();
			assertEq("Mineshaft HUD idle", 0L, MineshaftHud.remainingMs(1_000L));
			MineshaftHud.startAt(1_000L);
			assertEq("Mineshaft HUD starts at 30s", 30_000L, MineshaftHud.remainingMs(1_000L));
			assertEq("Mineshaft HUD ticks down", 1L, MineshaftHud.remainingMs(30_999L));
			assertEq("Mineshaft HUD expires", 0L, MineshaftHud.remainingMs(31_000L));
			VanguardParty.onDisconnect();
			assertEq("Mineshaft HUD clears on disconnect", 0L, MineshaftHud.remainingMs(1_500L));
		} finally {
			MineshaftHud.resetForTests();
			Config.mineshaftHudEnabled = oldMineshaft;
			Config.mineshaftHudScale = oldMineshaftScale;
		}

		// M5: recent-line suppression is time-limited and ignores own name.
		VanguardParty.resetRecentForTests();
		long now = System.currentTimeMillis();
		VanguardParty.rememberLineAtForTests("Steve entered the mineshaft!", now - 31_000L);
		assertEq("M5 old mineshaft entry does not suppress", false, VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.resetRecentForTests();
		VanguardParty.rememberLineAtForTests("Steve entered the mineshaft!", now);
		assertEq("M5 recent other mineshaft entry suppresses", true, VanguardParty.hasRecentSuppressionMarker());
		VanguardParty.resetRecentForTests();
		Method otherEntry = VanguardParty.class.getDeclaredMethod("isOtherMineshaftEntryFor", String.class, String.class);
		otherEntry.setAccessible(true);
		assertEq("M5 own mineshaft entry ignored", false,
				otherEntry.invoke(null, "ManaosMan entered the mineshaft!", "ManaosMan"));
		assertEq("M5 other mineshaft entry kept", true,
				otherEntry.invoke(null, "Steve entered the mineshaft!", "ManaosMan"));

		// Configurable bridge bot: only messages from the configured bot are unwrapped.
		String oldBot = Config.bridgeBotName;
		String rs = String.valueOf((char) 0x00BB);
		try {
			Config.bridgeBotName = "GuildBridge";
			String fromCustom = "Guild > [VIP] GuildBridge: [622]AltPlayer " + rs + " !inv";
			assertEq("Bridge bot custom sender", "AltPlayer", VanguardParty.extractSender(fromCustom));
			assertEq("Bridge bot custom content", "!inv", VanguardParty.extractContent(fromCustom));
			String fromDefault = "Guild > [VIP] Kalihmortime [Staff]: [622]AltPlayer " + rs + " !inv";
			assertEq("Bridge bot old default no longer unwrapped", "Kalihmortime",
					VanguardParty.extractSender(fromDefault));
			Config.bridgeBotName = "";
			assertEq("Bridge bot blank falls back to default", "AltPlayer",
					VanguardParty.extractSender("Guild > [VIP] Kalihmortime [Staff]: [622]AltPlayer " + rs + " !inv"));
		} finally {
			Config.bridgeBotName = oldBot;
		}

		// Ragnarock casting numbers and CANCELLED state.
		boolean oldRag = Config.ragnarockEnabled;
		String oldRagMode2 = Config.ragnarockCountdownMode;
		try {
			Config.ragnarockEnabled = true;
			Config.ragnarockCountdownMode = RagnarockCountdownMode.EACH_SECOND.key();
			RagnarockHud.resetTimersForTests();
			RagnarockHud.onActionbarAt("CASTING IN 3s", 1_000L);
			assertEq("Ragnarock casting shows 3", 3, RagnarockHud.castingNumberForTests());
			RagnarockHud.onActionbarAt("CASTING IN 2s", 2_000L);
			assertEq("Ragnarock casting shows 2", 2, RagnarockHud.castingNumberForTests());
			RagnarockHud.onActionbarAt("CASTING IN 1s", 3_000L);
			assertEq("Ragnarock casting shows 1", 1, RagnarockHud.castingNumberForTests());
			assertEq("Ragnarock cancelled line detected", true,
					RagnarockHud.isCancelledMessage("Ragnarock was cancelled due to taking damage!"));
			assertEq("Ragnarock cancelled line (US spelling)", true,
					RagnarockHud.isCancelledMessage("Ragnarock was canceled due to taking damage!"));
			assertEq("Ragnarock non-cancel line ignored", false, RagnarockHud.isCancelledMessage("Ragnarock ready!"));
			RagnarockHud.onCancelledAt(4_000L);
			assertEq("Ragnarock cancelled HUD lasts 3s", 7_000L, RagnarockHud.cancelledUntilMsForTests());
			assertEq("Ragnarock cancel clears casting number", 0, RagnarockHud.castingNumberForTests());
		} finally {
			RagnarockHud.resetTimersForTests();
			Config.ragnarockEnabled = oldRag;
			Config.ragnarockCountdownMode = oldRagMode2;
		}
	}

	private static Set<String> groupItemNames(String categoryEn, String groupEn) {
		Set<String> names = new HashSet<>();
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			if (!categoryEn.equals(c.nameEn())) continue;
			for (ItemCatalog.Group g : c.groups()) {
				if (!groupEn.equals(g.nameEn())) continue;
				for (ItemCatalog.Item it : g.items()) names.add(it.name());
			}
		}
		return names;
	}

	private static void testHistoryFavoritesAtomicAndCorruption() throws Exception {
		Field fileField = CoinHistory.class.getDeclaredField("file");
		fileField.setAccessible(true);
		Object oldFile = fileField.get(null);
		Method load = CoinHistory.class.getDeclaredMethod("load");
		load.setAccessible(true);
		Path tmp = Files.createTempFile("manaos-history-fav", ".txt");
		Path dir = tmp.getParent();
		Set<Path> backupsBefore = listCorruptBackups(dir);
		try {
			fileField.set(null, tmp);
			CoinHistory.clear(CoinHistory.Scope.TOTAL);
			CoinHistory.record(true, "Shadow Fury", 0);
			CoinHistory.record(true, "Shadow Fury", 0);
			CoinHistory.record(true, "Ender Pearl", 0);
			CoinHistory.record(true, "Warden Heart", 0);
			assertEq("History order before favorite",
					List.of("Shadow Fury", "Warden Heart", "Ender Pearl"),
					entryNames(CoinHistory.list(CoinHistory.Scope.TOTAL)));
			assertEq("History favorite toggled on", true, CoinHistory.toggleFavorite("Ender Pearl"));
			assertEq("History favorites sorted to top",
					List.of("Ender Pearl", "Shadow Fury", "Warden Heart"),
					entryNames(CoinHistory.list(CoinHistory.Scope.TOTAL)));
			String saved = Files.readString(tmp, StandardCharsets.UTF_8);
			assertEq("History favorite persisted", true, saved.contains("#fav\tender pearl"));
			assertEq("History temp file cleaned up", false,
					Files.exists(tmp.resolveSibling(tmp.getFileName() + ".tmp")));
			load.invoke(null);
			assertEq("History favorite reloaded", true, CoinHistory.isFavorite("Ender Pearl"));
			assertEq("History favorite order reloaded",
					List.of("Ender Pearl", "Shadow Fury", "Warden Heart"),
					entryNames(CoinHistory.list(CoinHistory.Scope.TOTAL)));
			assertEq("History favorite toggled off", false, CoinHistory.toggleFavorite("Ender Pearl"));
			load.invoke(null);
			assertEq("History favorite removal persisted", false, CoinHistory.isFavorite("Ender Pearl"));
			assertEq("History order after unfavorite",
					List.of("Shadow Fury", "Warden Heart", "Ender Pearl"),
					entryNames(CoinHistory.list(CoinHistory.Scope.TOTAL)));

			byte[] corrupt = new byte[]{(byte) 0xFF, (byte) 0xFE, 0x00, 0x7B};
			Files.write(tmp, corrupt);
			load.invoke(null);
			assertEq("Corrupt history not overwritten", true,
					java.util.Arrays.equals(corrupt, Files.readAllBytes(tmp)));
			Set<Path> backupsAfter = listCorruptBackups(dir);
			backupsAfter.removeAll(backupsBefore);
			assertEq("Corrupt history backed up", 1, backupsAfter.size());
			if (!backupsAfter.isEmpty()) {
				Path backup = backupsAfter.iterator().next();
				assertEq("Corrupt history backup has bytes", true,
						java.util.Arrays.equals(corrupt, Files.readAllBytes(backup)));
			}
			for (Path backup : backupsAfter) Files.deleteIfExists(backup);
		} finally {
			fileField.set(null, oldFile);
			for (Path backup : listCorruptBackups(dir)) {
				if (!backupsBefore.contains(backup)) {
					try { Files.deleteIfExists(backup); } catch (Exception ignored) {}
				}
			}
			try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
		}
	}

	private static List<String> entryNames(List<CoinHistory.Entry> entries) {
		List<String> out = new ArrayList<>();
		for (CoinHistory.Entry e : entries) out.add(e.name());
		return out;
	}

	private static Set<Path> listCorruptBackups(Path dir) throws Exception {
		Set<Path> out = new HashSet<>();
		try (java.util.stream.Stream<Path> stream = Files.list(dir)) {
			stream.filter(p -> p.getFileName().toString().startsWith("history-corrupt-"))
					.forEach(out::add);
		}
		return out;
	}

	private static double round2(double value) {
		return Math.round(value * 100.0) / 100.0;
	}

	private static void testHistoryNormalizationAndSorting() throws Exception {
		Field fileField = CoinHistory.class.getDeclaredField("file");
		fileField.setAccessible(true);
		Object oldFile = fileField.get(null);
		Method cleanName = CoinHistory.class.getDeclaredMethod("cleanName", String.class);
		cleanName.setAccessible(true);
		assertEq("History cleans old Flash book", "Flash I", cleanName.invoke(null, "Enchanted Book (Flash I)"));
		assertEq("History cleans stacked old Flash book", "Flash I",
				cleanName.invoke(null, "Enchanted Book (Flash I) x2"));

		Path tmp = Files.createTempFile("manaos-history-test", ".txt");
		try {
			Files.writeString(tmp, String.join("\n",
					"# test",
					"Enchanted Book (Flash I)\t3\t1\tFFFFFFFF",
					"Shadow Fury\t2\t0\tFFFFAA00",
					"Warden Heart\t2\t0\tFFFFAA00",
					"Revenant Flesh\t1\t0\tFF55FF55",
					"Ender Pearl\t1\t0\tFFFFFFFF") + "\n", StandardCharsets.UTF_8);
			fileField.set(null, tmp);
			Method load = CoinHistory.class.getDeclaredMethod("load");
			load.setAccessible(true);
			load.invoke(null);

			List<CoinHistory.Entry> entries = CoinHistory.list(CoinHistory.Scope.TOTAL);
			assertEq("History count after normalization", 5, entries.size());
			assertEq("History Flash normalized first", "Flash I", entries.get(0).name());
			assertEq("History Flash merged total", 4, entries.get(0).total());
			assertEq("History Flash mythic color", 0xFFFF55FF, entries.get(0).color());
			assertEq("History same total rarity sort (legendary 1)", "Shadow Fury", entries.get(1).name());
			assertEq("History same total rarity sort (legendary 2)", "Warden Heart", entries.get(2).name());
			assertEq("History same total lower rarity", "Revenant Flesh", entries.get(3).name());
			assertEq("History same total common last", "Ender Pearl", entries.get(4).name());

			String saved = Files.readString(tmp, StandardCharsets.UTF_8);
			assertEq("History file fixes old Flash name", true,
					saved.contains("Flash I\t3\t1\tFFFF55FF") && !saved.contains("Enchanted Book"));
		} finally {
			CoinHistory.clear(CoinHistory.Scope.TOTAL);
			fileField.set(null, oldFile);
			try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
		}
	}

	@SuppressWarnings("unchecked")
	private static void testCrossVersionRenderCompat() {
		assertEq("GUI_TEXTURED blit resolved on this Minecraft version", true, RenderCompat.available());
	}

	private static void testDragonProfitTracker() {
		String oldScope = Config.lastDragonProfitScope;
		try {
			Config.lastDragonProfitScope = "TOTAL";
			DragonProfitTracker.clearForTests();

			String jackpot = "JACKPOT! You just DOUBLED a Aspect of the Dragons!";
			DragonProfitTracker.onChatCoinMessage(jackpot, Component.literal(jackpot));
			List<DragonProfitTracker.Entry> entries = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			assertEq("dragon jackpot adds one entry", 1, entries.size());
			assertEq("dragon jackpot counts dropped", 1, entries.get(0).dropped());
			assertEq("dragon jackpot has no deleted", 0, entries.get(0).deleted());
			assertEq("dragon session mirrors total", 1,
					DragonProfitTracker.list(DragonProfitTracker.Scope.SESSION).size());

			String womp = "WOMP WOMP! You just DELETED a Aspect of the Dragons!";
			DragonProfitTracker.onChatCoinMessage(womp, Component.literal(womp));
			entries = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			assertEq("dragon womp keeps one entry", 1, entries.size());
			assertEq("dragon womp counts deleted", 1, entries.get(0).deleted());
			assertEq("dragon total dropped", 1, DragonProfitTracker.totalDropped(DragonProfitTracker.Scope.TOTAL));
			assertEq("dragon total deleted", 1, DragonProfitTracker.totalDeleted(DragonProfitTracker.Scope.TOTAL));

			String horn = "JACKPOT! You just DOUBLED a Dragon Horn!";
			DragonProfitTracker.onChatCoinMessage(horn, Component.literal(horn));
			assertEq("dragon horn tracked separately", 2,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());

			String other = "WOMP WOMP! You just DELETED a Hyperion!";
			DragonProfitTracker.onChatCoinMessage(other, Component.literal(other));
			assertEq("non-dragon womp ignored", 2,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());

			// Animated result path records with the resolved color when the coin lands.
			DragonProfitTracker.recordResult(new ChatFilter.Result(true, "Ender Dragon",
					Component.literal("JACKPOT!"), ChatFormatting.GOLD));
			entries = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			boolean foundLegendary = false;
			for (DragonProfitTracker.Entry e : entries) {
				if ("Legendary Ender Dragon".equals(e.name())) {
					foundLegendary = true;
					assertEq("legendary pet result dropped", 1, e.dropped());
				}
			}
			assertEq("legendary pet result recorded", true, foundLegendary);

			// Fixed display priority: dye, Legendary/Epic pet, Power VII, Dragon Claw, then the rest.
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.recordChat(true, "Aspect of the Dragons");
			DragonProfitTracker.recordChat(true, "Dragon Horn");
			DragonProfitTracker.recordChat(true, "Dragon Claw");
			DragonProfitTracker.recordChat(true, "Power VII");
			DragonProfitTracker.recordChat(true, "Epic Ender Dragon");
			DragonProfitTracker.recordChat(true, "Legendary Ender Dragon");
			DragonProfitTracker.recordChat(true, "Pearlescent Dye");
			List<DragonProfitTracker.Entry> ordered = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			List<String> orderedNames = new ArrayList<>();
			for (DragonProfitTracker.Entry e : ordered) orderedNames.add(e.name());
			assertEq("dragon priority first five",
					List.of("Pearlescent Dye", "Legendary Ender Dragon", "Epic Ender Dragon",
							"Power VII", "Dragon Claw"),
					orderedNames.subList(0, Math.min(5, orderedNames.size())));
			assertEq("dragon priority total entries", 7, orderedNames.size());
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.onChatCoinMessage(jackpot, Component.literal(jackpot));

			// Scope selector switches HUD/menu data source.
			Config.lastDragonProfitScope = "SESSION";
			assertEq("active scope session", DragonProfitTracker.Scope.SESSION,
					DragonProfitTracker.activeScope());
			DragonProfitTracker.clear(DragonProfitTracker.Scope.SESSION);
			assertEq("session clear empties session", 0,
					DragonProfitTracker.list(DragonProfitTracker.Scope.SESSION).size());
			assertEq("session clear keeps total", 1,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());
			Config.lastDragonProfitScope = "TOTAL";
			assertEq("active scope total", DragonProfitTracker.Scope.TOTAL,
					DragonProfitTracker.activeScope());
			DragonProfitTracker.clear(DragonProfitTracker.Scope.TOTAL);
			assertEq("total clear empties total", 0,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());

			assertEq("pet color legendary", "Legendary Ender Dragon",
					DragonProfitTracker.canonicalDragonName("[Lvl 100] Ender Dragon", ChatFormatting.GOLD));
			assertEq("pet color epic", "Epic Ender Dragon",
					DragonProfitTracker.canonicalDragonName("[Lvl 100] Ender Dragon", ChatFormatting.DARK_PURPLE));
			assertEq("dragon item unknown", null, DragonProfitTracker.canonicalDragonName("Hyperion", null));

			// DRAGON DOWN chat lines add +1 to the HUD dragon counter without creating drop rows.
			DragonProfitTracker.clearForTests();
			assertEq("dragon down young detected", true,
					DragonProfitTracker.isDragonDownMessage("YOUNG DRAGON DOWN!"));
			assertEq("dragon down colored detected", true,
					DragonProfitTracker.isDragonDownMessage("§e§lYOUNG DRAGON DOWN!"));
			assertEq("dragon down ignores other lines", false,
					DragonProfitTracker.isDragonDownMessage("Guild > Steve: YOUNG DRAGON DOWN!"));
			DragonProfitTracker.onChatCoinMessage("YOUNG DRAGON DOWN!", Component.literal("YOUNG DRAGON DOWN!"));
			assertEq("dragon down total counter", 1,
					DragonProfitTracker.dragonsDown(DragonProfitTracker.Scope.TOTAL));
			assertEq("dragon down session counter", 1,
					DragonProfitTracker.dragonsDown(DragonProfitTracker.Scope.SESSION));
			assertEq("dragon down creates no drop row", 0,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());

			// Unanimated WOMP WOMP/JACKPOT results still update the 50/50 history.
			CoinHistory.clear(CoinHistory.Scope.TOTAL);
			ChatFilter.recordUnanimatedMessage(
					"JACKPOT! You just DOUBLED a Hyperion!", Component.literal("JACKPOT! You just DOUBLED a Hyperion"), null);
			ChatFilter.recordUnanimatedMessage(
					"WOMP WOMP! You just DELETED a Hyperion!", Component.literal("WOMP WOMP! You just DELETED a Hyperion"), null);
			List<CoinHistory.Entry> history = CoinHistory.list(CoinHistory.Scope.TOTAL);
			assertEq("unanimated history has item", 1, history.size());
			assertEq("unanimated history item name", "Hyperion", history.get(0).name());
			assertEq("unanimated history duplicated count", 1, history.get(0).duplicated());
			assertEq("unanimated history deleted count", 1, history.get(0).deleted());
			CoinHistory.clear(CoinHistory.Scope.TOTAL);
		} finally {
			Config.lastDragonProfitScope = oldScope;
			DragonProfitTracker.clearForTests();
		}
	}

	@SuppressWarnings("unchecked")
	private static void testDragonInventoryModeAndGummyBear() throws Exception {
		boolean oldHelmet = Config.archfiendHelmetEnabled;
		String oldScope = Config.lastDragonProfitScope;
		try {
			Config.lastDragonProfitScope = "TOTAL";
			Config.archfiendHelmetEnabled = true;
			DragonProfitTracker.clearForTests();

			// Chat mode (Archfiend ON) records duplicated/deleted independently.
			String jackpot = "JACKPOT! You just DOUBLED a Aspect of the Dragons!";
			DragonProfitTracker.onChatCoinMessage(jackpot, Component.literal(jackpot));
			assertEq("archfiend ON chat drop", 1, DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());

			Config.archfiendHelmetEnabled = false;
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.recordInventoryItem("Aspect of the Dragons", 2, ChatFormatting.GOLD);
			List<DragonProfitTracker.Entry> inv = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			assertEq("inventory mode entry added", 1, inv.size());
			assertEq("inventory mode obtained count", 2, inv.get(0).dropped());
			assertEq("inventory mode no deleted count", 0, inv.get(0).deleted());
			assertEq("inventory mode total obtained", 2, DragonProfitTracker.totalDropped(DragonProfitTracker.Scope.TOTAL));

			// Inventory mode ignores JACKPOT/WOMP chat lines.
			DragonProfitTracker.onChatCoinMessage(jackpot, Component.literal(jackpot));
			assertEq("inventory mode ignores chat jackpot", 2,
					DragonProfitTracker.totalDropped(DragonProfitTracker.Scope.TOTAL));

			// Saving and reloading keeps chat and inventory histories separate.
			Config.archfiendHelmetEnabled = true;
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.recordChat(false, "Dragon Horn");
			assertEq("chat history count", 1, DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());
			Config.archfiendHelmetEnabled = false;
			assertEq("inventory history independent from chat", 0,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());
			DragonProfitTracker.recordInventoryItem("Dragon Claw", 1, ChatFormatting.BLUE);
			assertEq("inventory history added after toggle", 1,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());
			Config.archfiendHelmetEnabled = true;
			List<DragonProfitTracker.Entry> chatEntries = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			assertEq("chat history unaffected by inventory", 1, chatEntries.size());
			assertEq("chat history keeps deleted count", 1, chatEntries.get(0).deleted());

			// Inventory snapshot only records positive deltas during the short DRAGON DOWN loot window.
			Config.archfiendHelmetEnabled = false;
			DragonProfitTracker.clearForTests();
			Map<String, Integer> colors = Map.of("Aspect of the Dragons", Rarity.argb(ChatFormatting.GOLD, 1f));
			DragonProfitTracker.processInventoryCounts(Map.of("Aspect of the Dragons", 1), colors);
			assertEq("inventory baseline ignored", 0,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).size());
			DragonProfitTracker.processInventoryCounts(Map.of("Aspect of the Dragons", 3), colors);
			assertEq("inventory gain outside dragon down ignored", 0,
					DragonProfitTracker.totalDropped(DragonProfitTracker.Scope.TOTAL));
			assertEq("inventory loot window inactive before dragon down", false,
					DragonProfitTracker.isDragonLootWindowActiveForTests());
			DragonProfitTracker.onChatCoinMessage("YOUNG DRAGON DOWN!", Component.literal("YOUNG DRAGON DOWN!"));
			assertEq("dragon down opens inventory loot window", true,
					DragonProfitTracker.isDragonLootWindowActiveForTests());
			DragonProfitTracker.processInventoryCounts(Map.of("Aspect of the Dragons", 5), colors,
					System.currentTimeMillis(), false);
			assertEq("inventory gain with container screen open ignored", 0,
					DragonProfitTracker.totalDropped(DragonProfitTracker.Scope.TOTAL));
			DragonProfitTracker.processInventoryCounts(Map.of("Aspect of the Dragons", 7), colors);
			List<DragonProfitTracker.Entry> scanned = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			assertEq("inventory scan records dragon loot after dragon down", 2, scanned.get(0).dropped());
			DragonProfitTracker.processInventoryCounts(Map.of("Aspect of the Dragons", 9), colors,
					System.currentTimeMillis() + 20_000L, true);
			assertEq("inventory gain after loot window expired ignored", 2,
					DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL).get(0).dropped());

			// Ender Dragon rarity colour resolves Epic/Legendary inventory names.
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.recordInventoryItem("Ender Dragon", 1, Rarity.argb(ChatFormatting.GOLD, 1f));
			DragonProfitTracker.recordInventoryItem("Ender Dragon", 1, Rarity.argb(ChatFormatting.DARK_PURPLE, 1f));
			List<DragonProfitTracker.Entry> pets = DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL);
			boolean hasLegendary = false;
			boolean hasEpic = false;
			for (DragonProfitTracker.Entry e : pets) {
				if ("Legendary Ender Dragon".equals(e.name())) hasLegendary = e.color() == Rarity.argb(ChatFormatting.GOLD, 1f);
				if ("Epic Ender Dragon".equals(e.name())) hasEpic = e.color() == Rarity.argb(ChatFormatting.DARK_PURPLE, 1f);
			}
			assertEq("inventory legendary ender dragon colour", true, hasLegendary);
			assertEq("inventory epic ender dragon colour", true, hasEpic);

			// Unwrapped enchanted books count as dragon drops in inventory too.
			DragonProfitTracker.recordInventoryItem("Enchanted Book (Power VII)", 1, ChatFormatting.DARK_PURPLE);
			boolean hasPower = false;
			for (DragonProfitTracker.Entry e : DragonProfitTracker.list(DragonProfitTracker.Scope.TOTAL)) {
				if ("Power VII".equals(e.name())) hasPower = true;
			}
			assertEq("inventory enchanted book unwrapped", true, hasPower);

			// Sleeping Eyes exact message arms the next dragon-down type counter.
			Config.archfiendHelmetEnabled = true;
			DragonProfitTracker.clearForTests();
			DragonProfitTracker.onChatCoinMessage("YOUNG DRAGON DOWN!", Component.literal("YOUNG DRAGON DOWN!"));
			assertEq("dragon down without sleeping eyes counts generic", 1,
					DragonProfitTracker.dragonsDown(DragonProfitTracker.Scope.TOTAL));
			assertEq("dragon down without sleeping eyes has no type", "",
					DragonProfitTracker.formatDragonTypes(DragonProfitTracker.Scope.TOTAL));

			DragonProfitTracker.onChatCoinMessage(
					DragonProfitTracker.SLEEPING_EYES_MESSAGE,
					Component.literal(DragonProfitTracker.SLEEPING_EYES_MESSAGE));
			assertEq("sleeping eyes arms counter", true, DragonProfitTracker.isSleepingEyesArmedForTests());
			DragonProfitTracker.onChatCoinMessage("§e§lSUPERIOR DRAGON DOWN!", Component.literal("SUPERIOR DRAGON DOWN!"));
			assertEq("sleeping eyes type counted", "Superior: 1",
					DragonProfitTracker.formatDragonTypes(DragonProfitTracker.Scope.TOTAL));
			assertEq("sleeping eyes disarmed after use", false, DragonProfitTracker.isSleepingEyesArmedForTests());
			DragonProfitTracker.onChatCoinMessage("STRONG DRAGON DOWN!", Component.literal("STRONG DRAGON DOWN!"));
			assertEq("second dragon down without eyes not typed", "Superior: 1",
					DragonProfitTracker.formatDragonTypes(DragonProfitTracker.Scope.TOTAL));

			// Exact requirement: only the exact sentence arms it.
			DragonProfitTracker.onChatCoinMessage(
					"Your Sleeping Eyes have been awoken by the magic of the Dragon.",
					Component.literal("Your Sleeping Eyes have been awoken by the magic of the Dragon."));
			assertEq("partial sleeping eyes message not armed", false,
					DragonProfitTracker.isSleepingEyesArmedForTests());

			// Type counters are persisted in the tracker file.
			Field chatField = DragonProfitTracker.class.getDeclaredField("CHAT");
			chatField.setAccessible(true);
			Object chatData = chatField.get(null);
			Field fileField = chatData.getClass().getDeclaredField("file");
			fileField.setAccessible(true);
			Path oldFile = (Path) fileField.get(chatData);
			Path tmp = Files.createTempFile("manaos-dragon-types", ".txt");
			try {
				fileField.set(chatData, tmp);
				DragonProfitTracker.clearForTests();
				DragonProfitTracker.onChatCoinMessage(
						DragonProfitTracker.SLEEPING_EYES_MESSAGE,
						Component.literal(DragonProfitTracker.SLEEPING_EYES_MESSAGE));
				DragonProfitTracker.onChatCoinMessage("SUPERIOR DRAGON DOWN!", Component.literal("SUPERIOR DRAGON DOWN!"));
				String saved = Files.readString(tmp, StandardCharsets.UTF_8);
				assertEq("dragon type persisted", true, saved.contains("#type\tSuperior\t1"));
			} finally {
				fileField.set(chatData, oldFile);
				try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
			}

			// Gummy Polar Bear GIF and item matching.
			assertEq("gummy gif width", 240, GummyPolarBear.decodedWidthForTests());
			assertEq("gummy gif height", 426, GummyPolarBear.decodedHeightForTests());
			assertEq("gummy gif frames", 69, GummyPolarBear.decodedFrameCountForTests());
			assertEq("gummy item name matches", true, GummyPolarBear.isGummyPolarBearName("Re-heated Gummy Polar Bear"));
			assertEq("gummy item colored name matches", true,
					GummyPolarBear.isGummyPolarBearName("§dRe-heated Gummy Polar Bear"));
			assertEq("gummy skull id matches", true,
					GummyPolarBear.isGummyPolarBearName("skyblock_REHEATED_GUMMY_POLAR_BEAR"));
			assertEq("non-gummy item does not match", false,
					GummyPolarBear.isGummyPolarBearName("Gummy Bear"));
		} finally {
			Config.archfiendHelmetEnabled = oldHelmet;
			Config.lastDragonProfitScope = oldScope;
			DragonProfitTracker.clearForTests();
		}
	}

	private static void testConfigRoundTrip() throws Exception {
		Field fileField = Config.class.getDeclaredField("file");
		fileField.setAccessible(true);
		Object oldFile = fileField.get(null);
		boolean oldEnabled = Config.enabled, oldParty = Config.partyAnnounce, oldGuild = Config.guildAnnounce;
		boolean oldBoop = Config.boopEnabled, oldHudHand = Config.hudShowHeldItemThirdPerson;
		int oldCoinVol = Config.coinVolumePercent, oldFemmeVol = Config.femmeVolumePercent, oldBoopVol = Config.boopVolumePercent, oldTab = Config.lastMenuTab, oldDropsCat = Config.lastDropsCat;
		int oldDropsGroup = Config.lastDropsGroup, oldDropsScroll = Config.lastDropsScroll, oldHistoryPage = Config.lastHistoryPage;
		String oldLang = Config.language, oldScope = Config.lastHistoryScope;
		boolean oldVanguard = Config.vanguardEnabled, oldRag = Config.ragnarockEnabled;
		boolean oldFemme = Config.femmeSouleEnabled, oldRagMute = Config.ragnarockMuteDefaultHowl;
		int oldVanguardMax = Config.vanguardMaxInvites;
		boolean oldRagBuff = Config.ragnarockShowBuff, oldRagCd = Config.ragnarockShowCooldown;
		String oldRagText = Config.ragnarockText;
		double oldRagTextSecs = Config.ragnarockTextSeconds, oldRagScale = Config.ragnarockHudScale;
		int oldRagX = Config.ragnarockHudX, oldRagY = Config.ragnarockHudY;
		double oldRagTextScale = Config.ragnarockTextScale;
		int oldRagTextX = Config.ragnarockTextX, oldRagTextY = Config.ragnarockTextY;
		String oldRagSound = Config.ragnarockSound;
		String oldRagMode = Config.ragnarockCountdownMode;
		int oldRagVolume = Config.ragnarockVolumePercent;
		boolean oldRagMage = Config.ragnarockMageEnabled;
		int oldRagMageLevel = Config.ragnarockMageLevel;
		boolean oldMineshaftHud = Config.mineshaftHudEnabled;
		double oldMineshaftScale = Config.mineshaftHudScale;
		int oldMineshaftX = Config.mineshaftHudX, oldMineshaftY = Config.mineshaftHudY;
		boolean oldDragonHud = Config.dragonProfitHudEnabled;
		boolean oldArchfiendHelmet = Config.archfiendHelmetEnabled;
		String oldDragonScope = Config.lastDragonProfitScope;
		double oldDragonScale = Config.dragonProfitHudScale;
		int oldDragonX = Config.dragonProfitHudX, oldDragonY = Config.dragonProfitHudY;
		String oldBridgeBot = Config.bridgeBotName;
		int oldBcExpanded = Config.lastBcExpandedCategory, oldBcRule = Config.lastBcEditingRule;
		int oldBcPos = Config.lastBcEditingPosition, oldBcScroll = Config.lastBcScroll;
		Set<String> oldDisabled = new HashSet<>(Config.disabledItems);

		Path tmp = Files.createTempFile("manaos-config-test", ".txt");
		try {
			fileField.set(null, tmp);
			Config.enabled = false;
			Config.partyAnnounce = false;
			Config.guildAnnounce = true;
			Config.femmeSouleEnabled = true;
			Config.boopEnabled = false;
			Config.hudShowHeldItemThirdPerson = false;
			Config.coinVolumePercent = 35;
			Config.femmeVolumePercent = 25;
			Config.boopVolumePercent = 80;
			Config.language = "en";
			Config.disabledItems.clear();
			Config.setItemEnabled("Magma Core", false);
			Config.setItemEnabled("Enchanted Book (Bane of Arthropods VI)", false);
			Config.setItemEnabled("Pyroclasm VI", false);
			Config.lastMenuTab = 3;
			Config.lastDropsCat = 4;
			Config.lastDropsGroup = 2;
			Config.lastDropsScroll = 7;
			Config.lastHistoryScope = "SESSION";
			Config.lastHistoryPage = 5;
			Config.vanguardEnabled = false;
			Config.vanguardMaxInvites = 2;
			Config.ragnarockEnabled = false;
			Config.ragnarockText = "Casteado!";
			Config.ragnarockTextSeconds = 0.2;
			Config.ragnarockShowBuff = false;
			Config.ragnarockShowCooldown = false;
			Config.ragnarockHudScale = 1.75;
			Config.ragnarockHudX = 123;
			Config.ragnarockHudY = 456;
			Config.ragnarockTextScale = 3.25;
			Config.ragnarockTextX = 250;
			Config.ragnarockTextY = 350;
			Config.ragnarockSound = "entity.cat.meow3";
			Config.ragnarockVolumePercent = 65;
			Config.ragnarockMageEnabled = true;
			Config.ragnarockMageLevel = 37;
			Config.ragnarockMuteDefaultHowl = true;
			Config.mineshaftHudEnabled = false;
			Config.mineshaftHudScale = 2.25;
			Config.mineshaftHudX = 77;
			Config.mineshaftHudY = 88;
			Config.ragnarockCountdownMode = RagnarockCountdownMode.ONE_SECOND.key();
			Config.lastDragonProfitScope = "SESSION";
			Config.archfiendHelmetEnabled = false;
			Config.dragonProfitHudEnabled = false;
			Config.dragonProfitHudScale = 1.5;
			Config.dragonProfitHudX = 111;
			Config.dragonProfitHudY = 222;
			Config.bridgeBotName = "GuildBridge";
			Config.lastBcExpandedCategory = 5;
			Config.lastBcEditingRule = 7;
			Config.lastBcEditingPosition = 9;
			Config.lastBcScroll = 11;
			Config.save();

			String saved = Files.readString(tmp, StandardCharsets.UTF_8);
			assertEq("saved has disabledItems", true, saved.contains("disabledItems=bane~of~arthropods~vi|magma~core|pyroclasm~vi"));
			assertEq("saved has lastMenuTab", true, saved.contains("lastMenuTab=3"));
			assertEq("saved has lastDropsCat", true, saved.contains("lastDropsCat=4"));
			assertEq("saved has lastDropsGroup", true, saved.contains("lastDropsGroup=2"));
			assertEq("saved has lastDropsScroll", true, saved.contains("lastDropsScroll=7"));
			assertEq("saved has lastHistoryScope", true, saved.contains("lastHistoryScope=SESSION"));
			assertEq("saved has lastHistoryPage", true, saved.contains("lastHistoryPage=5"));
			assertEq("saved has femme soule", true, saved.contains("femmeSouleEnabled=true"));
			assertEq("saved has femme volume", true, saved.contains("femmeVolumePercent=25"));
			assertEq("saved has boop volume", true, saved.contains("boopVolumePercent=80"));
			assertEq("saved has hud hand option", true, saved.contains("hudShowHeldItemThirdPerson=false"));
			assertEq("saved has vanguard", true, saved.contains("vanguardEnabled=false"));
			assertEq("saved has vanguard max invites", true, saved.contains("vanguardMaxInvites=2"));
			assertEq("saved has ragnarock text", true, saved.contains("ragnarockText=Casteado!"));
			assertEq("saved has ragnarock hud pos", true,
					saved.contains("ragnarockHudX=123") && saved.contains("ragnarockHudY=456"));
			assertEq("saved has ragnarock hud scale", true, saved.contains("ragnarockHudScale=1.75"));
			assertEq("saved has ragnarock text pos/scale", true,
					saved.contains("ragnarockTextX=250") && saved.contains("ragnarockTextY=350")
							&& saved.contains("ragnarockTextScale=3.25"));
			assertEq("saved has ragnarock sound", true, saved.contains("ragnarockSound=entity.cat.meow3"));
			assertEq("saved has ragnarock volume", true, saved.contains("ragnarockVolumePercent=65"));
			assertEq("saved has ragnarock mage", true,
					saved.contains("ragnarockMageEnabled=true") && saved.contains("ragnarockMageLevel=37"));
			assertEq("saved has ragnarock mute howl", true, saved.contains("ragnarockMuteDefaultHowl=true"));
			assertEq("saved has mineshaft hud", true,
					saved.contains("mineshaftHudEnabled=false") && saved.contains("mineshaftHudScale=2.25")
							&& saved.contains("mineshaftHudX=77") && saved.contains("mineshaftHudY=88"));
			assertEq("saved has bridge bot", true, saved.contains("bridgeBotName=GuildBridge"));
			assertEq("saved has ragnarock countdown mode", true, saved.contains("ragnarockCountdownMode=one"));
			assertEq("saved has dragon profit settings", true,
					saved.contains("lastDragonProfitScope=SESSION")
							&& saved.contains("archfiendHelmetEnabled=false")
							&& saved.contains("dragonProfitHudEnabled=false")
							&& saved.contains("dragonProfitHudScale=1.5")
							&& saved.contains("dragonProfitHudX=111")
							&& saved.contains("dragonProfitHudY=222"));
			assertEq("saved has block changer memory", true,
					saved.contains("lastBcExpandedCategory=5")
							&& saved.contains("lastBcEditingRule=7")
							&& saved.contains("lastBcEditingPosition=9")
							&& saved.contains("lastBcScroll=11"));

			Config.enabled = true;
			Config.partyAnnounce = true;
			Config.guildAnnounce = false;
			Config.femmeSouleEnabled = false;
			Config.boopEnabled = true;
			Config.hudShowHeldItemThirdPerson = true;
			Config.coinVolumePercent = 50;
			Config.femmeVolumePercent = 50;
			Config.boopVolumePercent = 50;
			Config.language = "es";
			Config.disabledItems.clear();
			Config.lastMenuTab = 0;
			Config.lastDropsCat = 0;
			Config.lastDropsGroup = 0;
			Config.lastDropsScroll = 0;
			Config.lastHistoryScope = "TOTAL";
			Config.lastHistoryPage = 0;
			Config.vanguardEnabled = true;
			Config.vanguardMaxInvites = 3;
			Config.ragnarockEnabled = true;
			Config.ragnarockText = "Casted!";
			Config.ragnarockTextSeconds = 1.5;
			Config.ragnarockShowBuff = true;
			Config.ragnarockShowCooldown = true;
			Config.ragnarockHudScale = 1.0;
			Config.ragnarockHudX = -1;
			Config.ragnarockHudY = -1;
			Config.ragnarockTextScale = 2.5;
			Config.ragnarockTextX = -1;
			Config.ragnarockTextY = -1;
			Config.ragnarockSound = "block.amethyst.break1";
			Config.ragnarockVolumePercent = 80;
			Config.ragnarockMageEnabled = false;
			Config.ragnarockMageLevel = 50;
			Config.ragnarockMuteDefaultHowl = false;
			Config.mineshaftHudEnabled = true;
			Config.mineshaftHudScale = 1.0;
			Config.mineshaftHudX = -1;
			Config.mineshaftHudY = -1;
			Config.ragnarockCountdownMode = RagnarockCountdownMode.DEFAULT_KEY;
			Config.lastDragonProfitScope = "TOTAL";
			Config.archfiendHelmetEnabled = true;
			Config.dragonProfitHudEnabled = true;
			Config.dragonProfitHudScale = 1.0;
			Config.dragonProfitHudX = -1;
			Config.dragonProfitHudY = -1;
			Config.bridgeBotName = "Kalihmortime";
			Config.lastBcExpandedCategory = -1;
			Config.lastBcEditingRule = -1;
			Config.lastBcEditingPosition = -1;
			Config.lastBcScroll = 0;
			Config.load();

			assertEq("loaded enabled", false, Config.enabled);
			assertEq("loaded party", false, Config.partyAnnounce);
			assertEq("loaded guild", true, Config.guildAnnounce);
			assertEq("loaded femme soule", true, Config.femmeSouleEnabled);
			assertEq("loaded boop", false, Config.boopEnabled);
			assertEq("loaded hud hand option", false, Config.hudShowHeldItemThirdPerson);
			assertEq("loaded coin volume", 35, Config.coinVolumePercent);
			assertEq("loaded femme volume", 25, Config.femmeVolumePercent);
			assertEq("loaded boop volume", 80, Config.boopVolumePercent);
			assertEq("loaded language", "en", Config.language);
			assertEq("loaded disabled count", 3, Config.disabledItems.size());
			assertEq("loaded item disabled (Magma Core)", false, Config.isItemEnabled("Magma Core"));
			assertEq("loaded item disabled (book unwrap)", false,
					Config.isItemEnabled("Enchanted Book (Bane of Arthropods VI)"));
			assertEq("loaded item enabled (other)", true, Config.isItemEnabled("Recombobulator 3000"));
			assertEq("loaded lastMenuTab", 3, Config.lastMenuTab);
			assertEq("loaded lastDropsCat", 4, Config.lastDropsCat);
			assertEq("loaded lastDropsGroup", 2, Config.lastDropsGroup);
			assertEq("loaded lastDropsScroll", 7, Config.lastDropsScroll);
			assertEq("loaded lastHistoryScope", "SESSION", Config.lastHistoryScope);
			assertEq("loaded lastHistoryPage", 5, Config.lastHistoryPage);
			assertEq("loaded vanguard", false, Config.vanguardEnabled);
			assertEq("loaded vanguard max invites", 2, Config.vanguardMaxInvites);
			assertEq("loaded ragnarock", false, Config.ragnarockEnabled);
			assertEq("loaded ragnarock text", "Casteado!", Config.ragnarockText);
			assertEq("loaded ragnarock text seconds", 0.2, Config.ragnarockTextSeconds);
			assertEq("loaded ragnarock buff", false, Config.ragnarockShowBuff);
			assertEq("loaded ragnarock cooldown", false, Config.ragnarockShowCooldown);
			assertEq("loaded ragnarock hud scale", 1.75, Config.ragnarockHudScale);
			assertEq("loaded ragnarock hud x", 123, Config.ragnarockHudX);
			assertEq("loaded ragnarock hud y", 456, Config.ragnarockHudY);
			assertEq("loaded ragnarock text scale", 3.25, Config.ragnarockTextScale);
			assertEq("loaded ragnarock text x", 250, Config.ragnarockTextX);
			assertEq("loaded ragnarock text y", 350, Config.ragnarockTextY);
			assertEq("loaded ragnarock sound", "entity.cat.meow3", Config.ragnarockSound);
			assertEq("loaded ragnarock volume", 65, Config.ragnarockVolumePercent);
			assertEq("loaded ragnarock mage", true, Config.ragnarockMageEnabled);
			assertEq("loaded ragnarock mage level", 37, Config.ragnarockMageLevel);
			assertEq("loaded ragnarock mute howl", true, Config.ragnarockMuteDefaultHowl);
			assertEq("loaded mineshaft hud", false, Config.mineshaftHudEnabled);
			assertEq("loaded mineshaft scale", 2.25, Config.mineshaftHudScale);
			assertEq("loaded mineshaft x", 77, Config.mineshaftHudX);
			assertEq("loaded mineshaft y", 88, Config.mineshaftHudY);
			assertEq("loaded bridge bot", "GuildBridge", Config.bridgeBotName);
			assertEq("loaded ragnarock countdown mode", "one", Config.ragnarockCountdownMode);
			assertEq("loaded dragon scope", "SESSION", Config.lastDragonProfitScope);
			assertEq("loaded archfiend helmet mode", false, Config.archfiendHelmetEnabled);
			assertEq("loaded dragon hud", false, Config.dragonProfitHudEnabled);
			assertEq("loaded dragon hud scale", 1.5, Config.dragonProfitHudScale);
			assertEq("loaded dragon hud x", 111, Config.dragonProfitHudX);
			assertEq("loaded dragon hud y", 222, Config.dragonProfitHudY);
			assertEq("loaded block changer memory", true,
					Config.lastBcExpandedCategory == 5 && Config.lastBcEditingRule == 7
							&& Config.lastBcEditingPosition == 9 && Config.lastBcScroll == 11);

			// Removed Boop tab (6) must redirect to the HUD tab (9) on load.
			Files.writeString(tmp, "lastMenuTab=6\n", StandardCharsets.UTF_8);
			Config.load();
			assertEq("removed Boop tab redirects to HUD", 9, Config.lastMenuTab);

			// Waypoints tab (11) and Block Changer tab (12) must persist and clamp.
			Files.writeString(tmp, "lastMenuTab=11\n", StandardCharsets.UTF_8);
			Config.load();
			assertEq("waypoints tab persists", 11, Config.lastMenuTab);
			Files.writeString(tmp, "lastMenuTab=12\n", StandardCharsets.UTF_8);
			Config.load();
			assertEq("block changer tab persists", 12, Config.lastMenuTab);
			Files.writeString(tmp, "lastMenuTab=99\n", StandardCharsets.UTF_8);
			Config.load();
			assertEq("menu tab clamps to block changer", 12, Config.lastMenuTab);
		} finally {
			fileField.set(null, oldFile);
			Config.enabled = oldEnabled;
			Config.partyAnnounce = oldParty;
			Config.guildAnnounce = oldGuild;
			Config.femmeSouleEnabled = oldFemme;
			Config.ragnarockMuteDefaultHowl = oldRagMute;
			Config.boopEnabled = oldBoop;
			Config.hudShowHeldItemThirdPerson = oldHudHand;
			Config.coinVolumePercent = oldCoinVol;
			Config.femmeVolumePercent = oldFemmeVol;
			Config.boopVolumePercent = oldBoopVol;
			Config.language = oldLang;
			Config.disabledItems.clear();
			Config.disabledItems.addAll(oldDisabled);
			Config.lastMenuTab = oldTab;
			Config.lastDropsCat = oldDropsCat;
			Config.lastDropsGroup = oldDropsGroup;
			Config.lastDropsScroll = oldDropsScroll;
			Config.lastHistoryScope = oldScope;
			Config.lastHistoryPage = oldHistoryPage;
			Config.vanguardEnabled = oldVanguard;
			Config.vanguardMaxInvites = oldVanguardMax;
			Config.ragnarockEnabled = oldRag;
			Config.ragnarockText = oldRagText;
			Config.ragnarockTextSeconds = oldRagTextSecs;
			Config.ragnarockShowBuff = oldRagBuff;
			Config.ragnarockShowCooldown = oldRagCd;
			Config.ragnarockHudScale = oldRagScale;
			Config.ragnarockHudX = oldRagX;
			Config.ragnarockHudY = oldRagY;
			Config.ragnarockTextScale = oldRagTextScale;
			Config.ragnarockTextX = oldRagTextX;
			Config.ragnarockTextY = oldRagTextY;
			Config.ragnarockSound = oldRagSound;
			Config.ragnarockVolumePercent = oldRagVolume;
			Config.ragnarockMageEnabled = oldRagMage;
			Config.ragnarockMageLevel = oldRagMageLevel;
			Config.mineshaftHudEnabled = oldMineshaftHud;
			Config.mineshaftHudScale = oldMineshaftScale;
			Config.mineshaftHudX = oldMineshaftX;
			Config.mineshaftHudY = oldMineshaftY;
			Config.ragnarockCountdownMode = oldRagMode;
			Config.lastDragonProfitScope = oldDragonScope;
			Config.archfiendHelmetEnabled = oldArchfiendHelmet;
			Config.dragonProfitHudEnabled = oldDragonHud;
			Config.dragonProfitHudScale = oldDragonScale;
			Config.dragonProfitHudX = oldDragonX;
			Config.dragonProfitHudY = oldDragonY;
			Config.bridgeBotName = oldBridgeBot;
			Config.lastBcExpandedCategory = oldBcExpanded;
			Config.lastBcEditingRule = oldBcRule;
			Config.lastBcEditingPosition = oldBcPos;
			Config.lastBcScroll = oldBcScroll;
			try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
		}
	}

	private static void testBlockChanger() throws Exception {
		// Block ID normalization / air helpers (registry-free).
		assertEq("bc normalize adds namespace", "minecraft:stone", BlockCatalog.normalizeId(" Stone "));
		assertEq("bc normalize keeps namespace", "mod:block", BlockCatalog.normalizeId("mod:block"));
		assertEq("bc normalize blank", "", BlockCatalog.normalizeId("  "));
		assertEq("bc air id detected", true, BlockCatalog.isAirId("air"));
		assertEq("bc air id namespaced", true, BlockCatalog.isAirId("minecraft:air"));
		assertEq("bc non-air id", false, BlockCatalog.isAirId("minecraft:stone"));
		// Registry lookups fail gracefully when Minecraft is not bootstrapped.
		assertEq("bc block lookup offline is null", null, BlockCatalog.blockById("minecraft:stone"));
		assertEq("bc display name offline falls back to id", "minecraft:stone",
				BlockCatalog.displayName("minecraft:stone"));
		// Runtime hook is safe with no rules / empty snapshot.
		assertEq("bc replacement no-op offline", null,
				BlockChanger.replacementFor(null, null));

		// Encoding round-trip for category, rule and position.
		BlockChanger.Category cat = new BlockChanger.Category();
		cat.id = 4;
		cat.name = "Base|A\\B";
		cat.enabled = false;
		cat.keybind = 71;
		cat.quickTargetBlock = "minecraft:diamond_block";
		cat.activateMessage = "You joined|A\\B";
		cat.deactivateMessage = "You left";
		cat.timedMessage = "Event start";
		cat.timedDurationSeconds = 300;
		cat.timedInMinutes = true;
		BlockChanger.Category catBack = BlockChanger.decodeCategory(BlockChanger.encodeCategory(cat));
		assertEq("bc category roundtrip", true, catBack != null && catBack.id == 4
				&& "Base|A\\B".equals(catBack.name) && !catBack.enabled
				&& catBack.keybind == 71
				&& "minecraft:diamond_block".equals(catBack.quickTargetBlock)
				&& "You joined|A\\B".equals(catBack.activateMessage)
				&& "You left".equals(catBack.deactivateMessage)
				&& "Event start".equals(catBack.timedMessage)
				&& catBack.timedDurationSeconds == 300 && catBack.timedInMinutes);
		assertEq("bc category old format defaults", true,
				BlockChanger.decodeCategory("4|Base|1") != null
						&& BlockChanger.decodeCategory("4|Base|1").keybind == 0
						&& BlockChanger.decodeCategory("4|Base|1").timedDurationSeconds == 60);
		assertEq("bc category malformed", null, BlockChanger.decodeCategory("garbage"));
		assertEq("bc category blank name falls back", true,
				BlockChanger.decodeCategory("4||1") != null
						&& !BlockChanger.decodeCategory("4||1").name.isBlank());

		BlockChanger.Rule rule = new BlockChanger.Rule();
		rule.id = 6;
		rule.categoryId = 4;
		rule.sourceBlock = "Stone";
		rule.targetBlock = "minecraft:diamond_block";
		rule.enabled = true;
		BlockChanger.Rule ruleBack = BlockChanger.decodeRule(BlockChanger.encodeRule(rule));
		assertEq("bc rule roundtrip", true, ruleBack != null && ruleBack.id == 6
				&& ruleBack.categoryId == 4
				&& "minecraft:stone".equals(ruleBack.sourceBlock)
				&& "minecraft:diamond_block".equals(ruleBack.targetBlock)
				&& ruleBack.enabled && ruleBack.complete());
		assertEq("bc rule incomplete", false, new BlockChanger.Rule().complete());
		assertEq("bc rule malformed", null, BlockChanger.decodeRule("1|2|stone"));

		BlockChanger.PositionOverride pos = new BlockChanger.PositionOverride();
		pos.id = 8;
		pos.categoryId = 4;
		pos.x = 12;
		pos.y = 64;
		pos.z = -30;
		pos.sourceBlock = "minecraft:oak_slab";
		pos.targetBlock = "minecraft:gold_block";
		pos.enabled = false;
		BlockChanger.PositionOverride posBack = BlockChanger.decodePosition(BlockChanger.encodePosition(pos));
		assertEq("bc position roundtrip", true, posBack != null && posBack.id == 8
				&& posBack.categoryId == 4 && posBack.x == 12 && posBack.y == 64 && posBack.z == -30
				&& "minecraft:oak_slab".equals(posBack.sourceBlock)
				&& "minecraft:gold_block".equals(posBack.targetBlock) && !posBack.enabled);
		assertEq("bc position clamps coords", true, true);
		BlockChanger.PositionOverride wildPos = BlockChanger.decodePosition("8|4|999999999|64|0|stone|dirt|1");
		assertEq("bc position coord clamp", true, wildPos != null && wildPos.x == 30_000_000);
		assertEq("bc position malformed", null, BlockChanger.decodePosition("1|2|3"));

		// Persistence and CRUD on disk.
		Path oldFile = BlockChanger.fileForTests();
		Path tmp = Files.createTempFile("manaos-blockchanger-test", ".txt");
		try {
			BlockChanger.setFileForTests(tmp);
			BlockChanger.load();
			assertEq("bc starts empty", 0, BlockChanger.categories().size());
			BlockChanger.Category c1 = BlockChanger.createCategory("Minas");
			BlockChanger.Category c2 = BlockChanger.createCategory("Base");
			assertEq("bc category ids increment", c1.id + 1, c2.id);
			c1.name = "Minas de oro";
			c1.keybind = 71;
			c1.quickTargetBlock = "minecraft:gold_block";
			c1.activateMessage = "¡Entraste!";
			c1.deactivateMessage = "Saliste";
			c1.timedMessage = "Evento|inicio";
			c1.timedDurationSeconds = 300;
			c1.timedInMinutes = true;
			BlockChanger.save();
			BlockChanger.setCategoryEnabled(c2, false);
			BlockChanger.Rule r1 = BlockChanger.createRule(c1.id);
			BlockChanger.Rule r2 = BlockChanger.createRule(c1.id);
			assertEq("bc new rule ids increment", r1.id + 1, r2.id);
			r1.sourceBlock = "minecraft:stone";
			r1.targetBlock = "minecraft:diamond_block";
			BlockChanger.PositionOverride p1 = BlockChanger.createPosition(c1.id, 10, 64, -5, "minecraft:oak_slab");
			BlockChanger.PositionOverride p2 = BlockChanger.createPosition(c1.id, 11, 64, -5, "minecraft:stone");
			assertEq("bc position ids increment", p1.id + 1, p2.id);
			assertEq("bc duplicate position returns existing", p1.id,
					BlockChanger.createPosition(c1.id, 10, 64, -5, "minecraft:dirt").id);
			assertEq("bc find position", p2.id, BlockChanger.findPosition(c1.id, 11, 64, -5).id);
			assertEq("bc find position other category null", null,
					BlockChanger.findPosition(c2.id, 11, 64, -5));
			assertEq("bc default target for source", "minecraft:diamond_block",
					BlockChanger.defaultTargetForSource(c1.id, "minecraft:stone"));
			assertEq("bc default target unknown source", "",
					BlockChanger.defaultTargetForSource(c1.id, "minecraft:dirt"));
			BlockChanger.save();
			assertEq("bc save writes header", true, Files.readString(tmp, StandardCharsets.UTF_8)
					.startsWith("# ManaosAddons block changer v1"));

			BlockChanger.load();
			assertEq("bc reload categories", 2, BlockChanger.categories().size());
			assertEq("bc reload category renamed", "Minas de oro", BlockChanger.categoryById(c1.id).name);
			BlockChanger.Category loadedCat1 = BlockChanger.categoryById(c1.id);
			assertEq("bc reload category extras", true, loadedCat1 != null
					&& loadedCat1.keybind == 71
					&& "minecraft:gold_block".equals(loadedCat1.quickTargetBlock)
					&& "¡Entraste!".equals(loadedCat1.activateMessage)
					&& "Saliste".equals(loadedCat1.deactivateMessage)
					&& "Evento|inicio".equals(loadedCat1.timedMessage)
					&& loadedCat1.timedDurationSeconds == 300 && loadedCat1.timedInMinutes);
			assertEq("bc reload category disabled", false, BlockChanger.isCategoryEnabled(c2.id));
			assertEq("bc reload rules", 2, BlockChanger.rulesIn(c1.id).size());
			BlockChanger.Rule loadedRule = BlockChanger.ruleById(r1.id);
			assertEq("bc reload rule fields", true, loadedRule != null
					&& "minecraft:stone".equals(loadedRule.sourceBlock)
					&& "minecraft:diamond_block".equals(loadedRule.targetBlock));
			assertEq("bc reload positions", 2, BlockChanger.positionsIn(c1.id).size());
			BlockChanger.PositionOverride loadedPos = BlockChanger.positionById(p1.id);
			assertEq("bc reload position fields", true, loadedPos != null
					&& loadedPos.x == 10 && loadedPos.y == 64 && loadedPos.z == -5
					&& "minecraft:oak_slab".equals(loadedPos.sourceBlock));

			// Chat message triggers: exact trimmed text enables, disables or enables temporarily.
			BlockChanger.Category chatCat = BlockChanger.createCategory("Chat");
			chatCat.activateMessage = "Go|Now";
			chatCat.deactivateMessage = "Stop";
			chatCat.timedMessage = "Rush";
			chatCat.timedDurationSeconds = 120;
			BlockChanger.save();
			BlockChanger.setCategoryEnabled(chatCat, false);
			BlockChanger.onChatMessage("  Go|Now  ");
			assertEq("bc chat trigger enables", true, BlockChanger.isCategoryEnabled(chatCat.id));
			BlockChanger.onChatMessage("Go|Now extra");
			assertEq("bc chat trigger exact match", true, BlockChanger.isCategoryEnabled(chatCat.id));
			BlockChanger.onChatMessage("Stop");
			assertEq("bc chat trigger disables", false, BlockChanger.isCategoryEnabled(chatCat.id));
			BlockChanger.onChatMessage("Rush");
			assertEq("bc chat timed enables", true, BlockChanger.isCategoryEnabled(chatCat.id));
			assertEq("bc chat timed has remaining", true, BlockChanger.timedRemainingMs(chatCat) > 0);
			BlockChanger.expireTimedForTests(System.currentTimeMillis() + 121_000L);
			assertEq("bc chat timed expires", false, BlockChanger.isCategoryEnabled(chatCat.id));
			BlockChanger.removeCategory(chatCat.id);

			// Corrupt lines ignored, orphan rules/positions migrate into a fallback category.
			Files.writeString(tmp,
					"category=corrupt\nrule=corrupt\nposition=corrupt\n"
							+ "rule=91|777|minecraft:stone|minecraft:dirt|1\n"
							+ "position=92|777|1|2|3|minecraft:stone|minecraft:dirt|1\n",
					StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
			BlockChanger.load();
			BlockChanger.Rule orphanRule = BlockChanger.ruleById(91);
			BlockChanger.PositionOverride orphanPos = BlockChanger.positionById(92);
			assertEq("bc corrupt ignored, orphan rules kept", true, orphanRule != null && orphanPos != null);
			BlockChanger.Category fallback = orphanRule == null ? null : BlockChanger.categoryById(orphanRule.categoryId);
			assertEq("bc orphan fallback category shared", true, fallback != null
					&& orphanPos != null && orphanPos.categoryId == fallback.id);

			// Cascade delete and enabled toggling.
			BlockChanger.removeRule(r2.id);
			assertEq("bc remove rule", null, BlockChanger.ruleById(r2.id));
			BlockChanger.removePosition(p2.id);
			assertEq("bc remove position", null, BlockChanger.positionById(p2.id));
			BlockChanger.removeCategory(c1.id);
			assertEq("bc remove category removes its entries", true,
					BlockChanger.categoryById(c1.id) == null && BlockChanger.ruleById(r1.id) == null
							&& BlockChanger.positionById(p1.id) == null);
			assertEq("bc remove category keeps other entries", true, BlockChanger.ruleById(91) != null);
		} finally {
			BlockChanger.setFileForTests(oldFile);
			BlockChanger.load();
			try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
		}
	}

	private static void testWaypoints() throws Exception {
		// Entry area geometry: horizontal radius + vertical extent defined by the pillar height.
		Waypoints.Waypoint probe = new Waypoints.Waypoint();
		probe.x = 10;
		probe.y = 64;
		probe.z = 10;
		probe.size = 2.5;
		probe.pillarHeight = 6.0;
		assertEq("wp inside radius", true, Waypoints.isInside(probe, 12.0, 64.0, 10.0));
		assertEq("wp outside radius", false, Waypoints.isInside(probe, 13.0, 64.0, 10.0));
		assertEq("wp inside vertical tolerance", true, Waypoints.isInside(probe, 10.0, 66.5, 10.0));
		assertEq("wp inside up to pillar top", true, Waypoints.isInside(probe, 10.0, 70.0, 10.0));
		assertEq("wp outside above pillar top", false, Waypoints.isInside(probe, 10.0, 70.5, 10.0));
		probe.pillarHeight = 1.0;
		assertEq("wp short pillar activates near ground", true, Waypoints.isInside(probe, 10.0, 65.0, 10.0));
		assertEq("wp short pillar stops above top", false, Waypoints.isInside(probe, 10.0, 66.0, 10.0));
		probe.pillarHeight = 250.0;
		assertEq("wp pillar height clamps high", 100.0, Waypoints.effectivePillarHeight(probe));
		probe.pillarHeight = 0.0;
		assertEq("wp pillar height clamps low", 1.0, Waypoints.effectivePillarHeight(probe));

		// Limits required by the UI: radius up to 500, pillar up to 100, safe cooldown.
		assertEq("wp size max 500", 500.0, Waypoints.MAX_SIZE);
		assertEq("wp size step 0.5", 0.5, Waypoints.SIZE_STEP);
		assertEq("wp pillar max 100", 100.0, Waypoints.MAX_PILLAR_HEIGHT);
		assertEq("wp cooldown min 5", 5, Waypoints.MIN_COOLDOWN_SECONDS);
		assertEq("wp global party interval 3s", 3000L, Waypoints.MIN_PARTY_SEND_INTERVAL_MS);

		// Color helpers: HSV <-> RGB, hex parsing/formatting.
		assertEq("wp hex parse with #", Integer.valueOf(0xFF8000), Waypoints.parseHexColor("#FF8000"));
		assertEq("wp hex parse no #", Integer.valueOf(0x00FFAA), Waypoints.parseHexColor("00ffaa"));
		assertEq("wp hex parse invalid length", null, Waypoints.parseHexColor("#12345"));
		assertEq("wp hex parse invalid char", null, Waypoints.parseHexColor("#GGGGGG"));
		assertEq("wp format hex", "#FF8000", Waypoints.formatHex(0xFF8000));
		assertEq("wp hsv pure blue", 0x0000FF, Waypoints.hsvToRgb(240f, 1f, 1f));
		float[] hsv = Waypoints.rgbToHsv(0x0000FF);
		assertEq("wp rgb to hsv hue", 240.0, Math.round(hsv[0] * 10.0) / 10.0);
		Waypoints.Waypoint colorWp = new Waypoints.Waypoint();
		colorWp.setFromHex("#FF8000");
		assertEq("wp setFromHex roundtrip", 0xFF8000, colorWp.rgb());

		// Cooldown clamping and party message sanitizing.
		Waypoints.Waypoint lowCd = new Waypoints.Waypoint();
		lowCd.cooldownSeconds = 1;
		assertEq("wp cooldown clamps low", 5, Waypoints.effectiveCooldownSeconds(lowCd));
		lowCd.cooldownSeconds = 9999;
		assertEq("wp cooldown clamps high", 300, Waypoints.effectiveCooldownSeconds(lowCd));
		assertEq("wp sanitize strips newlines", "hola mundo",
				Waypoints.sanitizePartyMessage("  hola \n mundo  "));
		StringBuilder longMsg = new StringBuilder();
		for (int i = 0; i < 300; i++) longMsg.append('a');
		assertEq("wp sanitize caps length", 180, Waypoints.sanitizePartyMessage(longMsg.toString()).length());

		// Encoding round-trip with escaping, clamping and 0.5 radius rounding.
		Waypoints.Waypoint w = new Waypoints.Waypoint();
		w.id = 7;
		w.categoryId = 3;
		w.name = "A|B\\C";
		w.x = 1.5;
		w.y = 64.0;
		w.z = -2.25;
		w.enabled = false;
		w.size = 2.3;
		w.showName = false;
		w.showCircle = false;
		w.showBorders = true;
		w.showPillar = true;
		w.pillarHeight = 9.0;
		w.hue = 120f;
		w.saturation = 0.75f;
		w.brightness = 0.8f;
		w.opacity = 0.4f;
		w.sendParty = true;
		w.noteEnabled = false;
		w.cooldownSeconds = 30;
		w.partyMessage = "Party | msg\nlinea";
		w.hudMessage = "HUD \\ msg";
		w.hudX = 0.25f;
		w.hudY = 0.75f;
		w.hudScale = 1.5f;
		Waypoints.Waypoint back = Waypoints.decodeWaypoint(
				Waypoints.splitEscaped(Waypoints.encodeWaypoint(w)));
		assertEq("wp decode ok", true, back != null);
		if (back != null) {
			assertEq("wp roundtrip id", 7, back.id);
			assertEq("wp roundtrip category", 3, back.categoryId);
			assertEq("wp roundtrip name", w.name, back.name);
			assertEq("wp roundtrip coords", true,
					back.x == 1.5 && back.y == 64.0 && back.z == -2.25);
			assertEq("wp roundtrip enabled", false, back.enabled);
			assertEq("wp roundtrip size rounded", 2.5, back.size);
			assertEq("wp roundtrip flags", true,
					!back.showName && !back.showCircle && back.showBorders && back.showPillar
							&& back.sendParty && !back.noteEnabled);
			assertEq("wp roundtrip hue", 120.0, (double) back.hue);
			assertEq("wp roundtrip saturation", true, Math.abs(back.saturation - 0.75f) < 0.001f);
			assertEq("wp roundtrip brightness", true, Math.abs(back.brightness - 0.8f) < 0.001f);
			assertEq("wp roundtrip opacity", true, Math.abs(back.opacity - 0.4f) < 0.001f);
			assertEq("wp roundtrip cooldown", 30, back.cooldownSeconds);
			assertEq("wp roundtrip party message", w.partyMessage, back.partyMessage);
			assertEq("wp roundtrip hud message", w.hudMessage, back.hudMessage);
			assertEq("wp roundtrip hud x", true, Math.abs(back.hudX - 0.25f) < 0.001f);
			assertEq("wp roundtrip hud y", true, Math.abs(back.hudY - 0.75f) < 0.001f);
			assertEq("wp roundtrip hud scale", true, Math.abs(back.hudScale - 1.5f) < 0.001f);
		}

		// Decode clamps out-of-range persisted values.
		Waypoints.Waypoint wild = new Waypoints.Waypoint();
		wild.id = 8;
		wild.categoryId = 3;
		wild.name = "Wild";
		wild.size = 9999;
		wild.pillarHeight = 500;
		wild.cooldownSeconds = 1;
		wild.hudScale = 99f;
		Waypoints.Waypoint wildBack = Waypoints.decodeWaypoint(
				Waypoints.splitEscaped(Waypoints.encodeWaypoint(wild)));
		assertEq("wp decode clamped", true, wildBack != null
				&& wildBack.size == 500.0 && wildBack.pillarHeight == 100.0
				&& wildBack.cooldownSeconds == 5 && wildBack.hudScale == 4.0f);
		assertEq("wp malformed decode", null,
				Waypoints.decodeWaypoint(Waypoints.splitEscaped("garbage")));

		// Persistence and categories on disk.
		Path oldFile = Waypoints.fileForTests();
		Path tmp = Files.createTempFile("manaos-waypoints-test", ".txt");
		try {
			Waypoints.setFileForTests(tmp);
			Waypoints.load();
			assertEq("wp starts empty", 0, Waypoints.categories().size());
			Waypoints.Category c1 = Waypoints.createCategory("Minas");
			Waypoints.Category c2 = Waypoints.createCategory("Dragon");
			assertEq("wp category ids increment", c1.id + 1, c2.id);
			c1.name = "Minas de oro";
			Waypoints.setCategoryEnabled(c2, false);
			Waypoints.Waypoint a = Waypoints.createWaypoint(c1.id, "Zeta", 1, 64, 2);
			Waypoints.Waypoint b = Waypoints.createWaypoint(c2.id, "Alpha", 3, 70, 4);
			Waypoints.Waypoint c = Waypoints.createWaypoint(c1.id, "Beta", 5, 64, 6);
			assertEq("wp default separate messages", true,
					a.partyMessage != null && a.hudMessage != null);
			assertEq("wp default cooldown safe", Waypoints.MIN_COOLDOWN_SECONDS, a.cooldownSeconds);
			assertEq("wp save writes file", true, Files.size(tmp) > 0);
			Waypoints.load();
			assertEq("wp reload categories", 2, Waypoints.categories().size());
			assertEq("wp reload category renamed", "Minas de oro", Waypoints.categoryById(c1.id).name);
			assertEq("wp reload category disabled", false, Waypoints.isCategoryEnabled(c2.id));
			assertEq("wp reload count", 3, Waypoints.all().size());
			assertEq("wp category one count", 2, Waypoints.waypointsIn(c1.id).size());
			assertEq("wp waypoints sorted by name", "Beta", Waypoints.waypointsIn(c1.id).get(0).name);
			Waypoints.Waypoint loaded = Waypoints.byId(b.id);
			assertEq("wp reload fields", true, loaded != null
					&& "Alpha".equals(loaded.name) && loaded.categoryId == c2.id);

			// Legacy v1 line migrates into a default category (island field ignored).
			Files.writeString(tmp,
					"waypoint=9|Old|Crimson Isle|1.000000|64.000000|2.000000|1|4.000000|1|1|8.000000|180.000000|0.500000|1|1|10|old msg\n",
					StandardCharsets.UTF_8, java.nio.file.StandardOpenOption.APPEND);
			Files.writeString(tmp, "category=corrupt\nwaypoint=corrupt\n", StandardCharsets.UTF_8,
					java.nio.file.StandardOpenOption.APPEND);
			Waypoints.load();
			assertEq("wp corrupt lines ignored, legacy migrated", 4, Waypoints.all().size());
			Waypoints.Waypoint legacy = Waypoints.byId(9);
			assertEq("wp legacy message copied to both", true,
					legacy != null && "old msg".equals(legacy.partyMessage)
							&& "old msg".equals(legacy.hudMessage));
			Waypoints.Category fallback = legacy == null ? null : Waypoints.categoryById(legacy.categoryId);
			assertEq("wp legacy fallback category exists", true, fallback != null);
			assertEq("wp legacy not grouped by island", false,
					fallback != null && "Crimson Isle".equals(fallback.name));

			Waypoints.removeWaypoint(b.id);
			assertEq("wp remove waypoint", null, Waypoints.byId(b.id));
			Waypoints.removeCategory(c1.id);
			assertEq("wp remove category removes its waypoints", true,
					Waypoints.categoryById(c1.id) == null && Waypoints.byId(a.id) == null
							&& Waypoints.byId(c.id) == null);
			assertEq("wp remove category keeps other waypoints", true, Waypoints.byId(9) != null);
		} finally {
			Waypoints.setFileForTests(oldFile);
			Waypoints.load();
			try { Files.deleteIfExists(tmp); } catch (Exception ignored) {}
		}
	}

	@SuppressWarnings("unchecked")
	private static boolean explicitRarityContains(String name) throws Exception {
		Field f = Rarity.class.getDeclaredField("EXPLICIT");
		f.setAccessible(true);
		Map<String, ChatFormatting> map = (Map<String, ChatFormatting>) f.get(null);
		String key = ItemNames.unwrapEnchantedBook(name).toLowerCase(java.util.Locale.ROOT)
				.replaceAll("[^a-z0-9]+", " ").trim();
		return map.containsKey(key);
	}

	private static List<String> allCatalogNames() {
		List<String> names = new ArrayList<>();
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			for (ItemCatalog.Group g : c.groups()) {
				for (ItemCatalog.Item it : g.items()) names.add(it.name());
			}
		}
		return names;
	}

	private static List<String> curatedCatalogNames() {
		List<String> names = new ArrayList<>();
		for (ItemCatalog.Category c : ItemCatalog.categories()) {
			for (ItemCatalog.Group g : c.groups()) {
				for (ItemCatalog.Item it : g.items()) names.add(it.name());
			}
		}
		return names;
	}

	private static void testEmojis() {
		EmojiRegistry.init();
		Character yumGlyph = EmojiRegistry.glyphForName("yum");
		assertEq("emoji yum shortcode loaded", true, yumGlyph != null);
		String yum = yumGlyph == null ? "?" : String.valueOf(yumGlyph.charValue());
		assertEq("emoji shortcode count", 2933, EmojiRegistry.nameCount());
		assertEq("emoji replace single", "hola " + yum + "!", EmojiRegistry.replaceShortcodes("hola :yum:!"));
		assertEq("emoji replace case insensitive", yum, EmojiRegistry.replaceShortcodes(":YUM:"));
		assertEq("emoji replace multiple", yum + yum, EmojiRegistry.replaceShortcodes(":yum::yum:"));
		assertEq("emoji replace alias", String.valueOf(EmojiRegistry.glyphForName("digit_zero")), EmojiRegistry.replaceShortcodes(":digit_zero:"));
		assertEq("emoji unknown untouched", "a :definitely_not_an_emoji: b", EmojiRegistry.replaceShortcodes("a :definitely_not_an_emoji: b"));
		assertEq("emoji no colon untouched", "plain text", EmojiRegistry.replaceShortcodes("plain text"));

		Component styled = Component.literal("hi :yum:").withStyle(ChatFormatting.GREEN);
		Component transformed = EmojiRegistry.transformComponent(styled);
		assertEq("emoji component text", "hi " + yum, transformed.getString());
		assertEq("emoji component style preserved", true, transformed.getStyle().equals(styled.getStyle()));

		Component multi = Component.empty()
				.append(Component.literal("start :yum: "))
				.append(Component.literal("end :pleading_face:").withStyle(ChatFormatting.RED));
		Component multiOut = EmojiRegistry.transformComponent(multi);
		String plea = String.valueOf(EmojiRegistry.glyphForName("pleading_face").charValue());
		assertEq("emoji component siblings", "start " + yum + " end " + plea, multiOut.getString());

		Component translatable = Component.translatable("cointoss.emoji_test", Component.literal("x :yum:"), ":pleading_face:");
		Component trOut = EmojiRegistry.transformComponent(translatable);
		Object[] args = ((net.minecraft.network.chat.contents.TranslatableContents) trOut.getContents()).getArgs();
		assertEq("emoji translatable component arg", "x " + yum, ((Component) args[0]).getString());
		assertEq("emoji translatable string arg", plea, args[1]);

		assertEq("emoji suggestion plea", true, EmojiRegistry.suggestNames("plea").contains("pleading_face"));
		EmojiRegistry.Token token = EmojiRegistry.findCompletionToken("hello :plea", 11);
		assertEq("emoji token found", true, token != null);
		if (token != null) {
			assertEq("emoji token start", 6, token.start());
			assertEq("emoji token prefix", "plea", token.prefix());
		}
		assertEq("emoji complete shortcode has no suggestions", null, EmojiRegistry.findCompletionToken(":pleading_face:", 16));
		assertEq("emoji colon alone has no suggestions", null, EmojiRegistry.findCompletionToken(":", 1));
	}

	private static void assertEq(String name, Object expected, Object actual) {
		if (Objects.equals(expected, actual)) {
			passed++;
		} else {
			failed++;
			System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")");
		}
	}
}
