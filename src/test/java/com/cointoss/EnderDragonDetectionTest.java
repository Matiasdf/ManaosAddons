package com.cointoss;

import java.util.Objects;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

/**
 * Zero-dependency unit tests for Ender Dragon Epic/Legendary detection and colours.
 * Run via: {@code .\gradlew.bat runEdragTests}
 */
public final class EnderDragonDetectionTest {
	private static int passed;
	private static int failed;

	private EnderDragonDetectionTest() {}

	public static void main(String[] args) {
		testPetRarityMapping();
		testInlineCodes();
		testStyledComponents();
		testColorizedOutput();
		testExplicitRarityLookup();

		System.out.printf("%nEnderDragonDetectionTest: %d passed, %d failed%n", passed, failed);
		if (failed > 0) {
			System.exit(1);
		}
	}

	private static void testPetRarityMapping() {
		assertEq("PetRarity.from(DARK_PURPLE)", PetRarity.Rarity.EPIC, PetRarity.from(ChatFormatting.DARK_PURPLE));
		assertEq("PetRarity.from(GOLD)", PetRarity.Rarity.LEGENDARY, PetRarity.from(ChatFormatting.GOLD));
		assertEq("enderDragonName(DARK_PURPLE)", "Epic Ender Dragon", PetRarity.enderDragonName(ChatFormatting.DARK_PURPLE));
		assertEq("enderDragonName(GOLD)", "Legendary Ender Dragon", PetRarity.enderDragonName(ChatFormatting.GOLD));
		assertEq("enderDragonName(null)", "Ender Dragon", PetRarity.enderDragonName(null));
	}

	private static void testInlineCodes() {
		assertEq("fromCode(§5)", PetRarity.Rarity.EPIC, PetRarity.fromCode("\u00A75"));
		assertEq("fromCode(&5)", PetRarity.Rarity.EPIC, PetRarity.fromCode("&5"));
		assertEq("fromCode(§6)", PetRarity.Rarity.LEGENDARY, PetRarity.fromCode("\u00A76"));
		assertEq("fromCode(&6)", PetRarity.Rarity.LEGENDARY, PetRarity.fromCode("&6"));

		String epicRaw = "\u00A7c\u00A7lWOMP WOMP! \u00A7r\u00A7eYou just \u00A7c\u00A7lDELETED \u00A7r\u00A7ea \u00A78[Lvl 1] \u00A75Ender Dragon";
		String legRaw = "\u00A7c\u00A7lWOMP WOMP! \u00A7r\u00A7eYou just \u00A7c\u00A7lDELETED \u00A7r\u00A7ea \u00A78[Lvl 1] \u00A76Ender Dragon";
		assertEq("findInlineColorAfterLevel(epic)", ChatFormatting.DARK_PURPLE, PetRarity.findInlineColorAfterLevel(epicRaw));
		assertEq("findInlineColorAfterLevel(legendary)", ChatFormatting.GOLD, PetRarity.findInlineColorAfterLevel(legRaw));

		Component epicLiteral = Component.literal(epicRaw);
		Component legLiteral = Component.literal(legRaw);
		assertEq("extractItemName(inline epic)", "Epic Ender Dragon",
				ChatFilter.extractItemName(epicLiteral.getString(), "WOMP WOMP!", epicLiteral));
		assertEq("extractItemName(inline legendary)", "Legendary Ender Dragon",
				ChatFilter.extractItemName(legLiteral.getString(), "WOMP WOMP!", legLiteral));
	}

