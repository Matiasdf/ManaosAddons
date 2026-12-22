package com.cointoss;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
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
 * Purely visual HUD for the player's Voidgloom Seraph boss.
 *
 * <p>It reads the nearby nametag entities (armor stands) for the lines
 * {@code <player>'s SLAYER BOSS}, {@code <n> Hits} and
 * {@code <current>/<max> HP❤}. No packets are sent and the entity data is only
 * read from the client world.
 */
public final class VoidgloomHud implements HudElement {
	public static final VoidgloomHud INSTANCE = new VoidgloomHud();

	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;
	private static final double MAX_BOSS_DISTANCE_SQR = 64.0 * 64.0;
	private static final double MAX_TAG_DISTANCE_SQR = 12.0 * 12.0;

	private static final Pattern BOSS_TAG = Pattern.compile(
			"^[^A-Za-z0-9_]*([A-Za-z0-9_]{1,16})['\u2019]s\\s+slayer\\s+boss!?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HITS_LINE = Pattern.compile(
			"^(?:([0-9]+)\\s+hits?!?|hits\\s*[:=]?\\s*([0-9]+)!?)$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern HP_LINE = Pattern.compile(
			"^(?:hp\\s*[:=]?\\s*)?[\u2764\u2665]?\\s*([0-9][0-9,.]*)\\s*[\u2764\u2665]?\\s*/\\s*[\u2764\u2665]?\\s*([0-9][0-9,.]*)\\s*[\u2764\u2665]?\\s*(?:hp)?\\s*[\u2764\u2665]?$",
			Pattern.CASE_INSENSITIVE);

	private record TaggedEntity(Entity entity, String plain) {}

	private static volatile long hpCurrent = -1L;
	private static volatile long hpMax = -1L;
	private static volatile int hits = -1;
	private static volatile String ownerName = "";

	private VoidgloomHud() {}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(VoidgloomHud::tick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "voidgloom_hud"),
				INSTANCE
		);
	}

	private static void tick(Minecraft client) {
		if (!Config.voidgloomHudEnabled || client == null || client.player == null || client.level == null) {
			clearState();
			return;
		}
		Player player = client.player;
		String ownName = player.getScoreboardName();
		if (ownName == null || ownName.isEmpty()) ownName = player.getGameProfile().name();
		if (ownName == null || ownName.isEmpty()) {
			clearState();
			return;
		}

		List<TaggedEntity> tagged = new ArrayList<>();
		for (Entity entity : client.level.entitiesForRendering()) {
			if (entity == null || !entity.isAlive()) continue;
			if (!entity.hasCustomName()) continue;
			Component customName = entity.getCustomName();
			if (customName == null) continue;
			if (entity.distanceToSqr(player) > MAX_BOSS_DISTANCE_SQR) continue;
			// Some nametag setups stack several lines in a single custom name.
			for (String line : customName.getString().split("\\r?\\n")) {
				String plain = stripFormatting(line);
				if (!plain.isEmpty()) tagged.add(new TaggedEntity(entity, plain));
			}
		}
		if (tagged.isEmpty()) {
			clearState();
			return;
		}

		Entity marker = null;
		double bestDist = Double.MAX_VALUE;
		for (TaggedEntity tag : tagged) {
			if (!isOwnBossTagLine(tag.plain(), ownName)) continue;
			double d = tag.entity().distanceToSqr(player);
			if (marker == null || d < bestDist) {
				marker = tag.entity();
				bestDist = d;
			}
		}
		if (marker == null) {
			clearState();
			return;
		}

		long parsedHpCurrent = -1L;
		long parsedHpMax = -1L;
		int parsedHits = -1;
		for (TaggedEntity tag : tagged) {
			if (tag.entity().distanceToSqr(marker) > MAX_TAG_DISTANCE_SQR) continue;
			long[] hp = parseHpLine(tag.plain());
			if (hp != null && parsedHpCurrent < 0L) {
				parsedHpCurrent = hp[0];
				parsedHpMax = hp[1];
			}
			int h = parseHitsLine(tag.plain());
			if (h >= 0) parsedHits = h;
		}

		hpCurrent = parsedHpCurrent;
		hpMax = parsedHpMax;
		hits = parsedHits;
		ownerName = ownName;
	}

	private static void clearState() {
		hpCurrent = -1L;
		hpMax = -1L;
		hits = -1;
		ownerName = "";
	}

	static boolean isOwnBossTagLine(String raw, String ownName) {
		if (raw == null || ownName == null || ownName.isEmpty()) return false;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return false;
		Matcher m = BOSS_TAG.matcher(plain);
		return m.matches() && m.group(1).equalsIgnoreCase(ownName);
	}

	static int parseHitsLine(String raw) {
		if (raw == null) return -1;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return -1;
		Matcher m = HITS_LINE.matcher(plain);
		if (!m.matches()) return -1;
		String digits = m.group(1) != null ? m.group(1) : m.group(2);
		if (digits == null) return -1;
		try {
			long value = Long.parseLong(digits);
			if (value < 0L) return -1;
			return value > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) value;
		} catch (NumberFormatException ignored) {
			return -1;
		}
	}

	static long[] parseHpLine(String raw) {
		if (raw == null) return null;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return null;
		String lower = plain.toLowerCase(Locale.ROOT);
		// Require an explicit HP marker so unrelated "a/b" nametag lines are ignored.
		if (!lower.contains("hp") && plain.indexOf('\u2764') < 0 && plain.indexOf('\u2665') < 0) {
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
		String digits = value.replace(",", "").replace(".", "").replace(" ", "").trim();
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
