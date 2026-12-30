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
 * On-screen note shown while the player is inside an enabled waypoint area
 * whose note option is on. Each note has its own position and scale and is
 * drawn as plain text: no background and no border.
 */
public final class WaypointHud implements HudElement {
	public static final WaypointHud INSTANCE = new WaypointHud();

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
		for (Waypoints.Note note : notes) {
			if (note == null || note.message() == null || note.message().isBlank()) continue;
			String message = note.message();
			float scale = Math.max(Waypoints.MIN_HUD_SCALE, Math.min(Waypoints.MAX_HUD_SCALE, note.scale()));
			int textW = font.width(message);
			float scaledW = textW * scale;
			float scaledH = font.lineHeight * scale;
			float cx = note.x() * width;
			float top = note.y() * height;
			if (scaledW <= width) {
				cx = Math.max(scaledW / 2f, Math.min(width - scaledW / 2f, cx));
			} else {
				cx = width / 2f;
			}
			top = Math.max(0f, Math.min(Math.max(0f, height - scaledH), top));

			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, top);
			graphics.pose().scale(scale, scale);
			Paint.centeredText(graphics, font, message, 0, 0, note.color(), true, 0x99000000);
			graphics.pose().popMatrix();
		}
	}
}
