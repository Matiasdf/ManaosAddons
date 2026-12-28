package com.cointoss;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Mineshaft / Vanguard party helper.
 *
 * <p>When a Vanguard entry line appears in chat
 * ({@code [SkyHanni] You entered a Vanguard mineshaft!} or
 * {@code [SkyOcean] Corpse Keys | 1V (...)}), the client sends the guild
 * announcement and invites players who ask for an invite in guild chat by typing
 * exactly {@code !inv}, up to the configurable amount (1, 2 or 3 players).
 *
 * <p>Every {@code entered Glacite Mineshafts} chat line also starts the movable
 * 30-second Mineshaft cooldown text HUD.
 *
 * <p>A second Vanguard line arriving within 15 seconds of an announcement does
 * not send it again.
 *
 * <p>If the last 30 chat lines (and last 30 seconds) contain a party join
 * ({@code You have joined ... party!}) or another miner's mineshaft entry
 * ({@code user entered the mineshaft!}, ignoring our own name), the announcement
 * is not sent. A {@code Party Leader, [rank] user, summoned you to their server.}
 * line also suppresses the mechanic for a minute.
 */
public final class VanguardParty {
	private static final long WINDOW_MS = 50_000L;
	private static final long INVITE_DELAY_MS = 1000L;
	private static final long INVITE_COOLDOWN_MS = 2000L;
	private static final long DETECT_DEBOUNCE_MS = 1000L;
	private static final long SUMMON_SUPPRESS_MS = 60_000L;
	private static final long SCOREBOARD_CHECK_MS = 1500L;
	private static final long ANNOUNCE_COOLDOWN_MS = 15_000L;
	private static final long SUPPRESSION_WINDOW_MS = 30_000L;
	private static final int RECENT_CHAT_LINES = 30;
	private static final String DEFAULT_BRIDGE_BOT = "Kalihmortime";

	/** Another player entered the mineshaft; used as a suppression signal, not a trigger. */
	private static final Pattern OTHER_MINER_ENTERED = Pattern.compile(
			"^(?:\\S+\\s+)?([A-Za-z0-9_]{1,16})\\s+entered the mineshaft!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern VANGUARD_ENTERED = Pattern.compile(
			"^(?:\\[[^\\]]+\\]\\s*)?(?:You\\s+)?(?:have\\s+)?entered\\s+a\\s+vanguard mineshaft!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern SKYOCEAN_ENTERED = Pattern.compile(
			"^\\[SkyOcean\\]\\s+Corpse Keys\\s*\\|\\s*1V(?:\\s*\\([^)]*\\))?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern GLACITE_ENTERED = Pattern.compile(
			"^(?:[^A-Za-z0-9\\[]*)(?:\\[[^\\]]*\\]\\s*)?(?:\\([^)]*\\)\\s*)?(?:[A-Za-z0-9_]{1,16}\\s+)?entered\\s+Glacite\\s+Mineshafts!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTY_SUMMON = Pattern.compile(
			"^Party Leader,\\s*(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{1,16})\\s*,\\s*summoned you to their server\\.?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTY_INVITE = Pattern.compile(
			"^(?:\\[[^\\]]*\\]\\s*)*\\(?[A-Za-z0-9_]{1,16}\\)?\\s+has invited you to join their party!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTY_INVITE_ACCEPT = Pattern.compile(
			"^You have 60 seconds to accept\\.?\\s*Click here to join!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern PARTY_JOINED = Pattern.compile(
			"^You have joined (?:\\[[^\\]]*\\]\\s*)*\\(?[A-Za-z0-9_]{1,16}\\)?['\u2019]s party!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern CHAT_LINE = Pattern.compile(
			"^(?:Guild|Party|Officer)\\s*>\\s*(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{1,16})(?:\\s*\\[[^\\]]*\\])*\\s*:\\s*(.*)$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern BRIDGE_MESSAGE = Pattern.compile(
			"^\\[\\d{1,4}\\]\\s*(?:\\[[^\\]]*\\]\\s*)*\\(?([A-Za-z0-9_]{1,16})\\)?\\s*(?:\u00BB|>>)\\s*(.*)$");

	private record PendingInvite(String name, long sendAt) {}
	private record RecentLine(String text, long at) {}

