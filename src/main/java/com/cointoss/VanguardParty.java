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

/**
 * Vanguard party helper.
 *
 * <p>When a mod announces {@code [SkyHanni] You entered a Vanguard mineshaft!}
 * in chat, this sends the guild message once, listens for players asking for an
 * invite ({@code inv}, {@code invita...}, {@code yo...}) during the next 50
 * seconds and invites at most 3 different players, 1 second after their
 * message.
 */
public final class VanguardParty {
	private static final String GUILD_ANNOUNCE = "gc ¡UN VANGUARD! Para que te invite escribe 'inv' o 'yo' :D";
	private static final long WINDOW_MS = 50_000L;
	private static final long INVITE_DELAY_MS = 1000L;
	private static final int MAX_INVITES = 3;
	private static final long DETECT_DEBOUNCE_MS = 1000L;

	private static final Pattern CHAT_LINE = Pattern.compile(
			"^(?:Guild|Party|Officer)\\s*>\\s*(?:\\[[^\\]]*\\]\\s*)*([A-Za-z0-9_]{1,16})\\s*:\\s*(.*)$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern INV_TOKEN = Pattern.compile("^inv(?:it(?:a+|e|en|an|ar|ame|arme))?$");
	private static final Pattern YO_TOKEN = Pattern.compile("^yo+$");

	private record PendingInvite(String name, long sendAt) {}

	private static final List<PendingInvite> PENDING = new ArrayList<>();
	private static final Set<String> INVITED = new HashSet<>();
	private static volatile long windowEndMs = 0L;
	private static volatile long lastMineshaftMs = 0L;
	private static int invitesSent = 0;

	private VanguardParty() {}

	public static void register() {
		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, chatType, timestamp) ->
				onChat(message == null ? "" : message.getString()));
		ClientReceiveMessageEvents.GAME.register((message, overlay) ->
				onChat(message == null ? "" : message.getString()));
		ClientTickEvents.END_CLIENT_TICK.register(client -> tick());
	}

	private static void onChat(String raw) {
		if (!Config.vanguardEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;

		if (isMineshaftMessage(plain)) {
			onMineshaft(plain);
			return;
		}

		// Ignore our own announcement echoed in guild chat.
		if (looksLikeAnnouncement(plain)) return;

		handleGuildRequest(plain);
	}

	private static void onMineshaft(String plain) {
		long now = System.currentTimeMillis();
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
			client.getConnection().sendCommand(GUILD_ANNOUNCE);
		}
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
		synchronized (VanguardParty.class) {
			if (now > windowEndMs) return;
			if (invitesSent >= MAX_INVITES) return;
			String key = sender.toLowerCase(Locale.ROOT);
			if (INVITED.contains(key)) return;
			// Reserve a slot immediately so at most MAX_INVITES people can be queued.
			if (invitesSent + PENDING.size() >= MAX_INVITES) return;
			INVITED.add(key);
			PENDING.add(new PendingInvite(sender, now + INVITE_DELAY_MS));
		}
	}

	private static void tick() {
		long now = System.currentTimeMillis();
		List<String> ready = null;
		synchronized (VanguardParty.class) {
			if (PENDING.isEmpty()) return;
			Iterator<PendingInvite> it = PENDING.iterator();
			while (it.hasNext()) {
				PendingInvite invite = it.next();
				if (now < invite.sendAt()) continue;
				it.remove();
				if (invitesSent >= MAX_INVITES) continue;
				if (ready == null) ready = new ArrayList<>();
				ready.add(invite.name());
				invitesSent++;
			}
		}
		if (ready == null) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.getConnection() == null) return;
		for (String name : ready) {
			client.getConnection().sendCommand("p " + name);
		}
	}

	static boolean isMineshaftMessage(String plain) {
		if (plain == null) return false;
		String s = stripFormatting(plain).toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
		return s.contains("you entered a vanguard mineshaft");
	}

	private static boolean looksLikeAnnouncement(String plain) {
		String s = plain.toLowerCase(Locale.ROOT);
		return s.contains("un vanguard") && s.contains("escribe") && s.contains("inv");
	}

	/** Extracts the player name from a Guild/Party/Officer chat line. */
	static String extractSender(String plain) {
		if (plain == null) return null;
		Matcher m = CHAT_LINE.matcher(stripFormatting(plain).trim());
		return m.matches() ? m.group(1) : null;
	}

	/** Extracts the message text after the sender's colon. */
	static String extractContent(String plain) {
		if (plain == null) return null;
		Matcher m = CHAT_LINE.matcher(stripFormatting(plain).trim());
		return m.matches() ? m.group(2).trim() : null;
	}

	/**
	 * True when the message contains an invite request word: inv, invita with
	 * any number of extra A's, invite/invitar/invitame, or yo with any number
	 * of extra O's. Case-insensitive; punctuation is ignored.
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
			if (INV_TOKEN.matcher(token).matches() || YO_TOKEN.matcher(token).matches()) {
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
