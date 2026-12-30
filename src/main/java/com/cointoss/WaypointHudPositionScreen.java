package com.cointoss;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Full-screen editor to drag and resize a waypoint's on-screen note. */
public final class WaypointHudPositionScreen extends Screen {
	private final Screen parent;
	private final int waypointId;
	private float cx;
	private float top;
	private boolean dragging;
	private int dragOffsetX;
	private int dragOffsetY;
	private int doneX, doneY, doneW, doneH;

	public WaypointHudPositionScreen(Screen parent, int waypointId) {
		super(Component.literal("Waypoint HUD"));
		this.parent = parent;
		this.waypointId = waypointId;
	}

	@Override
	protected void init() {
		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		cx = (wp != null ? Waypoints.clamp01(wp.hudX) : 0.5f) * this.width;
		top = (wp != null ? Waypoints.clamp01(wp.hudY) : 0.18f) * this.height;
		clampPosition();
	}

	private String previewMessage() {
		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		if (wp == null) return "Waypoint";
		String msg = wp.hudMessage == null ? "" : wp.hudMessage;
		return msg.isBlank() ? wp.displayName() : msg;
	}

	private float previewScale() {
		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		return Waypoints.clampHudScale(wp == null ? 1.0f : wp.hudScale);
	}

	private void clampPosition() {
		if (this.font == null) return;
		float scale = previewScale();
		float scaledW = this.font.width(previewMessage()) * scale;
		float scaledH = this.font.lineHeight * scale;
		if (scaledW <= this.width) {
			cx = Math.max(scaledW / 2f, Math.min(this.width - scaledW / 2f, cx));
		} else {
			cx = this.width / 2f;
		}
		top = Math.max(0f, Math.min(Math.max(0f, this.height - scaledH), top));
	}

	private void savePosition() {
		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		if (wp == null) return;
		clampPosition();
		if (this.width > 0) wp.hudX = Waypoints.clamp01(cx / this.width);
		if (this.height > 0) wp.hudY = Waypoints.clamp01(top / this.height);
		Waypoints.save();
	}

	private void adjustScale(float delta) {
		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		if (wp == null) return;
		float next = Waypoints.clampHudScale(wp.hudScale) + delta;
		next = Math.max(Waypoints.MIN_HUD_SCALE, Math.min(Waypoints.MAX_HUD_SCALE, next));
		next = Math.round(next * 100f) / 100f;
		if (next != wp.hudScale) {
			wp.hudScale = next;
			clampPosition();
			Waypoints.save();
		}
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (verticalAmount != 0) {
			adjustScale(verticalAmount > 0 ? 0.1f : -0.1f);
			return true;
		}
		return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int key = event.input();
		if (key == 61 || key == 334) { // = / keypad +
			adjustScale(0.1f);
			return true;
		}
		if (key == 45 || key == 333) { // - / keypad -
			adjustScale(-0.1f);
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
		float scale = previewScale();
		float scaledW = this.font.width(previewMessage()) * scale;
		float scaledH = this.font.lineHeight * scale;
		float left = cx - scaledW / 2f - 4f;
		float boxTop = top - 4f;
		if (mx >= left && mx <= left + scaledW + 8f && my >= boxTop && my <= boxTop + scaledH + 8f) {
			dragOffsetX = Math.round(cx - mx);
			dragOffsetY = Math.round(top - my);
			dragging = true;
		}
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragging) {
			cx = (float) event.x() + dragOffsetX;
			top = (float) event.y() + dragOffsetY;
			clampPosition();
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
		Paint.centeredText(graphics, this.font, I18n.wpDragTitle(), this.width / 2, 18, 0xFFF0E4FF, true, 0xAA000000);
		Paint.centeredText(graphics, this.font, I18n.wpDragHint(), this.width / 2, 32, 0xFFBFBFBF, false, 0);
		Paint.centeredText(graphics, this.font, I18n.wpDragSize(previewScale()), this.width / 2, 46, 0xFFD8B6FF, false, 0);

		Waypoints.Waypoint wp = Waypoints.byId(waypointId);
		int color = wp == null ? 0xFFFFFFFF : Waypoints.fullColor(wp.rgb());
		String message = previewMessage();
		float scale = previewScale();
		float scaledW = this.font.width(message) * scale;
		float scaledH = this.font.lineHeight * scale;

		// Editor-only outline around the text (the real HUD note has no box/border).
		int bx = Math.round(cx - scaledW / 2f) - 4;
		int by = Math.round(top) - 4;
		int bw = Math.round(scaledW) + 8;
		int bh = Math.round(scaledH) + 8;
		graphics.fill(bx, by, bx + bw, by + 1, 0xFFB06CFF);
		graphics.fill(bx, by + bh - 1, bx + bw, by + bh, 0xFFB06CFF);
		graphics.fill(bx, by, bx + 1, by + bh, 0xFFB06CFF);
		graphics.fill(bx + bw - 1, by, bx + bw, by + bh, 0xFFB06CFF);

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, top);
		graphics.pose().scale(scale, scale);
		Paint.centeredText(graphics, this.font, message, 0, 0, color, true, 0x99000000);
		graphics.pose().popMatrix();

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
