package com.cointoss;

import java.util.ArrayList;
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

	/**
	 * "Miraculously.../Tragically..." follow-up lines are held for this long before
	 * deciding: if our own matching coinflip was detected around that moment the
	 * line is ours and stays hidden; otherwise it belongs to someone else and is
	 * posted back to chat. ~200ms (a few ticks) is imperceptible for other players.
	 */
	private static final long FOLLOWUP_HOLD_MS = 200L;
	/** Our own JACKPOT!/WOMP WOMP! line usually arrives just before its follow-up. */
	private static final long OWN_COIN_LOOKBACK_MS = 500L;
	private static final long OWN_COIN_MEMORY_MS = 10_000L;

	private record PendingAnnouncement(String command, long sendAt) {}
	private static final List<PendingAnnouncement> PENDING_ANNOUNCEMENTS = new ArrayList<>();

	/** A held "Miraculously.../Tragically..." line waiting to be classified. */
	private record PendingFollowup(boolean win, Component original, long receivedAt) {}
	private static final List<PendingFollowup> PENDING_FOLLOWUPS = new ArrayList<>();

	/**
	 * Corpse profit lines from popular SkyBlock mods are held briefly and hidden
	 * only if a coinflip animation is about to roll (so they cannot spoil the result).
	 */
	private static final long CORPSE_PROFIT_HOLD_MS = 400L;
	private record PendingCorpseProfit(Component original, long receivedAt) {}
	private static final List<PendingCorpseProfit> PENDING_CORPSE_PROFITS = new ArrayList<>();

	private static final Pattern SKYBLOCKER_CORPSE_PROFIT = Pattern.compile(
			"^\\[Skyblocker\\]\\s*Corpse Profit\\s*:.*$", Pattern.CASE_INSENSITIVE);
	private static final Pattern SKYHANNI_CORPSE_PROFIT = Pattern.compile(
			"^\\[SkyHanni\\]\\s*Profit for\\s+(?:Lapis|Umber|Tungsten|Vanguard)\\s+Corpse\\s*:.*$",
			Pattern.CASE_INSENSITIVE);

	/** A coinflip of ours that the mod accepted (animation queued). */
	private record OwnCoin(boolean win, long at) {}
	private static final List<OwnCoin> OWN_COINS = new ArrayList<>();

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

	/**
	 * One detected 50/50 result. Kept public so the overlay can replay it into chat.
	 * {@code color} is the resolved rarity colour (from the original chat line or the
	 * rarity table) so every place shows the exact same colour.
	 */
	public record Result(boolean win, String item, Component originalMessage, ChatFormatting color) {
	}

	public static void register() {
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			// Don't re-filter messages we are deliberately posting back to chat.
			if (replaying) {
				return true;
			}

			String plain = message.getString();

			// CRITICAL: IGNORE COMPLETELY all party/guild/officer chat messages.
			// No hide, no animation, no detection. This prevents infinite loops.
			if (isPartyGuildOfficerChat(plain) || isAllChatLevelLine(plain)) {
				return true;
			}

			// Hold the two rare-item follow-up lines locally:
			//   "Miraculously, this item was DOUBLED!"
			//   "Tragically, this item was DELETED!"
			// They are cancelled right away and queued; a few ticks later we decide:
			//  - our own matching coinflip was detected -> it was ours -> stay hidden
			//  - no matching coinflip -> it was someone else's -> replay it to chat
			if (Config.enabled && isFollowupCoinMessage(plain)) {
				boolean win = isMiraculouslyDoubledFollowup(plain);
				synchronized (PENDING_FOLLOWUPS) {
					PENDING_FOLLOWUPS.add(new PendingFollowup(win, message.copy(), System.currentTimeMillis()));
				}
				return false;
			}

			// Hide [Skyblocker]/[SkyHanni] corpse profit lines only while a coinflip
			// animation may roll; if no animation triggers they are replayed to chat.
			if (Config.enabled && isCorpseProfitMessage(plain)) {
				synchronized (PENDING_CORPSE_PROFITS) {
					PENDING_CORPSE_PROFITS.add(new PendingCorpseProfit(message.copy(), System.currentTimeMillis()));
				}
				return false;
			}

			// Ignore the exact message we replayed locally after landing (prevents re-trigger loop).
			if (isRecentlyReplayed(plain)) {
				return true;
			}

			if (!Config.enabled) {
				// No coinflip animation: record dragon drops and history straight from chat.
				recordUnanimatedMessage(plain, message, null);
				return true;
			}

			// Final hard stop before any coinflip detection.
			if (isPartyGuildOfficerChat(plain)) {
				return true;
			}

			if (matches(plain, LOSS_MARKER)) {
				String item = extractItemName(plain, LOSS_MARKER, message);
				if (!isKnownItem(item) || !Config.isItemEnabled(configKey(item))) {
					// Not animated: record dragon drops and history straight from chat.
					recordUnanimatedMessage(plain, message, item);
					return true;
				}
				CoinFlipOverlay.INSTANCE.markCoinDetected();
				queue(false, plain, LOSS_MARKER, message, item);
				return false;
			}

			if (matches(plain, WIN_MARKER)) {
				String item = extractItemName(plain, WIN_MARKER, message);
				if (!isKnownItem(item) || !Config.isItemEnabled(configKey(item))) {
					// Not animated: record dragon drops and history straight from chat.
					recordUnanimatedMessage(plain, message, item);
					return true;
				}
				CoinFlipOverlay.INSTANCE.markCoinDetected();
				queue(true, plain, WIN_MARKER, message, item);
				return false;
			}

			// Non-coin messages: still offer them to the dragon tracker.
			DragonProfitTracker.onChatCoinMessage(plain, message);

			return true;
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			flushPendingFollowups();
			flushIfReady();
			flushPendingCorpseProfits();
			flushAnnouncementsIfReady();
		});
	}

	/**
	 * Returns every queued/hidden message back to chat before clearing, so stopping
	 * the effects never swallows results that were already detected.
	 */
	public static void clearPending() {
		List<Component> toReplay = new ArrayList<>();
		synchronized (PENDING) {
			for (Result r : PENDING) {
				recordResult(r);
				if (r.originalMessage() != null) toReplay.add(r.originalMessage());
			}
			PENDING.clear();
			flushAt = 0L;
		}
		synchronized (PENDING_ANNOUNCEMENTS) {
			PENDING_ANNOUNCEMENTS.clear();
		}
		synchronized (OWN_COINS) {
			OWN_COINS.clear();
		}
		// Don't swallow other players' held follow-up lines when effects are stopped.
		synchronized (PENDING_FOLLOWUPS) {
			for (PendingFollowup f : PENDING_FOLLOWUPS) {
				if (f.original() != null) toReplay.add(f.original());
			}
			PENDING_FOLLOWUPS.clear();
		}
		synchronized (PENDING_CORPSE_PROFITS) {
			for (PendingCorpseProfit p : PENDING_CORPSE_PROFITS) {
				if (p.original() != null) toReplay.add(p.original());
			}
			PENDING_CORPSE_PROFITS.clear();
		}
		for (Component c : toReplay) replayToChat(c);
	}

	/** Records an own coinflip that the mod accepted for animation. */
	private static void markOwnCoin(boolean win) {
		long now = System.currentTimeMillis();
		synchronized (OWN_COINS) {
			OWN_COINS.removeIf(c -> now - c.at() > OWN_COIN_MEMORY_MS);
			OWN_COINS.add(new OwnCoin(win, now));
		}
	}

	/**
	 * Consumes a recent own coinflip of the same type ({@code win}) that matches
	 * the held follow-up. Returns true when the follow-up was ours.
	 */
	private static boolean consumeOwnCoin(boolean win, long followupAt) {
		long now = System.currentTimeMillis();
		synchronized (OWN_COINS) {
			OWN_COINS.removeIf(c -> now - c.at() > OWN_COIN_MEMORY_MS);
			for (int i = OWN_COINS.size() - 1; i >= 0; i--) {
				OwnCoin c = OWN_COINS.get(i);
				if (c.win() != win) continue;
				// Same tick/burst (either order): own coin may arrive just before or after.
				if (c.at() < followupAt - OWN_COIN_LOOKBACK_MS) continue;
				OWN_COINS.remove(i);
				return true;
			}
		}
		return false;
	}

	/**
	 * Decides held "Miraculously.../Tragically..." follow-ups:
	 * own ones are discarded (the animation already replaces them); everyone
	 * else's are posted back to chat (minimal delay).
	 */
	private static void flushPendingFollowups() {
		List<Component> toReplay = null;
		long now = System.currentTimeMillis();
		synchronized (PENDING_FOLLOWUPS) {
			if (PENDING_FOLLOWUPS.isEmpty()) return;
			for (int i = PENDING_FOLLOWUPS.size() - 1; i >= 0; i--) {
				PendingFollowup f = PENDING_FOLLOWUPS.get(i);
				if (now - f.receivedAt() > 5000L) {
					// Stale (e.g. world change / paused client): drop instead of dumping it later.
					PENDING_FOLLOWUPS.remove(i);
					continue;
				}
				if (now - f.receivedAt() < FOLLOWUP_HOLD_MS) continue;
				PENDING_FOLLOWUPS.remove(i);
				if (consumeOwnCoin(f.win(), f.receivedAt())) {
					continue; // ours: keep hidden
				}
				if (toReplay == null) toReplay = new ArrayList<>();
				toReplay.add(0, f.original()); // keep original chat order
			}
		}
		if (toReplay == null) return;
		for (Component c : toReplay) {
			replayToChat(c);
		}
	}

	/** Replays held corpse-profit lines unless a coinflip animation is rolling or near. */
	private static void flushPendingCorpseProfits() {
		List<Component> toReplay = null;
		long now = System.currentTimeMillis();
		synchronized (PENDING_CORPSE_PROFITS) {
			if (PENDING_CORPSE_PROFITS.isEmpty()) return;
			for (int i = PENDING_CORPSE_PROFITS.size() - 1; i >= 0; i--) {
				PendingCorpseProfit p = PENDING_CORPSE_PROFITS.get(i);
				if (now - p.receivedAt() > 5000L) {
					PENDING_CORPSE_PROFITS.remove(i);
					continue;
				}
				if (now - p.receivedAt() < CORPSE_PROFIT_HOLD_MS) continue;
				PENDING_CORPSE_PROFITS.remove(i);
				if (wouldSpoilCoinFlip()) continue;
				if (toReplay == null) toReplay = new ArrayList<>();
				toReplay.add(0, p.original());
			}
		}
		if (toReplay == null) return;
		for (Component c : toReplay) replayToChat(c);
	}

	/** True while a coinflip is animating, queued, or was just detected. */
	private static boolean wouldSpoilCoinFlip() {
		if (CoinFlipOverlay.INSTANCE.isBusy()) return true;
		if (CoinFlipOverlay.INSTANCE.isNearCoinEvent(2000L)) return true;
		synchronized (PENDING) {
			if (!PENDING.isEmpty()) return true;
		}
		long now = System.currentTimeMillis();
		synchronized (OWN_COINS) {
			for (OwnCoin c : OWN_COINS) {
				if (now - c.at() <= OWN_COIN_LOOKBACK_MS) return true;
			}
		}
		return false;
	}

	/** True for Skyblocker/SkyHanni corpse profit result lines. */
	static boolean isCorpseProfitMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormattingCodes(plain).replace('\u00A0', ' ').trim();
		if (s.isEmpty()) return false;
		return SKYBLOCKER_CORPSE_PROFIT.matcher(s).matches()
				|| SKYHANNI_CORPSE_PROFIT.matcher(s).matches();
	}

	private static boolean isKnownItem(String itemName) {
		return ItemCatalog.contains(baseName(itemName));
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
		String plain = ItemNames.unwrapEnchantedBook(itemName);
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

	/** Party/guild announcement name: Ender Dragon keeps its rarity prefix in uppercase. */
	static String announceItemName(String itemName) {
		if (itemName == null) return "item";
		String plain = ItemNames.unwrapEnchantedBook(itemName).trim();
		String lower = plain.toLowerCase(Locale.ROOT);
		if (lower.equals("epic ender dragon")) return "EPIC Ender Dragon";
		if (lower.equals("legendary ender dragon")) return "LEGENDARY Ender Dragon";
		return displayItemName(plain);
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
		String shownItem = announceItemName(item);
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
		out.append(Component.literal(announceItemName(item)).withStyle(itemColor));
		return out;
	}

	/**
	 * Picks the item rarity colour from the drop-category rarity table (the same
	 * colours shown in the Drops menu). Only items unknown to the table fall
	 * back to the colour Hypixel used in the original chat component.
	 */
	static ChatFormatting rarityColor(String itemName, Component original) {
		String base = baseName(itemName);
		ChatFormatting mapped = Rarity.knownColor(base);
		if (mapped != null) return mapped;

		// Unknown items: prefer the colour Hypixel used in the original component.
		ChatFormatting fromOriginal = findItemColor(original, base);
		if (fromOriginal != null && isColor(fromOriginal)) {
			return fromOriginal;
		}
		// For pets where the name segment was detected by level marker but item-name matching missed.
		ChatFormatting pet = findPetNameColor(original);
		if (pet != null && isColor(pet)) return pet;
		return Rarity.color(base);
	}

	/** All dragon fragments (Protector, Old, Wise, ..., Superior) are Epic. */
	private static boolean isDragonFragment(String itemName) {
		if (itemName == null) return false;
		String n = ItemNames.unwrapEnchantedBook(itemName).toLowerCase(Locale.ROOT);
		return n.contains("dragon fragment");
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
		if (t.equals(needle)) return true;
		// Segment with the item name plus a small suffix (punctuation, quantity...).
		if (t.contains(needle)) return t.length() <= needle.length() + 6;
		// Name split across sibling segments (e.g. "Shriveled " + "Wasp").
		return needle.contains(t) && t.length() >= 4;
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
		if (plain == null || marker == null) return false;
		String s = stripFormattingCodes(plain)
				.replace('\u00A0', ' ')
				.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
				.replaceAll("\\s+", " ")
				.trim()
				.toLowerCase(Locale.ROOT);
		return s.startsWith(marker.toLowerCase(Locale.ROOT));
	}

	/**
	 * HARD IGNORE for party/guild/officer chat.
	 * Prevents infinite loops when the mod sends /pc or /gc.
	 * Rule: if this is party/guild/officer chat, do NOTHING (no hide, no animation, no detection).
	 */
	private static boolean isPartyGuildOfficerChat(String plain) {
		if (plain == null || plain.isEmpty()) return false;
		// Every party/guild/officer marker below contains '>'; skip the regex work for normal chat.
		if (plain.indexOf('>') < 0) return false;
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

	private static String normalizeFollowup(String plain) {
		if (plain == null) return "";
		return stripFormattingCodes(plain)
				.toLowerCase(Locale.ROOT)
				.replace('\u00A0', ' ')
				.replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", "")
				.replaceAll("\\s+", " ")
				.trim();
	}

	private static String stripFormattingCodes(String text) {
		return text == null ? "" : text.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "");
	}

	/** "Miraculously, this item was DOUBLED!" (must start with a miraculously/miracle prefix). */
	static boolean isMiraculouslyDoubledFollowup(String plain) {
		String s = normalizeFollowup(plain);
		if (s.isEmpty()) return false;
		boolean miracle = s.startsWith("miraculously") || s.startsWith("miraculous") || s.startsWith("miracle");
		boolean doubled = s.contains("doubled") || s.contains("duplicated");
		return miracle && doubled;
	}

	/** "Tragically, this item was DELETED!" (must start with a tragically/tragic prefix). */
	static boolean isTragicallyDeletedFollowup(String plain) {
		String s = normalizeFollowup(plain);
		if (s.isEmpty()) return false;
		boolean tragic = s.startsWith("tragically") || s.startsWith("tragic") || s.startsWith("tragedy");
		boolean deleted = s.contains("deleted") || s.contains("deletion") || s.contains("was lost") || s.contains("lost");
		return tragic && deleted;
	}

	private static boolean isFollowupCoinMessage(String plain) {
		if (plain == null) return false;
		// Cheap keyword pre-check: most chat lines never touch the regex normalization below.
		String lower = plain.toLowerCase(Locale.ROOT);
		if (!lower.contains("miracul") && !lower.contains("miracle")
				&& !lower.contains("tragic") && !lower.contains("tragedy")) {
			return false;
		}
		return isMiraculouslyDoubledFollowup(plain) || isTragicallyDeletedFollowup(plain);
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
		// Resolve the rarity colour once, here, from the original chat line / rarity table.
		ChatFormatting itemColor = rarityColor(base, originalMessage);

		synchronized (PENDING) {
			// Only the first message of a burst starts the clock. Later bursts
			// are queued too: the overlay plays them one by one.
			if (PENDING.isEmpty()) {
				flushAt = System.currentTimeMillis() + GROUP_WINDOW_MS;
			}

			PENDING.add(new Result(win, item, originalMessage.copy(), itemColor));
		}
		// Remember this coinflip (type + timestamp) so its follow-up line is hidden.
		markOwnCoin(win);

		// History and Dragon Profit Tracker are recorded when the result lands
		// (CoinFlipOverlay.postCurrentMessage) or when a stopped result is replayed.
		LOGGER.info("50/50 detected: {} {}{}", win ? "DOUBLED" : "DELETED", base,
				quantity > 1 ? " x" + quantity : "");
	}

	/**
	 * Handles a WOMP WOMP!/JACKPOT! line that is not animated (item disabled,
	 * unknown to the catalog, or coinflip effects turned off): it still updates
	 * the local history and the Dragon Profit Tracker. Non-coin lines are only
	 * forwarded to the dragon tracker (e.g. {@code YOUNG DRAGON DOWN!}).
	 */
	static void recordUnanimatedMessage(String plain, Component original, String resolvedItem) {
		DragonProfitTracker.onChatCoinMessage(plain, original);
		boolean win;
		String marker;
		if (matches(plain, WIN_MARKER)) {
			win = true;
			marker = WIN_MARKER;
		} else if (matches(plain, LOSS_MARKER)) {
			win = false;
			marker = LOSS_MARKER;
		} else {
			return;
		}
		String item = resolvedItem != null ? resolvedItem : extractItemName(plain, marker, original);
		recordHistoryOnly(win, item, original);
	}

	private static void recordHistoryOnly(boolean win, String item, Component original) {
		if (item == null || item.isEmpty()) return;
		String base = baseName(item);
		if (base == null || base.isEmpty()) base = item;
		ChatFormatting color = rarityColor(item, original);
		CoinHistory.record(win, base, Rarity.argb(color, 1f));
	}

	/**
	 * Records a landed (or force-replayed) result in the local history and the
	 * Dragon Profit Tracker. Called once per result.
	 */
	static void recordResult(Result r) {
		if (r == null) return;
		if (r.item() != null && !r.item().isEmpty()) {
			String base = baseName(r.item());
			if (base == null || base.isEmpty()) base = r.item();
			ChatFormatting color = r.color() != null ? r.color() : Rarity.color(base);
			CoinHistory.record(r.win(), base, Rarity.argb(color, 1f));
		}
		DragonProfitTracker.recordResult(r);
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

		LOGGER.info("50/50 burst: {} result(s) queued", batch.size());
		CoinFlipOverlay.INSTANCE.enqueue(batch);
	}

	/**
	 * Turns "JACKPOT! You just DOUBLED a Hyperion" into "Hyperion".
	 * Also handles pets like "[Lvl 1] Enderman" / "[Lvl 1] Ender Dragon".
	 */
	static String extractItemName(String plain, String marker, Component originalMessage) {
		int markerIndex = plain.toLowerCase(Locale.ROOT).indexOf(marker.toLowerCase(Locale.ROOT));
		if (markerIndex < 0) return "item";
		String rest = plain.substring(markerIndex + marker.length()).trim();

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

		// Detect full pet/drop names BEFORE stripping rarity or " Pet": these are
		// distinct catalog entries ("Spirit Pet", "Guardian Pet", "Epic Combat EXP
		// Boost", "Epic Fishing EXP Boost", "Hazmat Enderman") and must not collapse
		// to "Spirit", "Guardian", "Combat EXP Boost" or "Enderman".
		String protectedName = protectedFullItemName(rest);
		if (protectedName != null) return protectedName;

		// Strip leading rarity words Hypixel may include for pets/items in chat
		rest = rest.replaceFirst("(?i)^(?:common|uncommon|rare|epic|legendary|mythic|divine|special|very\\s+special)\\s+", "").trim();
		protectedName = protectedFullItemName(rest);
		if (protectedName != null) return protectedName;

		// Generic: strip trailing " Pet" for pet drops so menu/history key stays clean.
		String withoutPet = rest;
		if (withoutPet.endsWith(" Pet")) {
			String noPet = withoutPet.substring(0, withoutPet.length() - 4).trim();
			if (!noPet.isEmpty()) withoutPet = noPet;
		}
		protectedName = protectedFullItemName(withoutPet);
		if (protectedName != null) return protectedName;

		// Normalize pet display names: keep menu/chat simple (no [Lvl], no rarity shown).
		String norm = baseName(withoutPet).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
		if (norm.equals("ender dragon") || norm.endsWith(" ender dragon")) {
			// Epic and Legendary look identical in plain chat; only the name colour differs.
			rest = PetRarity.enderDragonName(findPetNameColor(originalMessage));
		} else if (norm.equals("enderman")) {
			rest = "Enderman";
		} else if (norm.equals("bal")) {
			rest = "Bal";
		} else if (norm.equals("megalodon")) {
			rest = "Megalodon";
		} else if (norm.equals("hound")) {
			rest = "Hound";
		} else {
			rest = withoutPet;
		}

		// Enchanted books are always shown without the "Enchanted Book (...)" wrapper.
		rest = ItemNames.unwrapEnchantedBook(rest);

		return rest.isEmpty() ? "item" : rest;
	}

	/** Maps protected full names that must survive rarity/" Pet" cleanup untouched. */
	private static String protectedFullItemName(String value) {
		String norm = value == null ? "" : value.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
		if (norm.isEmpty()) return null;
		return switch (norm) {
			case "spirit pet" -> "Spirit Pet";
			case "guardian pet" -> "Guardian Pet";
			case "epic combat exp boost", "combat exp boost" -> "Epic Combat EXP Boost";
			case "epic fishing exp boost", "fishing exp boost" -> "Epic Fishing EXP Boost";
			case "hazmat enderman" -> "Hazmat Enderman";
			default -> null;
		};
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