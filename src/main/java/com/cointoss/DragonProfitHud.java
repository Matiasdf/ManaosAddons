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
 * Movable and resizable HUD card for the Dragon Profit Tracker. Shows one row
 * per dragon item as {@code x{total} {item}} with its duplicated (green) and
 * deleted (red) counts.
 */
public final class DragonProfitHud implements HudElement {
	public static final DragonProfitHud INSTANCE = new DragonProfitHud();
	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;
	private static final int PAD = 6;
	private static final int NAME_MAX = 150;
	private static final int MAX_ROWS = 8;
	private static final int BG = 0xD0101014;
	private static final int BORDER = 0xFFB06CFF;
	private static final int TITLE_COLOR = 0xFFF0E4FF;
	private static final int DRAGON_COUNT_COLOR = 0xFFD9B3FF;
	private static final int DROPPED_COLOR = 0xFF66DD77;
	private static final int DELETED_COLOR = 0xFFDD6666;
	private static final int DIM_COLOR = 0xFF9A9A9A;

	private DragonProfitHud() {}

	public static void register() {
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "dragon_profit_hud"),
				INSTANCE
		);
	}

	static double hudScale() {
		double s = Config.dragonProfitHudScale;
		if (!Double.isFinite(s)) return 1.0;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	private record Layout(int width, int height, List<DragonProfitTracker.Entry> rows, int hidden,
			int dragonsDown, int lineStep, boolean inventoryMode) {}

	private static String rowLabel(DragonProfitTracker.Entry e) {
		return "x" + e.total() + " " + e.name();
	}

	private static Layout layout(Font font) {
		DragonProfitTracker.Scope scope = DragonProfitTracker.activeScope();
		List<DragonProfitTracker.Entry> all = DragonProfitTracker.list(scope);
		int dragonsDown = DragonProfitTracker.dragonsDown(scope);
		int rowCount = Math.min(MAX_ROWS, all.size());
		List<DragonProfitTracker.Entry> rows = rowCount > 0 ? all.subList(0, rowCount) : List.of();
		int hidden = Math.max(0, all.size() - rowCount);
		boolean inventoryMode = DragonProfitTracker.isInventoryMode();

		String title = I18n.titleDragonProfit();
		String dragonsLabel = I18n.dragonDowns(dragonsDown);
		int innerW = Math.max(font.width(title), font.width(dragonsLabel));
		if (rows.isEmpty()) {
			innerW = Math.max(innerW, font.width(I18n.dragonNoEntries()));
		}
		for (DragonProfitTracker.Entry e : rows) {
			int nameW = Math.min(NAME_MAX, font.width(rowLabel(e)));
			if (inventoryMode) {
				innerW = Math.max(innerW, nameW);
			} else {
				int dropW = font.width("+" + e.dropped());
				int delW = font.width("-" + e.deleted());
				innerW = Math.max(innerW, nameW + 12 + dropW + 8 + delW);
			}
		}
		if (hidden > 0) {
			innerW = Math.max(innerW, font.width(I18n.dragonMore(hidden)));
		}
		int width = Math.max(160, innerW + PAD * 2);
		int lineStep = font.lineHeight + 2;
		int lines = 2 + Math.max(1, rows.size()) + (hidden > 0 ? 1 : 0);
		int height = PAD * 2 + lines * lineStep;
		return new Layout(width, height, rows, hidden, dragonsDown, lineStep, inventoryMode);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!Config.dragonProfitHudEnabled) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int cx = Config.dragonProfitHudX >= 0 ? Config.dragonProfitHudX : width / 2;
		int cy = Config.dragonProfitHudY >= 0 ? Config.dragonProfitHudY : Math.round(height * 0.34f);
		cx = Math.max(0, Math.min(width, cx));
		cy = Math.max(0, Math.min(height, cy));
		renderAt(graphics, client.font, cx, cy);
	}

	/** Renders a preview for the drag/resize screen. */
	public static void renderPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderAt(graphics, client.font, cx, cy);
	}

	private static void renderAt(GuiGraphicsExtractor graphics, Font font, int cx, int cy) {
		Layout l = layout(font);
		float scale = (float) hudScale();
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate(-l.width() / 2f, -l.height() / 2f);

		graphics.fill(0, 0, l.width(), l.height(), BG);
		// 1px accent border
		graphics.fill(0, 0, l.width(), 1, BORDER);
		graphics.fill(0, l.height() - 1, l.width(), l.height(), BORDER);
		graphics.fill(0, 0, 1, l.height(), BORDER);
		graphics.fill(l.width() - 1, 0, l.width(), l.height(), BORDER);

		int y = PAD;
		Paint.fittedText(graphics, font, I18n.titleDragonProfit(), PAD, y, l.width() - PAD * 2,
				TITLE_COLOR, true, 0xAA000000);
		y += l.lineStep();
		Paint.fittedText(graphics, font, I18n.dragonDowns(l.dragonsDown()), PAD, y, l.width() - PAD * 2,
				DRAGON_COUNT_COLOR, false, 0);
		y += l.lineStep();

		if (l.rows().isEmpty()) {
			Paint.fittedText(graphics, font, I18n.dragonNoEntries(), PAD, y, l.width() - PAD * 2,
					DIM_COLOR, false, 0);
		} else {
			for (DragonProfitTracker.Entry e : l.rows()) {
				int labelMax = l.inventoryMode() ? l.width() - PAD * 2 : NAME_MAX;
				Paint.fittedText(graphics, font, rowLabel(e), PAD, y, labelMax, e.color(), false, 0);
				if (!l.inventoryMode()) {
					String dropText = "+" + e.dropped();
					String delText = "-" + e.deleted();
					int delW = font.width(delText);
					int dropW = font.width(dropText);
					int dropX = l.width() - PAD - delW - 8 - dropW;
					int delX = l.width() - PAD - delW;
					Paint.text(graphics, font, dropText, dropX, y, DROPPED_COLOR, false, 0);
					Paint.text(graphics, font, delText, delX, y, DELETED_COLOR, false, 0);
				}
				y += l.lineStep();
			}
			if (l.hidden() > 0) {
				Paint.fittedText(graphics, font, I18n.dragonMore(l.hidden()), PAD, y,
						l.width() - PAD * 2, DIM_COLOR, false, 0);
			}
		}
		graphics.pose().popMatrix();
	}

	public static int hudHalfWidth(Font font) {
		Layout l = layout(font);
		return Math.round(l.width() * (float) hudScale() / 2f) + 4;
	}

	public static int hudHalfHeight(Font font) {
		Layout l = layout(font);
		return Math.round(l.height() * (float) hudScale() / 2f) + 4;
	}
}
