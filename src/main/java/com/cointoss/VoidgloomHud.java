package com.cointoss;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

/**
 * Purely visual HUD for the player's Slayer Boss (any slayer).
 *
 * <p>It listens for the chat spawn message {@code SLAYER BOSS! The <boss> spawned!}
 * and also reads the nearby nametag/hologram lines for the player's own
 * {@code <player>'s SLAYER BOSS} tag. The HP and hits lines are read from the
 * hologram lines placed just below that owner tag, whichever slayer it is. No
 * packets are sent and the entity data is only read from the client world.
 */
public final class VoidgloomHud implements HudElement {
	public static final VoidgloomHud INSTANCE = new VoidgloomHud();

	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;
	private static final double MAX_BOSS_DISTANCE_SQR = 64.0 * 64.0;
	private static final double MAX_HOLOGRAM_XZ_SQR = 4.0 * 4.0;
	private static final long SPAWN_CHAT_ACTIVE_MS = 5 * 60_000L;

	private static final Pattern SPAWN_MESSAGE = Pattern.compile(
			"^slayer\\s+boss!?[:,]?\\s*the\\s+(.+?)\\s+(?:has\\s+)?spawned!?\\.?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern POSSESSIVE_OWNER = Pattern.compile(
			"([A-Za-z0-9_]{1,16})['\u2019]s\\s+(?:slayer\\s+)?boss\\b",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HITS_LINE = Pattern.compile(
			"^(?:([0-9][0-9,.]*[kKmMbB]?)\\s+hits?!?|hits\\s*[:=]?\\s*([0-9][0-9,.]*[kKmMbB]?)!?)$",
			Pattern.CASE_INSENSITIVE);
	private static final String AMOUNT = "[0-9][0-9,.]*[kKmMbB]?";
	private static final Pattern HP_LINE = Pattern.compile(
			"^(?:(?:hp|health)\\s*[:=]?\\s*)?[\u2764\u2665]?\\s*(" + AMOUNT + ")\\s*[\u2764\u2665]?\\s*/\\s*[\u2764\u2665]?\\s*(" + AMOUNT + ")\\s*[\u2764\u2665]?\\s*(?:(?:hp|health))?\\s*[\u2764\u2665]?$",
			Pattern.CASE_INSENSITIVE);

	private record TagLine(Entity entity, String plain, int lineIndex, double sortY) {}

	/** Parsed boss stats; {@code -1} means not present on the hologram. */
	record BossStats(long hpCurrent, long hpMax, int hits) {}

	private static volatile long hpCurrent = -1L;
	private static volatile long hpMax = -1L;
	private static volatile int hits = -1;
	private static volatile String ownerName = "";
	private static volatile String chatBossName = "";
	private static volatile long chatBossUntilMs = 0L;

	private VoidgloomHud() {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) onChatMessage(message == null ? "" : message.getString());
		});
		ClientTickEvents.END_CLIENT_TICK.register(VoidgloomHud::tick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "voidgloom_hud"),
				INSTANCE
		);
	}

	/** Handles the Hypixel chat spawn message for the player's Slayer Boss. */
	static void onChatMessage(String raw) {
		if (!Config.voidgloomHudEnabled) return;
		String bossName = extractSlayerBossName(raw);
		if (bossName == null) return;
		chatBossName = bossName;
		chatBossUntilMs = System.currentTimeMillis() + SPAWN_CHAT_ACTIVE_MS;
		hpCurrent = -1L;
		hpMax = -1L;
		hits = -1;
		ownerName = "";
	}

	/** Extracts the boss name from {@code SLAYER BOSS! The <boss> spawned!}, or null. */
	static String extractSlayerBossName(String raw) {
		if (raw == null) return null;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return null;
		Matcher m = SPAWN_MESSAGE.matcher(plain);
		if (!m.matches()) return null;
		String name = m.group(1).trim();
		return name.isEmpty() ? null : name;
	}

	private static void tick(Minecraft client) {
		if (!Config.voidgloomHudEnabled || client == null || client.player == null || client.level == null) {
			clearState();
			clearChatState();
			return;
		}
		long now = System.currentTimeMillis();
		boolean chatActive = chatBossUntilMs > now && !chatBossName.isEmpty();
		if (chatBossUntilMs > 0L && !chatActive) {
			clearChatState();
		}

		Player player = client.player;
		String ownName = player.getScoreboardName();
		if (ownName == null || ownName.isEmpty()) ownName = player.getGameProfile().name();
		if (ownName == null || ownName.isEmpty()) {
			clearState();
			return;
		}

		List<TagLine> lines = new ArrayList<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity == null || !entity.isAlive()) continue;
			if (!entity.hasCustomName()) continue;
			Component customName = entity.getCustomName();
			if (customName == null) continue;
			if (entity.distanceToSqr(player) > MAX_BOSS_DISTANCE_SQR) continue;
			// Some nametag setups stack several lines in a single custom name.
			String[] rawLines = customName.getString().split("\\r?\\n", -1);
			double baseY = entity.getY();
			for (int i = 0; i < rawLines.length; i++) {
				String plain = stripFormatting(rawLines[i]);
				if (plain.isEmpty()) continue;
				lines.add(new TagLine(entity, plain, i, baseY - i * 0.05));
			}
		}
		if (lines.isEmpty()) {
			clearState();
			return;
		}

		TagLine marker = null;
		boolean markerOwn = false;
		double bestDist = Double.MAX_VALUE;
		for (TagLine line : lines) {
			boolean own = isOwnBossTagLine(line.plain(), ownName);
			boolean fallback = !own && chatActive
					&& isSlayerBossTagLine(line.plain())
					&& !mentionsOtherOwner(line.plain(), ownName);
			if (!own && !fallback) continue;
			double d = line.entity().distanceToSqr(player) + line.lineIndex() * 0.001;
			if (marker == null || (own && !markerOwn) || (own == markerOwn && d < bestDist)) {
				marker = line;
				markerOwn = own;
				bestDist = d;
			}
		}
		if (marker == null) {
			clearState();
			return;
		}

		// Read HP/hits from the hologram lines just below the owner tag. Lines on
		// the same nametag come after the marker line; separate hologram stands
		// are stacked vertically (higher Y = higher line), so sort top-down.
		Entity markerEntity = marker.entity();
		List<TagLine> near = new ArrayList<>();
		for (TagLine line : lines) {
			if (line.entity() == markerEntity) {
				if (line.lineIndex() <= marker.lineIndex()) continue;
			} else {
				double dx = line.entity().getX() - markerEntity.getX();
				double dz = line.entity().getZ() - markerEntity.getZ();
				if (dx * dx + dz * dz > MAX_HOLOGRAM_XZ_SQR) continue;
				if (line.sortY() > marker.sortY() + 0.5) continue;
				if (line.sortY() < marker.sortY() - 16.0) continue;
			}
			near.add(line);
		}
		near.sort(Comparator.comparingDouble(TagLine::sortY).reversed()
				.thenComparingDouble(line -> horizontalDistSqr(line.entity(), markerEntity)));
		List<String> ordered = new ArrayList<>(near.size());
		for (TagLine line : near) ordered.add(line.plain());
		BossStats stats = parseStatsLines(ordered);

		hpCurrent = stats.hpCurrent();
		hpMax = stats.hpMax();
		hits = stats.hits();
		ownerName = ownName;
	}

	private static double horizontalDistSqr(Entity a, Entity b) {
		double dx = a.getX() - b.getX();
		double dz = a.getZ() - b.getZ();
		return dx * dx + dz * dz;
	}

	private static void clearState() {
		hpCurrent = -1L;
		hpMax = -1L;
		hits = -1;
		ownerName = "";
	}

	private static void clearChatState() {
		chatBossName = "";
		chatBossUntilMs = 0L;
	}

	static boolean isOwnBossTagLine(String raw, String ownName) {
		if (raw == null || ownName == null || ownName.isEmpty()) return false;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return false;
		String lower = plain.toLowerCase(Locale.ROOT);
		if (!containsWord(lower, ownName.toLowerCase(Locale.ROOT))) return false;
		return lower.contains("slayer boss") || lower.contains("boss");
	}

	private static boolean isSlayerBossTagLine(String raw) {
		if (raw == null) return false;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return false;
		String lower = plain.toLowerCase(Locale.ROOT);
		return lower.contains("slayer boss") || POSSESSIVE_OWNER.matcher(lower).find();
	}

	private static boolean mentionsOtherOwner(String raw, String ownName) {
		if (raw == null || ownName == null || ownName.isEmpty()) return false;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		Matcher m = POSSESSIVE_OWNER.matcher(plain);
		while (m.find()) {
			if (!m.group(1).equalsIgnoreCase(ownName)) return true;
		}
		return false;
	}

	private static boolean containsWord(String text, String word) {
		if (text == null || word == null || word.isEmpty()) return false;
		int from = 0;
		while (true) {
			int idx = text.indexOf(word, from);
			if (idx < 0) return false;
			int before = idx - 1;
			int after = idx + word.length();
			boolean okBefore = before < 0 || !isNameChar(text.charAt(before));
			boolean okAfter = after >= text.length() || !isNameChar(text.charAt(after));
			if (okBefore && okAfter) return true;
			from = idx + word.length();
		}
	}

	private static boolean isNameChar(char c) {
		return Character.isLetterOrDigit(c) || c == '_';
	}

	/** Returns the first HP and hits values found in the ordered lines below the owner tag. */
	static BossStats parseStatsLines(List<String> orderedLines) {
		long parsedHpCurrent = -1L;
		long parsedHpMax = -1L;
		int parsedHits = -1;
		boolean hpFound = false;
		if (orderedLines != null) {
			for (String raw : orderedLines) {
				if (!hpFound) {
					long[] hp = parseHpLine(raw);
					if (hp != null) {
						parsedHpCurrent = hp[0];
						parsedHpMax = hp[1];
						hpFound = true;
					}
				}
				if (parsedHits < 0) {
					int h = parseHitsLine(raw);
					if (h >= 0) parsedHits = h;
				}
				if (hpFound && parsedHits >= 0) break;
			}
		}
		return new BossStats(parsedHpCurrent, parsedHpMax, parsedHits);
	}

	static int parseHitsLine(String raw) {
		if (raw == null) return -1;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return -1;
		Matcher m = HITS_LINE.matcher(plain);
		if (!m.matches()) return -1;
		String digits = m.group(1) != null ? m.group(1) : m.group(2);
		long value = parseAmount(digits);
		if (value < 0L) return -1;
		return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
	}

	static long[] parseHpLine(String raw) {
		if (raw == null) return null;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return null;
		String lower = plain.toLowerCase(Locale.ROOT);
		// Require an explicit HP marker so unrelated "a/b" nametag lines are ignored.
		if (!lower.contains("hp") && !lower.contains("health")
				&& plain.indexOf('\u2764') < 0 && plain.indexOf('\u2665') < 0) {
			return null;
		}
		Matcher m = HP_LINE.matcher(plain);
		if (!m.matches()) return null;
		long current = parseAmount(m.group(1));
		long max = parseAmount(m.group(2));
		if (current < 0L || max < 0L) return null;
		return new long[]{current, max};
	}

	private static long parseAmount(String value) {
		if (value == null) return -1L;
		String s = value.replace(" ", "").trim();
		if (s.isEmpty()) return -1L;
		char last = Character.toUpperCase(s.charAt(s.length() - 1));
		long multiplier = 1L;
		if (last == 'K' || last == 'M' || last == 'B') {
			multiplier = last == 'K' ? 1_000L : (last == 'M' ? 1_000_000L : 1_000_000_000L);
			s = s.substring(0, s.length() - 1);
			if (s.isEmpty()) return -1L;
			try {
				double parsed = Double.parseDouble(s.replace(',', '.'));
				if (!Double.isFinite(parsed) || parsed < 0.0) return -1L;
				double scaled = parsed * multiplier;
				if (scaled > Long.MAX_VALUE) return Long.MAX_VALUE;
				return Math.round(scaled);
			} catch (NumberFormatException ignored) {
				return -1L;
			}
		}
		String digits = s.replace(",", "").replace(".", "");
		if (digits.isEmpty()) return -1L;
		try {
			long parsed = Long.parseLong(digits);
			return parsed < 0L ? -1L : parsed;
		} catch (NumberFormatException ignored) {
			return -1L;
		}
	}

	private static String stripFormatting(String value) {
		if (value == null) return "";
		return value
				.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "")
				.replace('\u00A0', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}

	static double hudScale() {
		double s = Config.voidgloomHudScale;
		if (!Double.isFinite(s)) return 1.0;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	private static String hpLine(long current, long max) {
		return I18n.voidgloomHp(current, max);
	}

	private static String hitsLine(int value) {
		return I18n.voidgloomHits(value);
	}

	private static String sampleHpLine() {
		return I18n.voidgloomHp(20000L, 20000L);
	}

	private static String sampleHitsLine() {
		return I18n.voidgloomHits(5);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!Config.voidgloomHudEnabled) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;

		long current = hpCurrent;
		long max = hpMax;
		int hitCount = hits;
		String hpText = (current >= 0L && max >= 0L) ? hpLine(current, max) : null;
		String hitsText = hitCount >= 0 ? hitsLine(hitCount) : null;
		if (hpText == null && hitsText == null) return;

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int cx = Config.voidgloomHudX >= 0 ? Config.voidgloomHudX : width / 2;
		int cy = Config.voidgloomHudY >= 0 ? Config.voidgloomHudY : Math.round(height * 0.38f);
		cx = Math.max(0, Math.min(width, cx));
		cy = Math.max(0, Math.min(height, cy));
		renderLines(graphics, client.font, cx, cy, hpText, hitsText);
	}

	/** Renders the HUD preview (used by the drag-position screen). */
	public static void renderPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderLines(graphics, client.font, cx, cy, sampleHpLine(), sampleHitsLine());
	}

	private static void renderLines(GuiGraphicsExtractor graphics, Font font, int cx, int cy,
			String hpText, String hitsText) {
		if (hpText == null && hitsText == null) return;
		int smallStep = font.lineHeight + 2;
		int totalHeight = (hpText != null ? smallStep : 0) + (hitsText != null ? smallStep : 0);
		int shadow = 0xAA000000;
		float scale = (float) hudScale();

		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		int y = -totalHeight / 2;
		if (hpText != null) {
			Paint.centeredText(graphics, font, hpText, 0, y, 0xFFFF7A7A, true, shadow);
			y += smallStep;
		}
		if (hitsText != null) {
			Paint.centeredText(graphics, font, hitsText, 0, y, 0xFFFFD27A, true, shadow);
		}
		graphics.pose().popMatrix();
	}

	/** Approximate half-width of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfWidth(Font font) {
		int maxW = Math.max(font.width(sampleHpLine()), font.width(sampleHitsLine()));
		maxW = Math.max(20, maxW);
		return Math.round(maxW * (float) hudScale() / 2f) + 8;
	}

	/** Approximate half-height of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfHeight(Font font) {
		int total = 2 * (font.lineHeight + 2);
		return Math.max(8, Math.round(total * (float) hudScale() / 2f) + 6);
	}
}
