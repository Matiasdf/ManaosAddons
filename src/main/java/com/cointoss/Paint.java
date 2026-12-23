package com.cointoss;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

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
	 * Builds a styled component from legacy {@code &} / {@code §} formatting codes.
	 * Unstyled text keeps the fallback colour passed to the draw call.
	 */
	public static Component legacyComponent(String value) {
		if (value == null || value.isEmpty()) return Component.empty();
		MutableComponent out = Component.empty();
		Style style = Style.EMPTY;
		StringBuilder segment = new StringBuilder();
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if ((c == '&' || c == '\u00A7') && i + 1 < value.length()) {
				ChatFormatting fmt = ChatFormatting.getByCode(Character.toLowerCase(value.charAt(i + 1)));
				if (fmt != null) {
					if (segment.length() > 0) {
						out.append(Component.literal(segment.toString()).setStyle(style));
						segment.setLength(0);
					}
					if (fmt == ChatFormatting.RESET) {
						style = Style.EMPTY;
					} else if (fmt.ordinal() <= ChatFormatting.WHITE.ordinal()) {
						// A legacy colour code also resets active formatting.
						style = Style.EMPTY.applyLegacyFormat(fmt);
					} else {
						style = style.applyLegacyFormat(fmt);
					}
					i++;
					continue;
				}
			}
			segment.append(c);
		}
		if (segment.length() > 0) {
			out.append(Component.literal(segment.toString()).setStyle(style));
		}
		return out;
	}

	/** One parsed legacy text run: plain text plus its explicit ARGB colour and formatting. */
	private record LegacyRun(String text, int argb, Style style, int width) {}

	/**
	 * Parses {@code &} / {@code §} formatting codes into plain runs. Colours are
	 * kept as opaque ARGB values and applied through the explicit colour argument
	 * when drawing (never through a component's TextColor, whose alpha handling
	 * varies between Minecraft versions and could make coloured text vanish).
	 */
	private static List<LegacyRun> legacyRuns(Font font, String value) {
		List<LegacyRun> runs = new ArrayList<>();
		if (value == null || value.isEmpty()) return runs;

		StringBuilder segment = new StringBuilder();
		int argb = 0; // 0 => use the draw call's fallback colour
		Style style = Style.EMPTY;
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if ((c == '&' || c == '\u00A7') && i + 1 < value.length()) {
				ChatFormatting fmt = ChatFormatting.getByCode(Character.toLowerCase(value.charAt(i + 1)));
				if (fmt != null) {
					if (segment.length() > 0) {
						runs.add(buildRun(font, segment.toString(), argb, style));
						segment.setLength(0);
					}
					if (fmt == ChatFormatting.RESET) {
						argb = 0;
						style = Style.EMPTY;
					} else if (fmt.ordinal() <= ChatFormatting.WHITE.ordinal()) {
						// A legacy colour code also resets active formatting.
						TextColor textColor = TextColor.fromLegacyFormat(fmt);
						int rgb = textColor == null ? 0xFFFFFF : textColor.getValue() & 0xFFFFFF;
						argb = 0xFF000000 | rgb;
						style = Style.EMPTY;
					} else {
						style = style.applyLegacyFormat(fmt);
					}
					i++;
					continue;
				}
			}
			segment.append(c);
		}
		if (segment.length() > 0) {
			runs.add(buildRun(font, segment.toString(), argb, style));
		}
		return runs;
	}

	private static LegacyRun buildRun(Font font, String text, int argb, Style style) {
		Component component = Component.literal(text).setStyle(style);
		int width = style.equals(Style.EMPTY) ? font.width(text) : font.width(component);
		return new LegacyRun(text, argb, style, width);
	}

	private static void drawLegacyRun(GuiGraphicsExtractor g, Font font, LegacyRun run, int x, int y, int argb, boolean shadow) {
		if (argb == 0) return;
		if (run.style().equals(Style.EMPTY)) {
			g.text(font, run.text(), x, y, argb, shadow);
		} else {
			g.text(font, Component.literal(run.text()).setStyle(run.style()), x, y, argb, shadow);
		}
	}

	public static int legacyWidth(Font font, String value) {
		int width = 0;
		for (LegacyRun run : legacyRuns(font, value)) width += run.width();
		return width;
	}

	public static void legacyText(GuiGraphicsExtractor g, Font font, String value, int x, int y, int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) return;
		List<LegacyRun> runs = legacyRuns(font, value);
		int cursorX = x;
		for (LegacyRun run : runs) {
			int mainColor = run.argb() != 0 ? run.argb() : color;
			// Use the vanilla drop shadow: it derives an opaque dark shadow from the
			// text colour (ARGB.scaleRGB) instead of drawing a translucent coloured
			// copy, so coloured legacy runs stay completely solid.
			drawLegacyRun(g, font, run, cursorX, y, mainColor, shadow);
			cursorX += run.width();
		}
	}

	public static void legacyCenteredText(GuiGraphicsExtractor g, Font font, String value, int centerX, int y, int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) return;
		legacyText(g, font, value, centerX - legacyWidth(font, value) / 2, y, color, shadow, shadowColor);
	}

	public static void legacyFittedText(GuiGraphicsExtractor g, Font font, String value, int x, int y, int maxWidth,
			int color, boolean shadow, int shadowColor) {
		if (value == null || value.isEmpty()) return;
		int textW = legacyWidth(font, value);
		if (maxWidth <= 0 || textW <= maxWidth) {
			legacyText(g, font, value, x, y, color, shadow, shadowColor);
			return;
		}
		float scale = maxWidth / (float) textW;
		float yOffset = (font.lineHeight * (1f - scale)) / 2f;
		g.pose().pushMatrix();
		g.pose().translate(x, y + yOffset);
		g.pose().scale(scale, scale);
		legacyText(g, font, value, 0, 0, color, shadow, shadowColor);
		g.pose().popMatrix();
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
