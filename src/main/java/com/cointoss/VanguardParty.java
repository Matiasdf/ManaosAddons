package com.cointoss;

import java.text.Normalizer;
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
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Vanguard party helper.
 *
 * <p>When a mineshaft entry line appears in chat ({@code ⛏ <name> entered the
 * mineshaft!}, {@code [SkyHanni] You entered a Vanguard mineshaft!} or
 * {@code [SkyOcean] Corpse Keys | 1V (5 available)}), the client checks the
 * sidebar scoreboard for the {@code FAIR_1} lobby name. Only if it is present does it send the guild announcement. During
 * the next 50 seconds it invites players who ask for an invite in guild chat
 * ({@code Guild > [rank] user [guildRank]: inv/invita/yo.../me}), up to the
 * configurable amount (1, 2 or 3 players).
 *
 * <p>If a {@code Party Leader, [rank] user, summoned you to their server.} line
 * was seen in the previous minute, the Vanguard mechanic is suppressed.
 */
public final class VanguardParty {
	private static final long WINDOW_MS = 50_000L;
	private static final long INVITE_DELAY_MS = 1000L;
	private static final long DETECT_DEBOUNCE_MS = 1000L;
	private static final long SUMMON_SUPPRESS_MS = 60_000L;
	private static final long SCOREBOARD_CHECK_MS = 1500L;
	private static final String BRIDGE_BOT = "Kalihmortime";

