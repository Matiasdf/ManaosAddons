package com.cointoss;

import java.util.Locale;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;

/**
 * Ragnarock helper HUD.
 *
 * <p>Detection is based on the action bar ({@code CASTING IN 3s/2s/1s}) followed
 * by a wolf howl sound. Only when the casting action bar was just seen does the
 * wolf howl start the HUD, so other players' Ragnarock or random wolf sounds do
 * not trigger it. The HUD shows the configurable cast text, an optional fixed
 * 10s damage countdown and an optional fixed 20s cooldown countdown. The HUD
 * position and size are saved in the config.
 */
public final class RagnarockHud implements HudElement {
	public static final RagnarockHud INSTANCE = new RagnarockHud();

	private static final long BUFF_MS = 10_000L;
	private static final long COOLDOWN_MS = 20_000L;
	private static final long CASTING_WINDOW_MS = 3000L;
	private static final float CAST_SCALE = 1.6f;
	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;

	private static final Pattern CASTING_ACTIONBAR = Pattern.compile("casting\\s+in\\s+\\d+\\s*s", Pattern.CASE_INSENSITIVE);

	private static volatile long lastCastingMs = 0L;
	private static volatile long castTextEndMs = 0L;
	private static volatile long buffEndMs = 0L;
	private static volatile long cooldownEndMs = 0L;

