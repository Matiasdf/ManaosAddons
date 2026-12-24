package com.cointoss;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Movable/resizable 30-second cooldown text HUD shown after the chat line
 * {@code [rank] (user) entered Glacite Mineshafts}.
 */
public final class MineshaftHud implements HudElement {
	public static final MineshaftHud INSTANCE = new MineshaftHud();
	private static final long COOLDOWN_MS = 30_000L;
	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;
	private static volatile long cooldownEndMs = 0L;

	private MineshaftHud() {}

	public static void register() {
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "mineshaft_hud"),
				INSTANCE
		);
	}

	public static void start() {
		startAt(System.currentTimeMillis());
	}

	static void startAt(long now) {
		cooldownEndMs = now + COOLDOWN_MS;
	}

	public static void reset() {
		cooldownEndMs = 0L;
	}

	static long cooldownEndMsForTests() {
		return cooldownEndMs;
	}

	static void resetForTests() {
		cooldownEndMs = 0L;
	}

	static long remainingMs(long now) {
		return Math.max(0L, cooldownEndMs - now);
	}

	static double hudScale() {
		double s = Config.mineshaftHudScale;
		if (!Double.isFinite(s)) return 1.0;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!Config.mineshaftHudEnabled) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		long remaining = remainingMs(System.currentTimeMillis());
		if (remaining <= 0L) return;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int hx = Config.mineshaftHudX >= 0 ? Config.mineshaftHudX : width / 2;
		int hy = Config.mineshaftHudY >= 0 ? Config.mineshaftHudY : Math.round(height * 0.2f);
		hx = Math.max(0, Math.min(width, hx));
		hy = Math.max(0, Math.min(height, hy));
		renderAt(graphics, client.font, hx, hy, I18n.mineshaftCooldown(remaining / 1000.0));
	}

	/** Renders a preview for the drag/resize screen. */
	public static void renderPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderAt(graphics, client.font, cx, cy, I18n.mineshaftCooldown(COOLDOWN_MS / 1000.0));
	}

	private static void renderAt(GuiGraphicsExtractor graphics, Font font, int cx, int cy, String text) {
		float scale = (float) hudScale();
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		Paint.centeredText(graphics, font, text, 0, -(font.lineHeight / 2), 0xFFFFD27A, true, 0xAA000000);
		graphics.pose().popMatrix();
	}

	public static int hudHalfWidth(Font font) {
		int w = Math.max(20, font.width(I18n.mineshaftCooldown(COOLDOWN_MS / 1000.0)));
		return Math.round(w * (float) hudScale() / 2f) + 8;
	}

	public static int hudHalfHeight(Font font) {
		return Math.max(8, Math.round(font.lineHeight * (float) hudScale() / 2f) + 6);
	}
}
