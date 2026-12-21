package com.cointoss;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Intercepts the two result messages of the 50/50 gambler item, starts the
 * animation and hides the message from chat.
 *
 * <p>Hypixel can send several results in the same instant. All of them are
 * hidden, grouped in a short window, and then animated one by one. After each
 * coin lands, the original message is posted back to the local chat.
 *
 * <p>Everything happens on the client: the packet was already received, we only
 * stop it from being displayed.
 */
public final class ChatFilter {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);

	private static final String LOSS_MARKER = "WOMP WOMP!";
	private static final String WIN_MARKER = "JACKPOT!";

	/**
	 * Grouping window for messages that arrive in the same instant/tick burst.
	 * 0 = flush immediately (instant coinflip). We do NOT delay the first item.
	 */
	private static final long GROUP_WINDOW_MS = 0L;

	private record PendingAnnouncement(String command, long sendAt) {}
	private static final List<PendingAnnouncement> PENDING_ANNOUNCEMENTS = new ArrayList<>();

	private static final Pattern QUANTITY = Pattern.compile("(?i)\\sx(\\d{1,4})\\s*[.!]*$");

	/** "DOUBLED a " / "DELETED an " at the start of the item part. */
	private static final Pattern ACTION_PREFIX = Pattern.compile("(?i)(?:DOUBLED|DELETED)\\s+(?:an?\\s+)?");

	private static final List<Result> PENDING = new ArrayList<>();
	private static long flushAt;
	private static boolean replaying;
	// (No duplicate cooldown) - same item can legitimately appear again and should be shown.
	// Loop protection is handled by replaying/isRecentlyReplayed() for our own replayed messages.
	// Extra safety: ignore the exact message we just replayed locally.
	private static volatile String lastReplayedPlain = "";
	private static volatile long lastReplayedAt = 0L;

	private ChatFilter() {
	}

	/** One detected 50/50 result. Kept public so the overlay can replay it into chat. */
	public record Result(boolean win, String item, long price, Component originalMessage) {
	}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			// Don't re-filter messages we are deliberately posting back to chat.
			if (replaying) {
				return true;
			}

			String plain = message.getString();
			String lower = plain == null ? "" : plain.toLowerCase(Locale.ROOT).trim();
			String compact = lower.replaceAll("\\s+", " ").trim();
			String lowerStripped = compact.replaceAll("^[^a-z0-9]*", ""); // strip leading symbols/format remnants

			// CRITICAL: IGNORE COMPLETELY all party/guild/officer chat messages.
			// No hide, no animation, no detection. This prevents infinite loops.
			if (isPartyGuildOfficerChat(plain) || isAllChatLevelLine(plain)) {
				return true;
			}

			// Hide follow-up Hypixel messages for rare items only for the local user's own coin events.
			// Hypixel often sends this in the same tick; we use a short local window around our own
			// detected coinflip animation. Do NOT hide other players' messages.
			if (Config.enabled && isFollowupCoinMessage(plain)) {
				boolean ownEventWindow = CoinFlipOverlay.INSTANCE.isBusy() || CoinFlipOverlay.INSTANCE.isNearCoinEvent(4000L);
				boolean mentionsSelf = mentionsLocalPlayer(plain);
				if (ownEventWindow || mentionsSelf) {
					return false;
				}
			}

			// Ignore the exact message we replayed locally after landing (prevents re-trigger loop).
			if (isRecentlyReplayed(plain)) {
				return true;
			}

			if (!Config.enabled) {
				return true;
			}

			// Final hard stop before any coinflip detection.
			if (isPartyGuildOfficerChat(plain)) {
				return true;
			}

			if (matches(plain, LOSS_MARKER)) {
				String item = extractItemName(plain, LOSS_MARKER, message);
				if (!isKnownItem(item)) return true;
				if (!Config.isItemEnabled(configKey(item))) return true; // user disabled this drop
				CoinFlipOverlay.INSTANCE.markCoinDetected();
				queue(false, plain, LOSS_MARKER, message, item);
				return false;
			}

			if (matches(plain, WIN_MARKER)) {
				String item = extractItemName(plain, WIN_MARKER, message);
				if (!isKnownItem(item)) return true;
				if (!Config.isItemEnabled(configKey(item))) return true; // user disabled this drop
				CoinFlipOverlay.INSTANCE.markCoinDetected();
				queue(true, plain, WIN_MARKER, message, item);
				return false;
			}

			return true;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			flushIfReady();
			flushAnnouncementsIfReady();
		});
	}

	/** Clears any queued (not-yet-played) detected results. */
	public static void clearPending() {
		synchronized (PENDING) {
			PENDING.clear();
			flushAt = 0L;
		}
		synchronized (PENDING_ANNOUNCEMENTS) {
			PENDING_ANNOUNCEMENTS.clear();
		}
	}

	private static boolean isKnownItem(String itemName) {
		String baseName = baseName(itemName);
		// Allow animation for items present in the drops catalog (enabled/disabled handled separately),
		// and also for price-known items.
		return ItemCatalog.contains(baseName) || Prices.isKnown(baseName);
	}


	private static String baseName(String itemName) {
		int quantity = extractQuantity(itemName);
		if (quantity > 0) {
			return itemName.replaceAll("(?i)\\sx\\d{1,4}$", "").trim();
		}
		return itemName;
	}

	/** Keep Epic/Legendary Ender Dragon as separate Drops toggles; normalize other pets. */
	static String configKey(String itemName) {
		String base = baseName(itemName);
		String lower = base.toLowerCase(Locale.ROOT).trim();
		if (lower.equals("epic ender dragon") || lower.equals("legendary ender dragon")) {
			return base;
		}
		return PetRarity.configName(base);
	}

	/** Chat/overlay display name: Ender Dragon variants always display as "Ender Dragon". */
	static String displayItemName(String itemName) {
		if (itemName == null) return "item";
		String plain = Prices.unwrapEnchantedBook(itemName);
		String lower = plain.toLowerCase(Locale.ROOT).trim();
		if (lower.equals("epic ender dragon") || lower.equals("legendary ender dragon") || lower.equals("ender dragon")) {
			return "Ender Dragon";
		}
		return plain;
	}

	/** Posts the original hidden message back to local chat (client-side only). */
	public static void replayToChat(Component message) {
		Minecraft client = Minecraft.getInstance();

		if (client == null || client.gui == null || message == null) {
			return;
		}

		String plain = message.getString();
		boolean isCoinTossResult = matches(plain, LOSS_MARKER) || matches(plain, WIN_MARKER);
		// Keep original colors for non-coin-toss hidden messages (e.g. RARE DROP! Magic Find).
		Component out = isCoinTossResult ? colorize(message) : message.copy();
		lastReplayedPlain = out.getString();
		lastReplayedAt = System.currentTimeMillis();
		replaying = true;
		try {
			client.gui.chatListener().handleSystemMessage(out, false);
		} finally {
			replaying = false;
		}
	}

	/**
	 * Sends the result to party/guild chat (the ONLY server-bound action this mod takes,
	 * and only because the user requested it). No other packets are sent.
	 */
	public static void sendPartyResult(boolean win, String item) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.getConnection() == null || item == null || item.isEmpty()) {
			return;
		}
		String shownItem = displayItemName(item);
		String partyMsg = win
				? "pc JACKPOT! You just DOUBLED a " + shownItem
				: "pc WOMP WOMP! You just DELETED a " + shownItem;
		String guildMsg = win
				? "gc JACKPOT! You just DOUBLED a " + shownItem
				: "gc WOMP WOMP! You just DELETED a " + shownItem;

		boolean sentPartyNow = false;
		if (Config.partyAnnounce) {
			client.getConnection().sendCommand(partyMsg);
			sentPartyNow = true;
		}
		if (Config.guildAnnounce) {
			long delayMs = sentPartyNow ? 1000L : 0L; // 1s after party send when both enabled
			long sendAt = System.currentTimeMillis() + delayMs;
			synchronized (PENDING_ANNOUNCEMENTS) {
				PENDING_ANNOUNCEMENTS.add(new PendingAnnouncement(guildMsg, sendAt));
			}
		}
	}

	private static void flushAnnouncementsIfReady() {
		List<String> ready = null;
		long now = System.currentTimeMillis();
		synchronized (PENDING_ANNOUNCEMENTS) {
			if (PENDING_ANNOUNCEMENTS.isEmpty()) return;
			for (int i = PENDING_ANNOUNCEMENTS.size() - 1; i >= 0; i--) {
				PendingAnnouncement pa = PENDING_ANNOUNCEMENTS.get(i);
				if (now >= pa.sendAt()) {
					if (ready == null) ready = new ArrayList<>();
					ready.add(0, pa.command());
					PENDING_ANNOUNCEMENTS.remove(i);
				}
			}
		}
		if (ready == null) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.getConnection() == null) return;
		for (String cmd : ready) {
			client.getConnection().sendCommand(cmd);
		}
	}

	/**
	 * Rebuilds the result message with the requested colours:
	 * win  -> &a&lJACKPOT! &eYou just &a&lDOUBLED &ea <item rarity color>
	 * lose -> &c&lWOMP WOMP! &eYou just &c&lDELETED &ea <item rarity color>
	 */
	static Component colorize(Component original) {
		String plain = original.getString();
		boolean win = matches(plain, WIN_MARKER);
		String marker = win ? WIN_MARKER : LOSS_MARKER;
		String item = extractItemName(plain, marker, original);
		ChatFormatting itemColor = rarityColor(item, original);

		MutableComponent out = Component.empty();
		if (win) {
			out.append(Component.literal("JACKPOT!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal(" You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DOUBLED").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal(" a ").withStyle(ChatFormatting.YELLOW));
		} else {
			out.append(Component.literal("WOMP WOMP!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal(" You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DELETED").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal(" a ").withStyle(ChatFormatting.YELLOW));
		}
		out.append(Component.literal(displayItemName(item)).withStyle(itemColor));
		return out;
	}

	/**
	 * Picks the item rarity colour. Prefer the colour Hypixel used in the original
	 * component; fall back to a name-based map (wiki-informed for common items).
	 */
	static ChatFormatting rarityColor(String itemName, Component original) {
		ChatFormatting fromOriginal = findItemColor(original, itemName);
		if (fromOriginal != null && isColor(fromOriginal)) {
			return fromOriginal;
		}
		// For pets where the name segment was detected by level marker but item-name matching missed.
		ChatFormatting pet = findPetNameColor(original);
		if (pet != null && isColor(pet)) return pet;
		return Rarity.color(itemName);
	}

	private static ChatFormatting findItemColor(Component original, String itemName) {
		String needle = itemName == null ? "" : itemName.toLowerCase(Locale.ROOT).trim();
		if (needle.isEmpty() || original == null) return null;
		final ChatFormatting[] found = new ChatFormatting[1];
		original.visit((Style style, String text) -> {
			if (found[0] != null) return java.util.Optional.empty();
			if (text == null) return java.util.Optional.empty();
			String lower = text.toLowerCase(Locale.ROOT).trim();
			if (lower.isEmpty()) return java.util.Optional.empty();
			// The item name segment in Hypixel messages is usually the item text.
			if (lower.contains(needle) || (needle.contains(lower) && lower.length() > 3)) {
				ChatFormatting fmt = colorFromStyle(style);
				if (fmt != null && isColor(fmt)) {
					// Avoid template keyword colors when they are not the actual item segment.
					boolean template = (fmt == ChatFormatting.YELLOW || fmt == ChatFormatting.GREEN || fmt == ChatFormatting.RED || fmt == ChatFormatting.WHITE)
							&& !looksLikeItemSegment(lower, needle);
					if (!template) {
						found[0] = fmt;
						return java.util.Optional.empty();
					}
				}
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		return found[0];
	}

	private static boolean looksLikeItemSegment(String lowerText, String needle) {
		if (lowerText == null || needle == null) return false;
		String t = lowerText.trim();
		if (t.isEmpty() || needle.isEmpty()) return false;
		// Exact/contains item name is a strong signal.
		if (t.contains(needle) || needle.contains(t)) return true;
		return false;
	}

	private static ChatFormatting colorFromStyle(Style style) {
		if (style == null || style.getColor() == null) return null;
		String name = style.getColor().serialize(); // e.g. "light_purple" or "#FF55FF"
		if (name == null) return null;
		ChatFormatting byName = bySerializedName(name);
		if (byName != null) return byName;
		if (name.startsWith("#") && name.length() == 7) {
			try {
				int rgb = Integer.parseInt(name.substring(1), 16);
				return nearestColor(rgb);
			} catch (NumberFormatException ignored) {
			}
		}
		return null;
	}

	private static boolean isColor(ChatFormatting f) {
		if (f == null) return false;
		return switch (f) {
			case BLACK, DARK_BLUE, DARK_GREEN, DARK_AQUA, DARK_RED, DARK_PURPLE, GOLD,
					GRAY, DARK_GRAY, BLUE, GREEN, AQUA, RED, LIGHT_PURPLE, YELLOW, WHITE -> true;
			default -> false;
		};
	}

	private static ChatFormatting bySerializedName(String name) {
		String n = name.toLowerCase(Locale.ROOT);
		return switch (n) {
			case "black" -> ChatFormatting.BLACK;
			case "dark_blue" -> ChatFormatting.DARK_BLUE;
			case "dark_green" -> ChatFormatting.DARK_GREEN;
			case "dark_aqua" -> ChatFormatting.DARK_AQUA;
			case "dark_red" -> ChatFormatting.DARK_RED;
			case "dark_purple" -> ChatFormatting.DARK_PURPLE;
			case "gold" -> ChatFormatting.GOLD;
			case "gray", "grey" -> ChatFormatting.GRAY;
			case "dark_gray", "dark_grey" -> ChatFormatting.DARK_GRAY;
			case "blue" -> ChatFormatting.BLUE;
			case "green" -> ChatFormatting.GREEN;
			case "aqua" -> ChatFormatting.AQUA;
			case "red" -> ChatFormatting.RED;
			case "light_purple" -> ChatFormatting.LIGHT_PURPLE;
			case "yellow" -> ChatFormatting.YELLOW;
			case "white" -> ChatFormatting.WHITE;
			default -> null;
		};
	}

	private static ChatFormatting nearestColor(int rgb) {
		ChatFormatting best = ChatFormatting.WHITE;
		int bestDist = Integer.MAX_VALUE;
		for (ChatFormatting f : ChatFormatting.values()) {
			if (!isColor(f)) continue;
			Integer c = colorValue(f);
			if (c == null) continue;
			int dr = ((c >> 16) & 0xFF) - ((rgb >> 16) & 0xFF);
			int dg = ((c >> 8) & 0xFF) - ((rgb >> 8) & 0xFF);
			int db = (c & 0xFF) - (rgb & 0xFF);
			int dist = dr * dr + dg * dg + db * db;
			if (dist < bestDist) { bestDist = dist; best = f; }
		}
		return best;
	}

	private static Integer colorValue(ChatFormatting f) {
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

	private static boolean matches(String plain, String marker) {
		return plain != null && plain.toLowerCase(Locale.ROOT).contains(marker.toLowerCase(Locale.ROOT));
	}

	/**
	 * HARD IGNORE for party/guild/officer chat.
	 * Prevents infinite loops when the mod sends /pc or /gc.
	 * Rule: if this is party/guild/officer chat, do NOTHING (no hide, no animation, no detection).
	 */
	private static boolean isPartyGuildOfficerChat(String plain) {
		if (plain == null || plain.isEmpty()) return false;
		// Normalize whitespace and case; keep '>' because Hypixel uses "Party >"
		String s = plain.toLowerCase(Locale.ROOT).replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
		String stripped = s.replaceAll("^[^a-z0-9]*", "");

		// Any message that is/contains party chat marker must be ignored completely.
		if (containsPartyGuildOfficerMarker(s) || containsPartyGuildOfficerMarker(stripped)) return true;

		// Extra explicit guard for the exact loop case:
		// "Party > [MVP+] Name: JACKPOT!/WOMP WOMP! You just DOUBLED/DELETED a <item>"
		// (with or without trailing !)
		boolean hasCoinToss = s.contains("jackpot!") && s.contains("doubled a");
		boolean hasWomp = s.contains("womp womp!") && s.contains("deleted a");
		if ((hasCoinToss || hasWomp) && (s.contains("party") && s.contains(">"))) {
			return true;
		}
		return false;
	}

	private static boolean containsPartyGuildOfficerMarker(String s) {
		if (s == null || s.isEmpty()) return false;
		// Direct starts (most common)
		if (s.startsWith("party >") || s.startsWith("party>") || s.startsWith("p >") || s.startsWith("p>")) return true;
		if (s.startsWith("guild >") || s.startsWith("guild>") || s.startsWith("g >") || s.startsWith("g>")) return true;
		if (s.startsWith("officer >") || s.startsWith("officer>") || s.startsWith("o >") || s.startsWith("o>")) return true;
		// Anywhere in line (some clients/prefixes)
		if (s.contains("party >") || s.contains("party>")) return true;
		if (s.contains("guild >") || s.contains("guild>")) return true;
		if (s.contains("officer >") || s.contains("officer>")) return true;
		// Fallback: "Party" followed by ">" after colon-like rank/name forms
		if (s.matches("^party\\s*>.*")) return true;
		return false;
	}

	/**
	 * Public/all chat lines start with a SkyBlock level like "[607] ...: message".
	 * These are other players' messages and must never trigger the coin toss.
	 */
	private static boolean isAllChatLevelLine(String plain) {
		if (plain == null) return false;
		String s = plain.trim();
		if (s.isEmpty()) return false;
		// Common: "[123] Name: ..." or "[123] Ã¢Å“Â¨ ... Name: ..."
		if (s.startsWith("[") && s.length() > 2) {
			int end = s.indexOf(']');
			if (end > 1 && end <= 6) {
				boolean digits = true;
				for (int i = 1; i < end; i++) {
					if (!Character.isDigit(s.charAt(i))) { digits = false; break; }
				}
				if (digits) return true;
			}
		}
		return false;
	}

	private static boolean isFollowupCoinMessage(String plain) {
		if (plain == null) return false;
		String s = plain.toLowerCase(Locale.ROOT).replace('\u00A0', ' ').replaceAll("\\s+", " ").trim();
		if (s.isEmpty()) return false;
		// Hypixel follow-up lines after a doubled/deleted rare item.
		// Examples seen: "Miraculously, this item was DOUBLED!" / "Tragically, this item was DELETED!"
		// Be tolerant to punctuation/casing/wording variants.
		boolean hasDoubled = s.contains("doubled");
		boolean hasDeleted = s.contains("deleted") || s.contains("was lost") || s.contains("lost");
		boolean miraculously = s.contains("miraculously") || s.contains("miracle");
		boolean tragically = s.contains("tragically") || s.contains("traged");
		boolean doubled = miraculously && hasDoubled;
		boolean deleted = tragically && (hasDeleted || s.contains("deleted"));
		// Also catch direct "this item was doubled/deleted" followups.
		boolean genericDoubled = s.contains("this item") && hasDoubled && s.contains("miracul");
		boolean genericDeleted = s.contains("this item") && s.contains("deleted") && s.contains("tragic");
		return doubled || deleted || genericDoubled || genericDeleted;
	}

	private static boolean mentionsLocalPlayer(String plain) {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc == null || mc.getUser() == null) return false;
			String name = mc.getUser().getName();
			if (name == null) return false;
			name = name.trim();
			if (name.length() < 3) return false;
			String hay = plain == null ? "" : plain.toLowerCase(Locale.ROOT);
			return hay.contains(name.toLowerCase(Locale.ROOT));
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static boolean isRecentlyReplayed(String plain) {
		if (plain == null) return false;
		String p = plain.trim();
		if (p.isEmpty()) return false;
		long now = System.currentTimeMillis();
		// small window to catch immediate re-display/echo paths
		return p.equals(lastReplayedPlain) && (now - lastReplayedAt) < 3000L;
	}

	private static void queue(boolean win, String plain, String marker, Component originalMessage, String resolvedItem) {
		String item = resolvedItem != null ? resolvedItem : extractItemName(plain, marker, originalMessage);
		int quantity = extractQuantity(item);
		String base = baseName(item);
		long price = Prices.of(base) * Math.max(1, quantity);

		synchronized (PENDING) {
			// Only the first message of a burst starts the clock. Later bursts
			// are queued too: the overlay plays them one by one.
			if (PENDING.isEmpty()) {
				flushAt = System.currentTimeMillis() + GROUP_WINDOW_MS;
			}

			PENDING.add(new Result(win, item, price, originalMessage.copy()));
		}

		// Save it in the local history right away (colour taken from chat when available).
		CoinHistory.record(win, base, Rarity.argb(rarityColor(base, originalMessage), 1f));

		LOGGER.info("50/50 detected: {} {}{} (price {})", win ? "DOUBLED" : "DELETED", base,
				quantity > 1 ? " x" + quantity : "", price);
	}

	private static void flushIfReady() {
		List<Result> batch;

		synchronized (PENDING) {
			if (PENDING.isEmpty() || System.currentTimeMillis() < flushAt) {
				return;
			}

			batch = new ArrayList<>(PENDING);
			PENDING.clear();
		}

		// Most expensive first, but every result is still shown.
		batch.sort(Comparator
				.comparingLong(Result::price).reversed()
				.thenComparing(Result::win, Comparator.reverseOrder()));

		LOGGER.info("50/50 burst: {} result(s) queued", batch.size());
		CoinFlipOverlay.INSTANCE.enqueue(batch);
	}

	/**
	 * Turns "JACKPOT! You just DOUBLED a Hyperion" into "Hyperion".
	 * Also handles pets like "[Lvl 1] Enderman" / "[Lvl 1] Ender Dragon".
	 */
	static String extractItemName(String plain, String marker, Component originalMessage) {
		String rest = plain.substring(plain.indexOf(marker) + marker.length()).trim();

		// Remove "You just DOUBLED a" / "You just DELETED an" without relying
		// on the article, so names that contain " a " (Fire in a Bottle) work.
		Matcher prefix = ACTION_PREFIX.matcher(rest);

		if (prefix.find()) {
			rest = rest.substring(prefix.end());
		} else {
			rest = rest.replaceFirst("(?i)^(?:a|an)\\s+", "");
		}

		rest = rest.replaceAll("[\\.!]+$", "").trim();
		// Strip inline §x / &x colour codes before parsing level/name (originalMessage keeps them for colour detection).
		rest = rest.replaceAll("[\u00A7&][0-9a-fA-Fk-oK-OrR]", "").trim();
		// Strip pet level prefix: "[Lvl 1] Enderman" / "[Lvl 100] Legendary Bal"
		rest = rest.replaceFirst("(?i)^\\[\\s*lvl\\s*\\d+\\s*\\]\\s*", "").trim();
		// Strip leading rarity words Hypixel may include for pets/items in chat
		rest = rest.replaceFirst("(?i)^(?:common|uncommon|rare|epic|legendary|mythic|divine|special|very\\s+special)\\s+", "").trim();

		// Normalize pet display names: keep menu/chat simple (no [Lvl], no rarity shown).
		String norm = baseName(rest).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
		if (norm.equals("ender dragon") || norm.endsWith(" ender dragon")) {
			// Epic and Legendary look identical in plain chat; only the name colour differs.
			rest = PetRarity.enderDragonName(findPetNameColor(originalMessage));
		}
		if (norm.equals("enderman") || norm.endsWith(" enderman")) rest = "Enderman";
		if (norm.equals("bal") || norm.endsWith(" bal")) rest = "Bal";
		if (norm.equals("megalodon pet") || norm.equals("megalodon") || norm.endsWith(" megalodon")) rest = "Megalodon";
		if (norm.equals("hound pet") || norm.equals("hound") || norm.endsWith(" hound")) rest = "Hound";
		// Generic: strip trailing " Pet" for pet drops so menu/history key stays clean.
		if (rest.endsWith(" Pet")) {
			String noPet = rest.substring(0, rest.length() - 4).trim();
			if (!noPet.isEmpty()) rest = noPet;
		}

		// Enchanted books are always shown without the "Enchanted Book (...)" wrapper.
		rest = Prices.unwrapEnchantedBook(rest);

		return rest.isEmpty() ? "item" : rest;
	}

	/**
	 * Finds the color of the pet name segment in the original chat component.
	 * Looks for the text that appears after "[Lvl N]" and reads its inline
	 * ({@code §}/{@code &}) or style color.
	 */
	static ChatFormatting findPetNameColor(Component original) {
		if (original == null) return null;
		final ChatFormatting[] found = new ChatFormatting[1];
		final boolean[] afterLvl = new boolean[1];
		original.visit((Style style, String text) -> {
			if (found[0] != null) return java.util.Optional.empty();
			if (text == null) return java.util.Optional.empty();
			String lower = text.toLowerCase(Locale.ROOT);
			if (!afterLvl[0]) {
				// Detect the "[Lvl ...]" marker; the name usually follows in this or next segment.
				if (lower.contains("[lvl")) {
					afterLvl[0] = true;
					// Some messages may include name in same segment after ']'
					int idx = lower.lastIndexOf(']');
					if (idx >= 0 && idx + 1 < text.length()) {
						String tail = text.substring(idx + 1).trim();
						if (!tail.isEmpty()) {
							ChatFormatting inline = PetRarity.leadingInlineColor(tail);
							if (inline != null) {
								found[0] = inline;
							} else {
								ChatFormatting fmt = colorFromStyle(style);
								if (PetRarity.isRarityColor(fmt)) { found[0] = fmt; }
							}
						}
					}
				}
				return java.util.Optional.empty();
			}
			String trimmed = text.trim();
			if (trimmed.isEmpty()) return java.util.Optional.empty();
			// Skip lingering bracket/punctuation pieces
			if (trimmed.equals("]")) return java.util.Optional.empty();
			ChatFormatting inline = PetRarity.leadingInlineColor(trimmed);
			if (inline != null) {
				found[0] = inline;
				return java.util.Optional.empty();
			}
			ChatFormatting fmt = colorFromStyle(style);
			if (PetRarity.isRarityColor(fmt)) {
				found[0] = fmt;
			}
			return java.util.Optional.empty();
		}, Style.EMPTY);
		// Fallback for raw inline §/& colour codes spanning multiple segments.
		if (found[0] == null) {
			found[0] = PetRarity.findInlineColorAfterLevel(original.getString());
		}
		// Fallback: using the color of the visible item-name text also works for
		// components where [Lvl N] and the name are merged in one styled segment.
		if (found[0] == null) {
			original.visit((Style style, String text) -> {
				if (found[0] != null) return java.util.Optional.empty();
				if (text == null) return java.util.Optional.empty();
				String lower = text.toLowerCase(Locale.ROOT).trim();
				if (!lower.contains("lvl") && (lower.contains("dragon") || lower.contains("pet") || lower.contains("enderman")
						|| lower.contains("bal") || lower.contains("megalodon") || lower.contains("hound") || lower.contains("scatha"))) {
					ChatFormatting fmt = colorFromStyle(style);
					if (PetRarity.isRarityColor(fmt)) found[0] = fmt;
				}
				return java.util.Optional.empty();
			}, Style.EMPTY);
		}
		return found[0];
	}

	/**
	 * Builds a simulated Hypixel coin-toss chat message with proper Minecraft colours
	 * and feeds it through the real ALLOW_GAME chat listener for easy in-game testing.
	 */
	public static void sendTestMessage(Component message) {
		if (message == null) return;
		boolean show = ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(message, false);
		if (show) {
			Minecraft client = Minecraft.getInstance();
			if (client != null && client.gui != null) {
				client.gui.chatListener().handleSystemMessage(message, false);
			}
		}
	}

	/** Builds a coloured test message for a pet or item coin-toss result. */
	public static Component buildTestMessage(boolean win, String itemName, ChatFormatting itemColor, boolean withPetLevel) {
		MutableComponent out = Component.empty();
		if (win) {
			out.append(Component.literal("JACKPOT!").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal(" You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DOUBLED").withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD));
			out.append(Component.literal(" a ").withStyle(ChatFormatting.YELLOW));
		} else {
			out.append(Component.literal("WOMP WOMP!").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal(" You just ").withStyle(ChatFormatting.YELLOW));
			out.append(Component.literal("DELETED").withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
			out.append(Component.literal(" a ").withStyle(ChatFormatting.YELLOW));
		}
		if (withPetLevel) {
			out.append(Component.literal("[Lvl 1] ").withStyle(ChatFormatting.DARK_GRAY));
		}
		out.append(Component.literal(itemName).withStyle(itemColor));
		return out;
	}

	private static int extractQuantity(String item) {
		Matcher matcher = QUANTITY.matcher(item);

		if (matcher.find()) {
			try {
				return Integer.parseInt(matcher.group(1));
			} catch (NumberFormatException ignored) {
				return 0;
			}
		}

		return 0;
	}
}