	private static final List<PendingInvite> PENDING = new ArrayList<>();
	private static final Set<String> INVITED = new HashSet<>();
	private static final ArrayDeque<RecentLine> RECENT = new ArrayDeque<>();
	private static volatile long windowEndMs = 0L;
	private static volatile long lastMineshaftMs = 0L;
	private static volatile long lastAnnounceMs = 0L;
	private static volatile long pendingMineshaftUntilMs = 0L;
	private static volatile long summonSuppressUntilMs = 0L;
	private static volatile long lastInviteSentMs = 0L;
	private static int invitesSent = 0;

	private VanguardParty() {}

	public static void register() {
		MineshaftHud.register();
		// Player chat: can request an invite, but can NEVER trigger the mineshaft detection.
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, chatType, timestamp) ->
				onPlayerChat(message == null ? "" : message.getString()));
		// Server/system chat: mineshaft entry and party summon notices.
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay) return; // action bar text is not a chat line
			onServerMessage(message == null ? "" : message.getString());
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> onDisconnect());
	}

	private static void onPlayerChat(String raw) {
		if (raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (isGlaciteMineshaftEntryMessage(plain)) {
			MineshaftHud.startAt(System.currentTimeMillis());
		}
		if (!Config.vanguardEnabled) return;
		rememberLine(plain);
		if (handlePartySuppression(plain)) return;
		if (handleSummon(plain)) return;
		if (isVanguardTriggerMessage(plain)) {
			onVanguardEntered();
			return;
		}
		if (looksLikeAnnouncement(plain)) return;
		handleGuildRequest(plain);
	}

	private static void onServerMessage(String raw) {
		if (raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;

		if (isGlaciteMineshaftEntryMessage(plain)) {
			MineshaftHud.startAt(System.currentTimeMillis());
		}
		if (!Config.vanguardEnabled) return;

		rememberLine(plain);

		if (handlePartySuppression(plain)) return;
		if (handleSummon(plain)) return;

		if (isVanguardTriggerMessage(plain)) {
			onVanguardEntered();
			return;
		}

		// Ignore our own announcement echoed in guild chat.
		if (looksLikeAnnouncement(plain)) return;

		handleGuildRequest(plain);
	}

	/** Cancels the pending flow when joining someone's party (the 30-line history itself stays as the suppression signal). */
	private static boolean handlePartySuppression(String plain) {
		if (isPartyJoinedMessage(plain)) {
			clearFlow();
			return true;
		}
		if (!isPartyInviteMessage(plain)) return false;
		suppressFlow(System.currentTimeMillis());
		return true;
	}

	/** Remembers a party summon so the Vanguard mechanic is ignored for the next minute. */
	private static boolean handleSummon(String plain) {
		if (!isPartySummonMessage(plain)) return false;
		suppressFlow(System.currentTimeMillis());
		return true;
	}

	/** Suppresses the whole Vanguard flow: no guild announcement and no queued/auto invites. */
	private static void suppressFlow(long now) {
		synchronized (VanguardParty.class) {
			long until = now + SUMMON_SUPPRESS_MS;
			if (until > summonSuppressUntilMs) summonSuppressUntilMs = until;
		}
		clearFlow();
	}

	private static void clearFlow() {
		synchronized (VanguardParty.class) {
			pendingMineshaftUntilMs = 0L;
			windowEndMs = 0L;
			PENDING.clear();
			INVITED.clear();
			invitesSent = 0;
			lastInviteSentMs = 0L;
		}
	}

	/** Clears every pending invitation/flow when leaving the server/world. */
	static void onDisconnect() {
		clearFlow();
		synchronized (VanguardParty.class) {
			RECENT.clear();
			lastMineshaftMs = 0L;
			lastAnnounceMs = 0L;
			summonSuppressUntilMs = 0L;
		}
		MineshaftHud.reset();
	}

	private static void onVanguardEntered() {
		long now = System.currentTimeMillis();
		if (now < summonSuppressUntilMs) return; // summoned by party leader recently: do nothing
		if (hasRecentSuppressionMarker()) return; // joined a party or someone else entered recently
		synchronized (VanguardParty.class) {
			pendingMineshaftUntilMs = now + SCOREBOARD_CHECK_MS;
		}
	}

	private static void processPendingMineshaft(Minecraft client, long now) {
		long pendingUntil = pendingMineshaftUntilMs;
		if (pendingUntil <= 0L) return;
		if (now < summonSuppressUntilMs || hasRecentSuppressionMarker()) {
			pendingMineshaftUntilMs = 0L;
			return;
		}
		// FAIR_1 / Mineshaft on the sidebar is only a bonus: it confirms right away, but is not required.
		if (isInFairOneLobby(client) || isInMineshaftScoreboard(client)) {
			pendingMineshaftUntilMs = 0L;
			triggerMineshaft(now);
			return;
		}
		if (now >= pendingUntil) {
			pendingMineshaftUntilMs = 0L;
			triggerMineshaft(now);
		}
	}

	/** Remembers the last chat lines so recent party joins or mineshaft entries can suppress the announcement. */
	private static void rememberLine(String plain) {
		rememberLineAt(plain, System.currentTimeMillis());
	}

	private static void rememberLineAt(String plain, long at) {
		synchronized (VanguardParty.class) {
			RECENT.addLast(new RecentLine(plain, at));
			while (RECENT.size() > RECENT_CHAT_LINES) RECENT.removeFirst();
		}
	}

	/** True when the last 30 chat lines (within 30 seconds) include a party join or another miner's entry. */
	static boolean hasRecentSuppressionMarker() {
		long now = System.currentTimeMillis();
		String ownName = ownPlayerName();
		synchronized (VanguardParty.class) {
			for (RecentLine line : RECENT) {
				if (now - line.at() > SUPPRESSION_WINDOW_MS) continue;
				if (isPartyJoinedMessage(line.text())) return true;
				if (isOtherMineshaftEntryFor(line.text(), ownName)) return true;
			}
		}
		return false;
	}

	private static String ownPlayerName() {
		try {
			Minecraft mc = Minecraft.getInstance();
			if (mc != null && mc.player != null && mc.player.getGameProfile() != null) {
				return mc.player.getGameProfile().name();
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static boolean isOtherMineshaftEntryFor(String plain, String ownName) {
		String miner = otherMineshaftEntryName(plain);
		if (miner == null) return false;
		if (ownName != null && !ownName.isEmpty() && miner.equalsIgnoreCase(ownName)) return false;
		return true;
	}

	private static String otherMineshaftEntryName(String plain) {
		if (plain == null) return null;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return null;
		Matcher m = OTHER_MINER_ENTERED.matcher(s);
		return m.matches() ? m.group(1) : null;
	}

	static void resetRecentForTests() {
		synchronized (VanguardParty.class) {
			RECENT.clear();
		}
	}

	static void rememberLineForTests(String plain) {
		rememberLineAtForTests(plain, System.currentTimeMillis());
	}

	static void rememberLineAtForTests(String plain, long at) {
		if (plain == null) return;
		String s = stripFormatting(plain);
		if (!s.isEmpty()) rememberLineAt(s, at);
	}

	private static void triggerMineshaft(long now) {
		if (now - lastMineshaftMs < DETECT_DEBOUNCE_MS) return;
		// Do not announce twice when SkyHanni and SkyOcean lines arrive apart, and do not reset the invite window.
		if (isAnnouncementCooldown(now, lastAnnounceMs)) return;
		lastMineshaftMs = now;
		lastAnnounceMs = now;

		synchronized (VanguardParty.class) {
			windowEndMs = now + WINDOW_MS;
			invitesSent = 0;
			lastInviteSentMs = 0L;
			PENDING.clear();
			INVITED.clear();
		}

		Minecraft client = Minecraft.getInstance();
		if (client != null && client.getConnection() != null) {
			client.getConnection().sendCommand(I18n.vanguardMessage());
		}
	}

	/** True while another guild announcement must be skipped to avoid duplicates. */
	static boolean isAnnouncementCooldown(long now, long lastAnnounceAt) {
		return lastAnnounceAt > 0L && now - lastAnnounceAt < ANNOUNCE_COOLDOWN_MS;
	}

	/** True when the sidebar scoreboard shows the {@code FAIR_1} Vanguard lobby (optional bonus). */
	static boolean isInFairOneLobby(Minecraft client) {
		return sidebarMatches(client, VanguardParty::mentionsFairOne);
	}

	/** True when the sidebar scoreboard mentions a mineshaft (optional bonus). */
	static boolean isInMineshaftScoreboard(Minecraft client) {
		return sidebarMatches(client, VanguardParty::mentionsMineshaft);
	}

	private static boolean sidebarMatches(Minecraft client, java.util.function.Predicate<String> match) {
		if (client == null || client.level == null) return false;
		Scoreboard scoreboard = client.level.getScoreboard();
		if (scoreboard == null) return false;
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) return false;
		if (matchesSidebarComponent(objective.getDisplayName(), match)) return true;
		if (matchesSidebarComponent(objective.getFormattedDisplayName(), match)) return true;
		try {
			for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
				if (entry == null || entry.isHidden()) continue;
				if (matchesSidebarComponent(entry.display(), match)) return true;
				if (entry.owner() != null && match.test(entry.owner())) return true;
				PlayerTeam team = entry.owner() == null ? null : scoreboard.getPlayerTeam(entry.owner());
				if (team != null) {
					if (matchesSidebarComponent(team.getPlayerPrefix(), match)) return true;
					if (matchesSidebarComponent(team.getPlayerSuffix(), match)) return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	private static boolean matchesSidebarComponent(Component component, java.util.function.Predicate<String> match) {
		return component != null && match.test(component.getString());
	}

	static boolean mentionsFairOne(String text) {
		if (text == null || text.isEmpty()) return false;
		String s = stripFormatting(text).toUpperCase(Locale.ROOT);
		return s.contains("FAIR_1") || s.contains("FAIR 1");
	}

	static boolean mentionsMineshaft(String text) {
		if (text == null || text.isEmpty()) return false;
		return stripFormatting(text).toLowerCase(Locale.ROOT).contains("mineshaft");
	}

	private static int maxInvites() {
		return Math.max(1, Math.min(3, Config.vanguardMaxInvites));
	}

	private static void handleGuildRequest(String plain) {
		if (!isGuildChatLine(plain)) return;
		String sender = extractSender(plain);
		String content = extractContent(plain);
		if (sender == null || content == null) return;

		Minecraft client = Minecraft.getInstance();
		if (client == null || client.player == null) return;
		String ownName = client.player.getGameProfile().name();
		if (ownName != null && ownName.equalsIgnoreCase(sender)) return;

		if (!isInviteRequest(content)) return;

		long now = System.currentTimeMillis();
		int limit = maxInvites();
		synchronized (VanguardParty.class) {
			if (now > windowEndMs) return;
			if (invitesSent >= limit) return;
			String key = sender.toLowerCase(Locale.ROOT);
			if (INVITED.contains(key)) return;
			// Reserve a slot immediately so at most limit people can be queued.
			if (invitesSent + PENDING.size() >= limit) return;
			INVITED.add(key);
			PENDING.add(new PendingInvite(sender, now + INVITE_DELAY_MS));
		}
	}

	private static boolean isGuildChatLine(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain).trim().toLowerCase(Locale.ROOT);
		return s.startsWith("guild >") || s.startsWith("guild>");
	}

	/** True while the 2-second cooldown after sending an invite is still active. */
	static boolean isInviteCooldownActive(long now, long lastInviteAt) {
		return lastInviteAt > 0L && now - lastInviteAt < INVITE_COOLDOWN_MS;
	}

	private static void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		processPendingMineshaft(client, now);

		String ready = null;
		int limit = maxInvites();
		synchronized (VanguardParty.class) {
			if (PENDING.isEmpty()) return;
			if (isInviteCooldownActive(now, lastInviteSentMs)) return;
			Iterator<PendingInvite> it = PENDING.iterator();
			while (it.hasNext()) {
				PendingInvite invite = it.next();
				if (now < invite.sendAt()) continue;
				it.remove();
				if (invitesSent >= limit) continue;
				ready = invite.name();
				invitesSent++;
				lastInviteSentMs = now;
				break; // one invite per 2-second cooldown window
			}
		}
		if (ready == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getConnection() == null) return;
		mc.getConnection().sendCommand("p " + ready);
	}

	/**
	 * Detects the Vanguard entry lines that trigger the mechanic, e.g.
	 * {@code [SkyHanni] You entered a Vanguard mineshaft!},
	 * {@code Entered a Vanguard mineshaft!} or
	 * {@code [SkyOcean] Corpse Keys | 1V (5 available)}.
	 * Guild/party/all-chat lines written by players never match because they
	 * carry a chat prefix.
	 */
	static boolean isVanguardTriggerMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return VANGUARD_ENTERED.matcher(s).matches()
				|| SKYOCEAN_ENTERED.matcher(s).matches();
	}

	/** True for the Glacite Mineshafts entry chat line (starts the 30s cooldown HUD). */
	static boolean isGlaciteMineshaftEntryMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return GLACITE_ENTERED.matcher(s).matches();
	}

	/**
	 * Detects another player's mineshaft entry, e.g.
	 * {@code ⛏ ManaosMan entered the mineshaft!}. This is used only to suppress
	 * the guild announcement when it appeared in the last 30 chat lines.
	 */
	static boolean isOtherMineshaftEntryMessage(String plain) {
		if (plain == null) return false;
		return otherMineshaftEntryName(plain) != null;
	}

	/** Any mineshaft entry signal (Vanguard trigger or another miner entry). */
	static boolean isMineshaftEntryMessage(String plain) {
		return isVanguardTriggerMessage(plain) || isOtherMineshaftEntryMessage(plain) || isGlaciteMineshaftEntryMessage(plain);
	}

	/**
	 * Detects the party warp notice, e.g.
	 * {@code Party Leader, [MVP+] zLuis, summoned you to their server.}
	 * The rank can be any rank (or absent).
	 */
	static boolean isPartySummonMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return PARTY_SUMMON.matcher(s).matches();
	}

	/**
	 * Detects a party invitation, e.g.
	 * {@code [MVP+] ManaosMan has invited you to join their party!} or
	 * {@code You have 60 seconds to accept. Click here to join!}.
	 */
	static boolean isPartyInviteMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return PARTY_INVITE.matcher(s).matches() || PARTY_INVITE_ACCEPT.matcher(s).matches();
	}

	/**
	 * Detects joining a party, e.g.
	 * {@code You have joined [MVP+] ManaosMan's party!}.
	 */
	static boolean isPartyJoinedMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return PARTY_JOINED.matcher(s).matches();
	}

	private static boolean looksLikeAnnouncement(String plain) {
		String s = plain.toLowerCase(Locale.ROOT);
		return s.contains("vanguard") && s.contains("!inv") && (s.contains("escribe") || s.contains("type"));
	}

	private static String configuredBridgeBot() {
		String bot = Config.bridgeBotName;
		if (bot == null || bot.isBlank()) return DEFAULT_BRIDGE_BOT;
		return bot.trim();
	}

	/** Extracts the player name from a Guild/Party/Officer chat line. */
	static String extractSender(String plain) {
		if (plain == null) return null;
		Matcher m = CHAT_LINE.matcher(stripFormatting(plain).trim());
		if (!m.matches()) return null;
		String sender = m.group(1);
		String content = m.group(2).trim();
		if (configuredBridgeBot().equalsIgnoreCase(sender)) {
			Matcher b = BRIDGE_MESSAGE.matcher(content);
			return b.matches() ? b.group(1) : null;
		}
		return sender;
	}

	/** Extracts the message text after the sender's colon. */
	static String extractContent(String plain) {
		if (plain == null) return null;
		Matcher m = CHAT_LINE.matcher(stripFormatting(plain).trim());
		if (!m.matches()) return null;
		String sender = m.group(1);
		String content = m.group(2).trim();
		if (configuredBridgeBot().equalsIgnoreCase(sender)) {
			Matcher b = BRIDGE_MESSAGE.matcher(content);
			return b.matches() ? b.group(2).trim() : null;
		}
		return content;
	}

	/**
	 * True only when the message is exactly {@code !inv} (case-insensitive,
	 * surrounding whitespace ignored). Ordinary "inv", "invita", "yo" or "me"
	 * messages are deliberately ignored.
	 */
	static boolean isInviteRequest(String message) {
		if (message == null) return false;
		String s = stripFormatting(message).trim();
		if (s.isEmpty()) return false;
		return s.equalsIgnoreCase("!inv");
	}

	private static String stripFormatting(String value) {
		if (value == null) return "";
		return value
				.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "")
				.replace('\u00A0', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}
}