	private static void testStyledComponents() {
		Component epicWin = buildTestMessage(true, "Ender Dragon", ChatFormatting.DARK_PURPLE, true);
		Component epicLoss = buildTestMessage(false, "Ender Dragon", ChatFormatting.DARK_PURPLE, true);
		Component legWin = buildTestMessage(true, "Ender Dragon", ChatFormatting.GOLD, true);
		Component legLoss = buildTestMessage(false, "Ender Dragon", ChatFormatting.GOLD, true);

		assertEq("findPetNameColor(styled epic win)", ChatFormatting.DARK_PURPLE, ChatFilter.findPetNameColor(epicWin));
		assertEq("findPetNameColor(styled epic loss)", ChatFormatting.DARK_PURPLE, ChatFilter.findPetNameColor(epicLoss));
		assertEq("findPetNameColor(styled leg win)", ChatFormatting.GOLD, ChatFilter.findPetNameColor(legWin));
		assertEq("findPetNameColor(styled leg loss)", ChatFormatting.GOLD, ChatFilter.findPetNameColor(legLoss));

		assertEq("extractItemName(styled epic win)", "Epic Ender Dragon",
				ChatFilter.extractItemName(epicWin.getString(), "JACKPOT!", epicWin));
		assertEq("extractItemName(styled epic loss)", "Epic Ender Dragon",
				ChatFilter.extractItemName(epicLoss.getString(), "WOMP WOMP!", epicLoss));
		assertEq("extractItemName(styled leg win)", "Legendary Ender Dragon",
				ChatFilter.extractItemName(legWin.getString(), "JACKPOT!", legWin));
		assertEq("extractItemName(styled leg loss)", "Legendary Ender Dragon",
				ChatFilter.extractItemName(legLoss.getString(), "WOMP WOMP!", legLoss));

		// Also test when [Lvl 100] and Ender Dragon are separate segments with bold/other formatting.
		MutableComponent merged = Component.empty()
				.append(Component.literal("JACKPOT! You just DOUBLED a ").withStyle(ChatFormatting.YELLOW))
				.append(Component.literal("[Lvl 100] ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal("Ender Dragon").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
		assertEq("extractItemName(styled lvl100 epic)", "Epic Ender Dragon",
				ChatFilter.extractItemName(merged.getString(), "JACKPOT!", merged));
	}

	private static void testColorizedOutput() {
		Component epicWin = buildTestMessage(true, "Ender Dragon", ChatFormatting.DARK_PURPLE, true);
		Component legWin = buildTestMessage(true, "Ender Dragon", ChatFormatting.GOLD, true);

		Component epicOut = ChatFilter.colorize(epicWin);
		Component legOut = ChatFilter.colorize(legWin);

		assertEq("colorize(epic) includes rarity", true,
				epicOut.getString().endsWith("a EPIC Ender Dragon"));
		assertEq("colorize(leg) includes rarity", true,
				legOut.getString().endsWith("a LEGENDARY Ender Dragon"));
		assertEq("colorize(epic) item color", "dark_purple", colorOfSegment(epicOut, "Ender Dragon"));
		assertEq("colorize(leg) item color", "gold", colorOfSegment(legOut, "Ender Dragon"));
		assertEq("configKey(Epic Ender Dragon)", "Epic Ender Dragon", ChatFilter.configKey("Epic Ender Dragon"));
		assertEq("configKey(Legendary Ender Dragon)", "Legendary Ender Dragon", ChatFilter.configKey("Legendary Ender Dragon"));
		assertEq("ItemCatalog has Epic Ender Dragon", true, ItemCatalog.contains("Epic Ender Dragon"));
		assertEq("ItemCatalog has Legendary Ender Dragon", true, ItemCatalog.contains("Legendary Ender Dragon"));
		assertEq("ItemCatalog removed plain Ender Dragon", false, ItemCatalog.contains("Ender Dragon"));
	}

	private static void testExplicitRarityLookup() {
		assertEq("Rarity.color(Epic Ender Dragon)", ChatFormatting.DARK_PURPLE, Rarity.color("Epic Ender Dragon"));
		assertEq("Rarity.color(Legendary Ender Dragon)", ChatFormatting.GOLD, Rarity.color("Legendary Ender Dragon"));
	}

	private static String colorOfSegment(Component comp, String needle) {
		final String[] found = new String[1];
		comp.visit((Style style, String text) -> {
			if (found[0] == null && text != null && text.contains(needle) && style.getColor() != null) {
				found[0] = style.getColor().serialize();
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static Component buildTestMessage(boolean win, String item, ChatFormatting color, boolean includeLevel) {
		MutableComponent out = Component.empty();
		if (win) {
			out.append(Component.literal("JACKPOT! ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal("You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DOUBLED ").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal("a ").withStyle(ChatFormatting.YELLOW));
		} else {
			out.append(Component.literal("WOMP WOMP! ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal("You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DELETED ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal("a ").withStyle(ChatFormatting.YELLOW));
		}
		if (includeLevel) out.append(Component.literal("[Lvl 1] ").withStyle(ChatFormatting.GRAY));
		out.append(Component.literal(item).withStyle(color));
		return out;
	}

	private static void assertEq(String name, Object expected, Object actual) {
		if (Objects.equals(expected, actual)) {
			passed++;
			System.out.println("PASS: " + name + " -> " + actual);
		} else {
			failed++;
			System.out.println("FAIL: " + name + " (expected=" + expected + ", actual=" + actual + ")");
		}
	}
}
