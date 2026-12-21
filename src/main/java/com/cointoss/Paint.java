package com.cointoss;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * Small drawing helpers. Everything is drawn with plain rectangles / text so the
 * mod does not depend on any custom texture or render pipeline.
 */
public final class Paint {
	private Paint() {
	}

	public static float clamp(float value, float min, float max) {
		return value < min ? min : (value > max ? max : value);
	}

	public static int argb(float alpha, int r, int g, int b) {
		int a = Math.round(clamp(alpha, 0f, 1f) * 255f);
		return (a << 24) | ((r & 255) << 16) | ((g & 255) << 8) | (b & 255);
	}

	public static int withAlpha(int color, float alpha) {
		int a = Math.round(clamp(alpha, 0f, 1f) * 255f);
		return (color & 0x00FFFFFF) | (a << 24);
	}

	public static int lerp(int from, int to, float t) {
		t = clamp(t, 0f, 1f);
		int a = lerpChannel(from >>> 24, to >>> 24, t);
		int r = lerpChannel((from >> 16) & 255, (to >> 16) & 255, t);
		int g = lerpChannel((from >> 8) & 255, (to >> 8) & 255, t);
		int b = lerpChannel(from & 255, to & 255, t);
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static int lerpChannel(int from, int to, float t) {
		return Math.round(from + (to - from) * t);
	}

	/** Filled ellipse built from 1px horizontal strips. */
	public static void ellipse(GuiGraphicsExtractor g, float cx, float cy, float rx, float ry, int color) {
		if (rx <= 0.05f || ry <= 0.05f) {
			return;
		}

		for (float dy = -ry; dy < ry; dy += 1f) {
			float n = (dy + 0.5f) / ry;
			float k = 1f - n * n;

			if (k <= 0f) {
				continue;
			}

			float half = (float) Math.sqrt(k) * rx;
			int x1 = Math.round(cx - half);
			int x2 = Math.round(cx + half);

			if (x2 <= x1) {
				x2 = x1 + 1;
			}

			int y = Math.round(cy + dy);
			g.fill(x1, y, x2, y + 1, color);
		}
	}

	/** Filled ellipse with a top-to-bottom gradient. */
	public static void shadedEllipse(GuiGraphicsExtractor g, float cx, float cy, float rx, float ry, int top, int bottom) {
		if (rx <= 0.05f || ry <= 0.05f) {
			return;
		}

		for (float dy = -ry; dy < ry; dy += 1f) {
			float n = (dy + 0.5f) / ry;
			float k = 1f - n * n;

			if (k <= 0f) {
				continue;
			}

			float half = (float) Math.sqrt(k) * rx;
			int x1 = Math.round(cx - half);
			int x2 = Math.round(cx + half);

			if (x2 <= x1) {
				x2 = x1 + 1;
			}

			int y = Math.round(cy + dy);
			g.fill(x1, y, x2, y + 1, lerp(top, bottom, (n + 1f) * 0.5f));
		}
	}

	public static void text(GuiGraphicsExtractor g, Font font, String value, int x, int y, int color, boolean shadow, int shadowColor) {
		if (shadow) {
			g.text(font, value, x + 1, y + 1, shadowColor);
		}

		g.text(font, value, x, y, color);
	}

	public static void centeredText(GuiGraphicsExtractor g, Font font, String value, int centerX, int y, int color, boolean shadow, int shadowColor) {
		text(g, font, value, centerX - font.width(value) / 2, y, color, shadow, shadowColor);
	}

	/**
	 * Compatibility helper. Text must never be truncated in this mod, so this
	 * always returns the complete string. Use {@link #fittedText} / {@link
	 * #centeredFittedText} to draw long text scaled down inside a width.
	 */
	public static String fit(Font font, String value, int maxWidth) {
		return value == null ? "" : value;
	}

	/**
	 * Draws the text scaled down uniformly (same factor on X and Y) so it is
	 * never stretched/distorted horizontally. Only used when the text is wider
	 * than {@code maxWidth}.
	 */
	private static void scaledText(GuiGraphicsExtractor g, Font font, String value, float x, float y,
			float scale, int color, boolean shadow, int shadowColor) {
		// Keep the text vertically centered on its original line when it shrinks.
		float yOffset = (font.lineHeight * (1f - scale)) / 2f;
		g.pose().pushMatrix();
		g.pose().translate(x, y + yOffset);
		g.pose().scale(scale, scale);
		if (shadow) {
			g.text(font, value, 1, 1, shadowColor);
		}
		g.text(font, value, 0, 0, color);
		g.pose().popMatrix();
	}

	/** Draws the complete text, scaling it down uniformly only when it exceeds {@code maxWidth}. */
	public static void fittedText(GuiGraphicsExtractor g, Font font, String value, int x, int y, int maxWidth,
			int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) {
			return;
		}
		int textW = font.width(value);
		if (maxWidth <= 0 || textW <= maxWidth) {
			text(g, font, value, x, y, color, shadow, shadowColor);
			return;
		}
		float scale = maxWidth / (float) textW;
		scaledText(g, font, value, x, y, scale, color, shadow, shadowColor);
	}

	/** Centered variant of {@link #fittedText}: always shows the full text. */
	public static void centeredFittedText(GuiGraphicsExtractor g, Font font, String value, int centerX, int y,
			int maxWidth, int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) {
			return;
		}
		int textW = font.width(value);
		if (maxWidth <= 0 || textW <= maxWidth) {
			centeredText(g, font, value, centerX, y, color, shadow, shadowColor);
			return;
		}
		float scale = maxWidth / (float) textW;
		scaledText(g, font, value, centerX - maxWidth / 2f, y, scale, color, shadow, shadowColor);
	}

	/** Draws the complete text right-aligned at {@code rightX}, shrinking it only when needed. */
	public static void rightFittedText(GuiGraphicsExtractor g, Font font, String value, int rightX, int y,
			int maxWidth, int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) {
			return;
		}
		int textW = font.width(value);
		if (maxWidth <= 0 || textW <= maxWidth) {
			text(g, font, value, rightX - textW, y, color, shadow, shadowColor);
			return;
		}
		fittedText(g, font, value, rightX - maxWidth, y, maxWidth, color, shadow, shadowColor);
	}
}