	private RagnarockHud() {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay) onActionbar(message == null ? "" : message.getString());
		});
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			if (client != null && client.getSoundManager() != null) {
				client.getSoundManager().addListener(RagnarockHud::onSound);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(RagnarockHud::tick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "ragnarock_hud"),
				INSTANCE
		);
	}

	private static void tick(Minecraft client) {
		if (!Config.ragnarockEnabled || client == null || client.player == null || client.level == null) {
			lastCastingMs = 0L;
		}
	}

	/** Reads the action bar looking for the Ragnarock casting countdown. */
	static void onActionbar(String raw) {
		if (!Config.ragnarockEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (CASTING_ACTIONBAR.matcher(plain).find()) {
			lastCastingMs = System.currentTimeMillis();
		}
	}

	private static void onSound(SoundInstance sound, WeighedSoundEvents soundEvent, float volume) {
		if (!Config.ragnarockEnabled || sound == null) return;
		if (!isWolfHowl(sound, soundEvent)) return;
		long now = System.currentTimeMillis();
		synchronized (RagnarockHud.class) {
			long seen = lastCastingMs;
			if (seen <= 0L || now - seen > CASTING_WINDOW_MS) return;
			if (now < cooldownEndMs) return;
			// Consume the casting state so extra wolf sounds don't retrigger it.
			lastCastingMs = 0L;
			cast(now);
		}
	}

	private static void cast(long now) {
		long textMs = Math.round(Config.ragnarockTextSeconds * 1000.0);
		castTextEndMs = now + Math.max(0L, textMs);
		buffEndMs = now + BUFF_MS;
		cooldownEndMs = now + COOLDOWN_MS;
	}

	private static boolean isWolfHowl(SoundInstance sound, WeighedSoundEvents soundEvent) {
		try {
			Identifier id = sound.getIdentifier();
			if (id != null && isWolfSoundId(id.toString())) return true;
			if (soundEvent != null) {
				Sound resolved = soundEvent.getSound(SoundInstance.createUnseededRandom());
				if (resolved != null) {
					if (resolved.getLocation() != null && isWolfSoundId(resolved.getLocation().toString())) return true;
					if (resolved.getPath() != null && isWolfSoundId(resolved.getPath().toString())) return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	static boolean isWolfSoundId(String id) {
		if (id == null || id.isEmpty()) return false;
		String s = id.toLowerCase(Locale.ROOT);
		return s.contains("wolf") || s.contains("howl") || s.contains("ragna");
	}

	/** Parses a decimal number of seconds, accepting a comma as separator. */
	static double parseSeconds(String raw, double fallback) {
		if (raw == null) return fallback;
		String s = raw.trim().replace(',', '.');
		if (s.isEmpty()) return fallback;
		try {
			double v = Double.parseDouble(s);
			return Double.isFinite(v) ? v : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	static double hudScale() {
		double s = Config.ragnarockHudScale;
		if (!Double.isFinite(s)) return 1.0;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!Config.ragnarockEnabled) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int cx = Config.ragnarockHudX >= 0 ? Config.ragnarockHudX : width / 2;
		int cy = Config.ragnarockHudY >= 0 ? Config.ragnarockHudY : Math.round(height * 0.28f);
		cx = Math.max(0, Math.min(width, cx));
		cy = Math.max(0, Math.min(height, cy));
		renderHud(graphics, client.font, cx, cy, false);
	}

	/** Renders a preview (used by the drag-position screen). */
	public static void renderPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderHud(graphics, client.font, cx, cy, true);
	}

	private static void renderHud(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font,
			int cx, int cy, boolean preview) {
		long now = System.currentTimeMillis();

		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		boolean showCast = (preview && !castText.trim().isEmpty())
				|| (!castText.trim().isEmpty() && castTextEndMs > now);

		String buffLine = null;
		if (Config.ragnarockShowBuff) {
			if (preview) buffLine = I18n.ragBuff(BUFF_MS / 1000.0);
			else if (buffEndMs > now) buffLine = I18n.ragBuff((buffEndMs - now) / 1000.0);
		}
		String cooldownLine = null;
		if (Config.ragnarockShowCooldown) {
			if (preview) cooldownLine = I18n.ragCooldown(COOLDOWN_MS / 1000.0);
			else if (cooldownEndMs > now) cooldownLine = I18n.ragCooldown((cooldownEndMs - now) / 1000.0);
		}

		int castHeight = showCast ? Math.round(font.lineHeight * CAST_SCALE) : 0;
		int smallStep = font.lineHeight + 2;
		int totalHeight = castHeight
				+ (buffLine != null ? smallStep : 0)
				+ (cooldownLine != null ? smallStep : 0);
		if (totalHeight <= 0) return;

		int shadow = 0xAA000000;
		float scale = (float) hudScale();

		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		int y = -totalHeight / 2;

		if (showCast) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(0f, (float) y);
			graphics.pose().scale(CAST_SCALE, CAST_SCALE);
			Paint.centeredText(graphics, font, castText, 0, 0, 0xFFFFD27A, true, shadow);
			graphics.pose().popMatrix();
			y += castHeight;
		}
		if (buffLine != null) {
			Paint.centeredText(graphics, font, buffLine, 0, y, 0xFF7CFF9B, true, shadow);
			y += smallStep;
		}
		if (cooldownLine != null) {
			Paint.centeredText(graphics, font, cooldownLine, 0, y, 0xFF9BE7FF, true, shadow);
		}
		graphics.pose().popMatrix();
	}

	/** Approximate half-width of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfWidth(net.minecraft.client.gui.Font font) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		int maxW = 20;
		if (!castText.trim().isEmpty()) {
			maxW = Math.max(maxW, Math.round(font.width(castText) * CAST_SCALE));
		}
		if (Config.ragnarockShowBuff) maxW = Math.max(maxW, font.width(I18n.ragBuff(BUFF_MS / 1000.0)));
		if (Config.ragnarockShowCooldown) {
			maxW = Math.max(maxW, font.width(I18n.ragCooldown(COOLDOWN_MS / 1000.0)));
		}
		return Math.round(maxW * (float) hudScale() / 2f) + 8;
	}

	/** Approximate half-height of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfHeight(net.minecraft.client.gui.Font font) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		int total = 0;
		if (!castText.trim().isEmpty()) total += Math.round(font.lineHeight * CAST_SCALE);
		int smallStep = font.lineHeight + 2;
		if (Config.ragnarockShowBuff) total += smallStep;
		if (Config.ragnarockShowCooldown) total += smallStep;
		return Math.max(8, Math.round(total * (float) hudScale() / 2f) + 6);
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