	private static final Pattern MINESHAFT_ENTERED = Pattern.compile(
			"^(?:\\S+\\s+)?([A-Za-z0-9_]{1,16})\\s+entered the mineshaft!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern VANGUARD_ENTERED = Pattern.compile(
			"^(?:\\[[^\\]]+\\]\\s*)?(?:You\\s+)?(?:have\\s+)?entered\\s+a\\s+vanguard mineshaft!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern SKYOCEAN_ENTERED = Pattern.compile(
			"^\\[SkyOcean\\]\\s+Corpse Keys\\s*\\|\\s*1V(?:\\s*\\([^)]*\\))?$",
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
	private static final Pattern INV_TOKEN = Pattern.compile("^inv(?:it\\w*)?$");
	private static final Pattern YO_TOKEN = Pattern.compile("^yo+$");
	private static final Pattern ME_TOKEN = Pattern.compile("^me$");

	private record PendingInvite(String name, long sendAt) {}

	private static final List<PendingInvite> PENDING = new ArrayList<>();
	private static final Set<String> INVITED = new HashSet<>();
	private static volatile long windowEndMs = 0L;
	private static volatile long lastMineshaftMs = 0L;
	private static volatile long pendingMineshaftUntilMs = 0L;
	private static volatile long summonSuppressUntilMs = 0L;
	private static int invitesSent = 0;

	private VanguardParty() {}

	public static void register() {
		// Player chat: can request an invite, but can NEVER trigger the mineshaft detection.
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, chatType, timestamp) ->
				onPlayerChat(message == null ? "" : message.getString()));
		// Server/system chat: mineshaft entry and party summon notices.
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay) return; // action bar text is not a chat line
			onServerMessage(message == null ? "" : message.getString());
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client));
	}

	private static void onPlayerChat(String raw) {
		if (!Config.vanguardEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (handlePartySuppression(plain)) return;
		if (handleSummon(plain)) return;
		if (isMineshaftEntryMessage(plain)) {
			onMineshaftEntry();
			return;
		}
		if (looksLikeAnnouncement(plain)) return;
		handleGuildRequest(plain);
	}

	private static void onServerMessage(String raw) {
		if (!Config.vanguardEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;

		if (handlePartySuppression(plain)) return;
		if (handleSummon(plain)) return;

		if (isMineshaftEntryMessage(plain)) {
			onMineshaftEntry();
			return;
		}

		// Ignore our own announcement echoed in guild chat.
		if (looksLikeAnnouncement(plain)) return;

		handleGuildRequest(plain);
	}

	/** Remembers a party invite/join so the Vanguard mechanic is suppressed for the next minute. */
	private static boolean handlePartySuppression(String plain) {
		if (!isPartyInviteMessage(plain) && !isPartyJoinedMessage(plain)) return false;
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
			pendingMineshaftUntilMs = 0L;
			windowEndMs = 0L;
			PENDING.clear();
			INVITED.clear();
			invitesSent = 0;
		}
	}

	private static void onMineshaftEntry() {
		long now = System.currentTimeMillis();
		if (now < summonSuppressUntilMs) return; // summoned by party leader recently: do nothing
		synchronized (VanguardParty.class) {
			pendingMineshaftUntilMs = now + SCOREBOARD_CHECK_MS;
		}
	}

	private static void processPendingMineshaft(Minecraft client, long now) {
		long pendingUntil = pendingMineshaftUntilMs;
		if (pendingUntil <= 0L) return;
		if (now < summonSuppressUntilMs) {
			pendingMineshaftUntilMs = 0L;
			return;
		}
		if (isInFairOneLobby(client)) {
			pendingMineshaftUntilMs = 0L;
			triggerMineshaft(now);
			return;
		}
		if (now > pendingUntil) {
			pendingMineshaftUntilMs = 0L;
		}
	}

	private static void triggerMineshaft(long now) {
		if (now - lastMineshaftMs < DETECT_DEBOUNCE_MS) return;
		lastMineshaftMs = now;

		synchronized (VanguardParty.class) {
			windowEndMs = now + WINDOW_MS;
			invitesSent = 0;
			PENDING.clear();
			INVITED.clear();
		}

		Minecraft client = Minecraft.getInstance();
		if (client != null && client.getConnection() != null) {
			client.getConnection().sendCommand(I18n.vanguardMessage());
		}
	}

	/** True when the sidebar scoreboard shows the {@code FAIR_1} Vanguard lobby. */
	static boolean isInFairOneLobby(Minecraft client) {
		if (client == null || client.level == null) return false;
		Scoreboard scoreboard = client.level.getScoreboard();
		if (scoreboard == null) return false;
		Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
		if (objective == null) return false;
		if (mentionsFairOne(objective.getDisplayName())) return true;
		if (mentionsFairOne(objective.getFormattedDisplayName())) return true;
		try {
			for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
				if (entry == null || entry.isHidden()) continue;
				if (mentionsFairOne(entry.display())) return true;
				if (mentionsFairOne(entry.owner())) return true;
				PlayerTeam team = entry.owner() == null ? null : scoreboard.getPlayerTeam(entry.owner());
				if (team != null) {
					if (mentionsFairOne(team.getPlayerPrefix())) return true;
					if (mentionsFairOne(team.getPlayerSuffix())) return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	private static boolean mentionsFairOne(Component component) {
		return component != null && mentionsFairOne(component.getString());
	}

	static boolean mentionsFairOne(String text) {
		if (text == null || text.isEmpty()) return false;
		String s = stripFormatting(text).toUpperCase(Locale.ROOT);
		return s.contains("FAIR_1") || s.contains("FAIR 1");
	}

	private static int maxInvites() {
		return Math.max(1, Math.min(3, Config.vanguardMaxInvites));
	}

	private static void handleGuildRequest(String plain) {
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

	private static void tick(Minecraft client) {
		long now = System.currentTimeMillis();
		processPendingMineshaft(client, now);

		List<String> ready = null;
		int limit = maxInvites();
		synchronized (VanguardParty.class) {
			if (PENDING.isEmpty()) return;
			Iterator<PendingInvite> it = PENDING.iterator();
			while (it.hasNext()) {
				PendingInvite invite = it.next();
				if (now < invite.sendAt()) continue;
				it.remove();
				if (invitesSent >= limit) continue;
				if (ready == null) ready = new ArrayList<>();
				ready.add(invite.name());
				invitesSent++;
			}
		}
		if (ready == null) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.getConnection() == null) return;
		for (String name : ready) {
			mc.getConnection().sendCommand("p " + name);
		}
	}

	/**
	 * Detects the server/mods mineshaft entry lines, e.g.
	 * {@code ⛏ ManaosMan entered the mineshaft!},
	 * {@code [SkyHanni] You entered a Vanguard mineshaft!},
	 * {@code Entered a Vanguard mineshaft!} or
	 * {@code [SkyOcean] Corpse Keys | 1V (5 available)}.
	 * Guild/party/all-chat lines written by players never match because they
	 * carry a chat prefix.
	 */
	static boolean isMineshaftEntryMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain);
		if (s.isEmpty()) return false;
		return MINESHAFT_ENTERED.matcher(s).matches()
				|| VANGUARD_ENTERED.matcher(s).matches()
				|| SKYOCEAN_ENTERED.matcher(s).matches();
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
		return s.contains("vanguard") && s.contains("inv") && (s.contains("escribe") || s.contains("type"));
	}

	/** Extracts the player name from a Guild/Party/Officer chat line. */
	static String extractSender(String plain) {
		if (plain == null) return null;
		Matcher m = CHAT_LINE.matcher(stripFormatting(plain).trim());
		if (!m.matches()) return null;
		String sender = m.group(1);
		String content = m.group(2).trim();
		if (BRIDGE_BOT.equalsIgnoreCase(sender)) {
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
		if (BRIDGE_BOT.equalsIgnoreCase(sender)) {
			Matcher b = BRIDGE_MESSAGE.matcher(content);
			return b.matches() ? b.group(2).trim() : null;
		}
		return content;
	}

	/**
	 * True when the message contains an invite request word: inv, invite,
	 * invita/invitación with any suffix, yo with any number of extra O's, or me.
	 * Case-insensitive; punctuation is ignored.
	 */
	static boolean isInviteRequest(String message) {
		if (message == null) return false;
		String s = stripFormatting(message);
		if (s.isEmpty()) return false;
		s = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
		String lower = s.toLowerCase(Locale.ROOT);
		if (looksLikeAnnouncement(lower)) return false;
		String[] tokens = lower.split("[^a-z0-9]+");
		for (String token : tokens) {
			if (token.isEmpty()) continue;
			if (INV_TOKEN.matcher(token).matches()
					|| YO_TOKEN.matcher(token).matches()
					|| ME_TOKEN.matcher(token).matches()) {
				return true;
			}
		}
		return false;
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
