package com.cointoss;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Full-screen editor to drag and resize the Mineshaft cooldown HUD. */
public final class MineshaftHudPositionScreen extends Screen {
	private final Screen parent;
	private int cx;
	private int cy;
	private boolean dragging;
	private int dragOffsetX;
	private int dragOffsetY;
	private int doneX, doneY, doneW, doneH;

	public MineshaftHudPositionScreen(Screen parent) {
		super(Component.literal("Mineshaft HUD"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		cx = Config.mineshaftHudX >= 0 ? Config.mineshaftHudX : this.width / 2;
		cy = Config.mineshaftHudY >= 0 ? Config.mineshaftHudY : Math.round(this.height * 0.2f);
		clampCenter();
	}

	private void clampCenter() {
		cx = Math.max(0, Math.min(this.width, cx));
		cy = Math.max(0, Math.min(this.height, cy));
	}

	private void savePosition() {
		clampCenter();
		Config.mineshaftHudX = cx;
		Config.mineshaftHudY = cy;
		Config.save();
	}

	private void adjustScale(double delta) {
		double next = MineshaftHud.hudScale() + delta;
		next = Math.max(0.4, Math.min(4.0, next));
		next = Math.round(next * 100.0) / 100.0;
		if (next != Config.mineshaftHudScale) {
			Config.mineshaftHudScale = next;
			Config.save();
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount != 0) {
			adjustScale(verticalAmount > 0 ? 0.1 : -0.1);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.input();
		if (key == 61 || key == 334) { // = / keypad +
			adjustScale(0.1);
			return true;
		}
		if (key == 45 || key == 333) { // - / keypad -
			adjustScale(-0.1);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		int mx = (int) event.x();
		int my = (int) event.y();
		if (mx >= doneX && mx < doneX + doneW && my >= doneY && my < doneY + doneH) {
			onClose();
			return true;
		}
		int hw = MineshaftHud.hudHalfWidth(this.font);
		int hh = MineshaftHud.hudHalfHeight(this.font);
		boolean inside = Math.abs(mx - cx) <= hw && Math.abs(my - cy) <= hh;
		if (inside) {
			dragOffsetX = cx - mx;
			dragOffsetY = cy - my;
		} else {
			dragOffsetX = 0;
			dragOffsetY = 0;
			cx = mx;
			cy = my;
			clampCenter();
		}
		dragging = true;
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			cx = (int) event.x() + dragOffsetX;
			cy = (int) event.y() + dragOffsetY;
			clampCenter();
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (dragging) {
			dragging = false;
			savePosition();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public void onClose() {
		savePosition();
		if (this.minecraft != null) {
			this.minecraft.setScreenAndShow(this.parent);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0xB0101014);
		Paint.centeredText(graphics, this.font, I18n.mineshaftDragTitle(), this.width / 2, 18, 0xFFF0E4FF, true, 0xAA000000);
		Paint.centeredText(graphics, this.font, I18n.mineshaftDragHint(), this.width / 2, 32, 0xFFBFBFBF, false, 0);
		Paint.centeredText(graphics, this.font, I18n.ragDragSize(MineshaftHud.hudScale()), this.width / 2, 46, 0xFFD8B6FF, false, 0);

		int hw = MineshaftHud.hudHalfWidth(this.font);
		int hh = MineshaftHud.hudHalfHeight(this.font);
		int bx = cx - hw;
		int by = cy - hh;
		int bw = hw * 2;
		int bh = hh * 2;
		graphics.fill(bx, by, bx + bw, by + 1, 0xFFB06CFF);
		graphics.fill(bx, by + bh - 1, bx + bw, by + bh, 0xFFB06CFF);
		graphics.fill(bx, by, bx + 1, by + bh, 0xFFB06CFF);
		graphics.fill(bx + bw - 1, by, bx + bw, by + bh, 0xFFB06CFF);

		MineshaftHud.renderPreview(graphics, cx, cy);

		String done = I18n.ragDragSave();
		doneW = Math.max(120, this.font.width(done) + 24);
		doneH = 22;
		doneX = this.width / 2 - doneW / 2;
		doneY = this.height - 38;
		graphics.fill(doneX, doneY, doneX + doneW, doneY + doneH, 0xFF5A2F7A);
		graphics.fill(doneX, doneY, doneX + doneW, doneY + 1, 0xFFB06CFF);
		graphics.fill(doneX, doneY + doneH - 1, doneX + doneW, doneY + doneH, 0xFFB06CFF);
		Paint.centeredText(graphics, this.font, done, this.width / 2, doneY + 7, 0xFFEAEAEA, false, 0);

		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
	}
}
