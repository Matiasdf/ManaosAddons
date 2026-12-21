package com.cointoss;

import java.util.Locale;

import net.minecraft.ChatFormatting;

/**
 * Maps the colour shown in a pet name (right after "[Lvl N]") to its rarity.
 *
 * <p>SkyBlock uses the standard Minecraft colour codes below:
 * common=white, uncommon=green, rare=dark blue, epic=dark purple,
 * legendary=gold, divine=aqua, special=red and very special=red.
 * Special and Very Special intentionally share the same colour.
 */
public final class PetRarity {
	public enum Rarity {
		COMMON("Common", ChatFormatting.WHITE),
		UNCOMMON("Uncommon", ChatFormatting.GREEN),
		RARE("Rare", ChatFormatting.DARK_BLUE),
		EPIC("Epic", ChatFormatting.DARK_PURPLE),
		LEGENDARY("Legendary", ChatFormatting.GOLD),
		DIVINE("Divine", ChatFormatting.AQUA),
		SPECIAL("Special", ChatFormatting.RED),
		VERY_SPECIAL("Very Special", ChatFormatting.RED);

		private final String display;
		private final ChatFormatting color;

		Rarity(String display, ChatFormatting color) {
			this.display = display;
			this.color = color;
		}

		public String display() { return display; }
		public ChatFormatting color() { return color; }
	}

	private PetRarity() {}

	/** Rarity for a pet-name colour, or {@code null} when the colour is not a rarity colour. */
	public static Rarity from(ChatFormatting color) {
		if (color == null) return null;
		return switch (color) {
			case WHITE -> Rarity.COMMON;
			case GREEN -> Rarity.UNCOMMON;
			case DARK_BLUE -> Rarity.RARE;
			case DARK_PURPLE -> Rarity.EPIC;
			case GOLD -> Rarity.LEGENDARY;
			case AQUA -> Rarity.DIVINE;
			case RED -> Rarity.SPECIAL; // Special and Very Special share red.
			default -> null;
		};
	}

	/** Parses a raw chat colour code such as {@code &5}, {@code §6} or {@code #FFAA00}. */
	public static Rarity fromCode(String raw) {
		if (raw == null) return null;
		String s = raw.trim().toLowerCase(Locale.ROOT);
		if (s.isEmpty()) return null;
		if (s.length() == 2 && (s.charAt(0) == '&' || s.charAt(0) == '\u00A7')) {
			return from(fromCode(s.charAt(1)));
		}
		if (s.equals("#ffffff") || s.equals("white")) return Rarity.COMMON;
		if (s.equals("#55ff55") || s.equals("green")) return Rarity.UNCOMMON;
		if (s.equals("#0000aa") || s.equals("dark_blue")) return Rarity.RARE;
		if (s.equals("#aa00aa") || s.equals("dark_purple")) return Rarity.EPIC;
		if (s.equals("#ffaa00") || s.equals("gold")) return Rarity.LEGENDARY;
		if (s.equals("#55ffff") || s.equals("aqua")) return Rarity.DIVINE;
		if (s.equals("#ff5555") || s.equals("red")) return Rarity.SPECIAL;
		return null;
	}

	/** True when {@code color} is one of the SkyBlock pet rarity colours. */
	public static boolean isRarityColor(ChatFormatting color) {
		return from(color) != null;
	}

	/**
	 * Reads the active rarity colour from leading {@code §x} or {@code &x} codes
	 * at the start of a pet-name text segment, or {@code null} when none is present.
	 */
	public static ChatFormatting leadingInlineColor(String text) {
		if (text == null || text.isEmpty()) return null;
		ChatFormatting active = null;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if ((c == '\u00A7' || c == '&') && i + 1 < text.length()) {
				char code = Character.toLowerCase(text.charAt(i + 1));
				ChatFormatting fmt = fromCode(code);
				if (fmt != null) {
					active = fmt;
				} else if (code == 'r') {
					active = null;
				}
				i++;
				continue;
			}
			if (!Character.isWhitespace(c)) {
				return isRarityColor(active) ? active : null;
			}
		}
		return null;
	}

	/**
	 * Extracts the pet rarity colour from a raw text string containing inline
	 * {@code §x} or {@code &x} codes after {@code [Lvl N]}, or {@code null} if absent.
	 */
	public static ChatFormatting findInlineColorAfterLevel(String text) {
		if (text == null || text.isEmpty()) return null;
		String lower = text.toLowerCase(Locale.ROOT);
		int lvl = lower.indexOf("[lvl");
		if (lvl < 0) return null;
		int bracket = text.indexOf(']', lvl);
		if (bracket < 0) return null;
		return leadingInlineColor(text.substring(bracket + 1));
	}

	/**
	 * Ender Dragon drops only differ by colour in chat. Build the corresponding
	 * history/price name from the detected pet-name colour.
	 */
	public static String enderDragonName(ChatFormatting color) {
		Rarity rarity = from(color);
		if (rarity == Rarity.EPIC) return "Epic Ender Dragon";
		if (rarity == Rarity.LEGENDARY) return "Legendary Ender Dragon";
		return "Ender Dragon";
	}

	/** Removes a leading pet rarity word so config keys stay stable. */
	public static String configName(String itemName) {
		if (itemName == null) return "";
		return itemName.replaceFirst("(?i)^(?:very\\s+special|common|uncommon|rare|epic|legendary|divine|special)\\s+", "").trim();
	}

	private static ChatFormatting fromCode(char code) {
		return switch (Character.toLowerCase(code)) {
			case '0' -> ChatFormatting.BLACK;
			case '1' -> ChatFormatting.DARK_BLUE;
			case '2' -> ChatFormatting.DARK_GREEN;
			case '3' -> ChatFormatting.DARK_AQUA;
			case '4' -> ChatFormatting.DARK_RED;
			case '5' -> ChatFormatting.DARK_PURPLE;
			case '6' -> ChatFormatting.GOLD;
			case '7' -> ChatFormatting.GRAY;
			case '8' -> ChatFormatting.DARK_GRAY;
			case '9' -> ChatFormatting.BLUE;
			case 'a' -> ChatFormatting.GREEN;
			case 'b' -> ChatFormatting.AQUA;
			case 'c' -> ChatFormatting.RED;
			case 'd' -> ChatFormatting.LIGHT_PURPLE;
			case 'e' -> ChatFormatting.YELLOW;
			case 'f' -> ChatFormatting.WHITE;
			default -> null;
		};
	}
}
