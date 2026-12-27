package com.cointoss;

import java.util.List;

import com.cointoss.mixin.ClientTextTooltipAccessor;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.resources.Identifier;
import org.joml.Vector2ic;

/**
 * "Scroll Tooltip" HUD option: while an item tooltip is longer than the screen,
 * the mouse wheel and the up/down arrow keys scroll its contents so the whole
 * tooltip can be read.
 */
public final class TooltipScroll {
	/** Padding added around the text by {@code TooltipRenderUtil} (3 + 9). */
	private static final int BOX_PADDING = 12;
	private static final int SCREEN_MARGIN = 8;
	private static final int MIN_VIEWPORT = 20;

	private static boolean active;
	private static String signature = "";
	private static int scroll;
	private static int maxScroll;
	private static int step = 10;

	private TooltipScroll() {}

	/** Called at the start of every screen frame. */
	public static void beginFrame() {
		if (!active) {
			scroll = 0;
			maxScroll = 0;
			signature = "";
		}
		active = false;
	}

	/**
	 * Called from the tooltip rendering mixin. Returns true when the tooltip was
	 * rendered here (capped and scrollable) and vanilla rendering must be skipped.
	 */
	public static boolean renderTooltip(GuiGraphicsExtractor graphics, Font font,
			List<ClientTooltipComponent> components, int mouseX, int mouseY,
			ClientTooltipPositioner positioner, Identifier id) {
		if (!Config.scrollTooltipEnabled || components == null || components.isEmpty()) {
			active = false;
			scroll = 0;
			maxScroll = 0;
			signature = "";
			return false;
		}
		int maxWidth = 0;
		int sumHeight = 0;
		for (ClientTooltipComponent component : components) {
			int w = component.getWidth(font);
			if (w > maxWidth) maxWidth = w;
			sumHeight += component.getHeight(font);
		}
		int naturalHeight = sumHeight + (components.size() == 1 ? -2 : 0);
		String sig = signature(font, components);
		if (!sig.equals(signature)) {
			signature = sig;
			scroll = 0;
		}
		step = Math.max(8, font.lineHeight + 2);

		int maxContentHeight = Math.max(MIN_VIEWPORT,
				graphics.guiHeight() - SCREEN_MARGIN * 2 - BOX_PADDING * 2);
		int viewportHeight = Math.min(naturalHeight, maxContentHeight);
		maxScroll = Math.max(0, naturalHeight - viewportHeight);
		if (scroll > maxScroll) scroll = maxScroll;
		if (scroll < 0) scroll = 0;
		active = true;
		if (maxScroll <= 0) {
			return false;
		}

		Vector2ic pos = positioner.positionTooltip(graphics.guiWidth(), graphics.guiHeight(),
				mouseX, mouseY, maxWidth, viewportHeight);
		int tx = pos.x();
		int ty = pos.y();
		// Clip the scrolled content to the tooltip's content viewport (with a
		// 1px allowance for text shadows) so text never paints over the frame.
		int left = Math.max(0, tx);
		int top = Math.max(0, ty);
		int right = Math.min(graphics.guiWidth(), tx + maxWidth + 1);
		int bottom = Math.min(graphics.guiHeight(), ty + viewportHeight + 1);

		graphics.pose().pushMatrix();
		try {
			TooltipRenderUtil.extractTooltipBackground(graphics, tx, ty, maxWidth, viewportHeight, id);
			boolean clipped = right > left && bottom > top;
			if (clipped) graphics.enableScissor(left, top, right, bottom);
			try {
				int y = ty - scroll;
				for (int i = 0; i < components.size(); i++) {
					ClientTooltipComponent component = components.get(i);
					component.extractText(graphics, font, tx, y);
					y += component.getHeight(font) + (i == 0 ? 2 : 0);
				}
				y = ty - scroll;
				for (int i = 0; i < components.size(); i++) {
					ClientTooltipComponent component = components.get(i);
					component.extractImage(font, tx, y, maxWidth, naturalHeight, graphics);
					y += component.getHeight(font) + (i == 0 ? 2 : 0);
				}
			} finally {
				if (clipped) graphics.disableScissor();
			}
		} finally {
			graphics.pose().popMatrix();
		}
		return true;
	}

	private static String signature(Font font, List<ClientTooltipComponent> components) {
		StringBuilder sb = new StringBuilder();
		for (ClientTooltipComponent component : components) {
			sb.append(component.getClass().getName()).append('|')
					.append(component.getWidth(font)).append('x').append(component.getHeight(font));
			if (component instanceof ClientTextTooltipAccessor accessor) {
				sb.append('|');
				try {
					accessor.cointoss$getText().accept((index, style, codePoint) -> {
						sb.appendCodePoint(codePoint);
						return true;
					});
				} catch (Throwable ignored) {
				}
			}
			sb.append(';');
		}
		return sb.toString();
	}

	/** Mouse wheel: positive (up) scrolls toward the top. */
	public static boolean handleMouseWheel(double verticalAmount) {
		if (!Config.scrollTooltipEnabled || !active || maxScroll <= 0 || verticalAmount == 0) return false;
		int delta = (int) Math.round(verticalAmount * step);
		if (delta == 0) delta = verticalAmount > 0 ? step : -step;
		scroll = Math.max(0, Math.min(maxScroll, scroll - delta));
		return true;
	}

	/** Up/down arrow keys scroll the visible tooltip. */
	public static boolean handleKey(KeyEvent event) {
		if (!Config.scrollTooltipEnabled || !active || maxScroll <= 0 || event == null) return false;
		int key = event.key();
		if (key == 265) { // GLFW_KEY_UP
			scroll = Math.max(0, scroll - step);
			return true;
		}
		if (key == 264) { // GLFW_KEY_DOWN
			scroll = Math.min(maxScroll, scroll + step);
			return true;
		}
		return false;
	}

	public static int scrollOffset() {
		return scroll;
	}

	public static int maxScroll() {
		return maxScroll;
	}

	public static boolean isActive() {
		return active;
	}

	static void resetForTests() {
		active = false;
		scroll = 0;
		maxScroll = 0;
		signature = "";
	}
}
