package com.cointoss;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Ragnarock helper HUD.
 *
 * <p>Detects holding the Ragnarock weapon for 3 seconds, then shows the
 * configurable "Casted!" text and optional countdowns for the 10s damage buff
 * and the 20s (configurable) cooldown. The HUD position can be dragged anywhere
 * and is saved in the config.
 */
public final class RagnarockHud implements HudElement {
	public static final RagnarockHud INSTANCE = new RagnarockHud();

	private static final long CHARGE_MS = 3000L;
	private static final long BUFF_MS = 10_000L;

	private static boolean holding;
	private static boolean awaitRelease;
	private static long holdStartMs;
	private static long castTextEndMs;
	private static long buffEndMs;
	private static long cooldownEndMs;

	private RagnarockHud() {}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(RagnarockHud::tick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "ragnarock_hud"),
				INSTANCE
		);
	}

	private static void tick(Minecraft client) {
		if (!Config.ragnarockEnabled) {
			holding = false;
			awaitRelease = false;
			return;
		}
		if (client == null || client.player == null || client.level == null
				|| (client.gui != null && client.gui.screen() != null)) {
			holding = false;
			return;
		}

		boolean holdingItem = isRagnarock(client.player.getMainHandItem());
		boolean using = holdingItem
				&& ((client.options != null && client.options.keyUse != null && client.options.keyUse.isDown())
						|| client.player.isUsingItem());
		if (!using) {
			holding = false;
			awaitRelease = false;
			return;
		}
		if (awaitRelease) return;

		long now = System.currentTimeMillis();
		if (now < cooldownEndMs) {
			holding = false;
			return;
		}
		if (!holding) {
			holding = true;
			holdStartMs = now;
		}
		if (now - holdStartMs >= CHARGE_MS) {
			cast(now);
			holding = false;
			awaitRelease = true;
		}
	}

	private static void cast(long now) {
		long textMs = Math.round(Config.ragnarockTextSeconds * 1000.0);
		long cooldownMs = Math.round(Math.max(0.0, Config.ragnarockCooldownSeconds) * 1000.0);
		castTextEndMs = now + Math.max(0L, textMs);
		buffEndMs = now + BUFF_MS;
		cooldownEndMs = now + cooldownMs;
	}

	private static boolean isRagnarock(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		String name = stack.getHoverName().getString();
		name = name.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "").toLowerCase(java.util.Locale.ROOT);
		return name.contains("ragnarock");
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
			if (preview) buffLine = I18n.ragBuff(10.0);
			else if (buffEndMs > now) buffLine = I18n.ragBuff((buffEndMs - now) / 1000.0);
		}
		String cooldownLine = null;
		if (Config.ragnarockShowCooldown) {
			if (preview) cooldownLine = I18n.ragCooldown(Math.max(0.0, Config.ragnarockCooldownSeconds));
			else if (cooldownEndMs > now) cooldownLine = I18n.ragCooldown((cooldownEndMs - now) / 1000.0);
		}

		float castScale = 1.6f;
		int castHeight = showCast ? Math.round(font.lineHeight * castScale) : 0;
		int smallStep = font.lineHeight + 2;
		int totalHeight = castHeight
				+ (buffLine != null ? smallStep : 0)
				+ (cooldownLine != null ? smallStep : 0);
		if (totalHeight <= 0) return;

		int shadow = 0xAA000000;
		int y = cy - totalHeight / 2;

		if (showCast) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, y);
			graphics.pose().scale(castScale, castScale);
			Paint.centeredText(graphics, font, castText, 0, 0, 0xFFFFD27A, true, shadow);
			graphics.pose().popMatrix();
			y += castHeight;
		}
		if (buffLine != null) {
			Paint.centeredText(graphics, font, buffLine, cx, y, 0xFF7CFF9B, true, shadow);
			y += smallStep;
		}
		if (cooldownLine != null) {
			Paint.centeredText(graphics, font, cooldownLine, cx, y, 0xFF9BE7FF, true, shadow);
		}
	}

	/** Approximate half-width of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfWidth(net.minecraft.client.gui.Font font) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		int maxW = 20;
		if (!castText.trim().isEmpty()) {
			maxW = Math.max(maxW, Math.round(font.width(castText) * 1.6f));
		}
		if (Config.ragnarockShowBuff) maxW = Math.max(maxW, font.width(I18n.ragBuff(10.0)));
		if (Config.ragnarockShowCooldown) {
			maxW = Math.max(maxW, font.width(I18n.ragCooldown(Math.max(0.0, Config.ragnarockCooldownSeconds))));
		}
		return maxW / 2 + 8;
	}

	/** Approximate half-height of the HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfHeight(net.minecraft.client.gui.Font font) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		int total = 0;
		if (!castText.trim().isEmpty()) total += Math.round(font.lineHeight * 1.6f);
		int smallStep = font.lineHeight + 2;
		if (Config.ragnarockShowBuff) total += smallStep;
		if (Config.ragnarockShowCooldown) total += smallStep;
		return Math.max(8, total / 2 + 6);
	}
}
