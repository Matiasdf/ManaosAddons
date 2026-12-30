package com.cointoss;

import java.util.List;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/**
 * Fixed on-screen note shown while the player is inside an enabled waypoint
 * area whose "note" option is on.
 */
public final class WaypointHud implements HudElement {
	public static final WaypointHud INSTANCE = new WaypointHud();
	private static final int PAD_X = 7;
	private static final int PAD_Y = 4;
	private static final int BG = 0x99000000;
	private static final int BORDER = 0x66FFFFFF;

	private WaypointHud() {}

	public static void register() {
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "waypoint_notes"),
				INSTANCE
		);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		List<Waypoints.Note> notes = Waypoints.activeNotes();
		if (notes == null || notes.isEmpty()) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		Font font = client.font;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int maxTextW = Math.max(20, width - 24);
		int widest = 0;
		for (Waypoints.Note note : notes) {
			if (note == null || note.message() == null) continue;
			widest = Math.max(widest, font.width(note.message()));
		}
		int boxW = Math.min(maxTextW, widest) + PAD_X * 2;
		int lineH = font.lineHeight + 2;
		int boxH = notes.size() * lineH + PAD_Y * 2 - 2;
		int bx = (width - boxW) / 2;
		int by = Math.round(height * 0.18f);
		by = Math.max(4, Math.min(height - boxH - 4, by));

		graphics.fill(bx, by, bx + boxW, by + boxH, BG);
		graphics.fill(bx, by, bx + boxW, by + 1, BORDER);
		graphics.fill(bx, by + boxH - 1, bx + boxW, by + boxH, BORDER);
		graphics.fill(bx, by, bx + 1, by + boxH, BORDER);
		graphics.fill(bx + boxW - 1, by, bx + boxW, by + boxH, BORDER);

		int ty = by + PAD_Y;
		int centerX = width / 2;
		for (Waypoints.Note note : notes) {
			if (note == null || note.message() == null || note.message().isEmpty()) continue;
			Paint.centeredFittedText(graphics, font, note.message(), centerX, ty,
					maxTextW, note.color(), true, 0xAA000000);
			ty += lineH;
		}
	}
}
