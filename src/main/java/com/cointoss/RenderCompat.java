package com.cointoss;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Cross-version GUI texture blitting.
 *
 * <p>Minecraft 26.2 and 26.3 ship the GUI render pipeline under different classes
 * ({@code com.mojang.blaze3d.pipeline.RenderPipeline} vs
 * {@code com.mojang.renderpearl.api.pipeline.RenderPipeline}). A jar compiled against
 * one version cannot link a direct {@code RenderPipelines.GUI_TEXTURED} field access
 * on the other (the field descriptor changes), which caused a {@link NoSuchFieldError}
 * at runtime and aborted the coin animation as soon as the win effect tried to blit
 * the falling coins. Resolve the pipeline and the matching {@code blit} overload
 * reflectively so a single jar works on both versions.
 */
final class RenderCompat {
	private static boolean initialized;
	private static Object guiTexturedPipeline;
	private static Method blitMethod;

	private RenderCompat() {}

	private static synchronized void init() {
		if (initialized) return;
		initialized = true;
		try {
			Field field = RenderPipelines.class.getField("GUI_TEXTURED");
			Object pipeline = field.get(null);
			if (pipeline == null) return;
			for (Method method : GuiGraphicsExtractor.class.getMethods()) {
				if (!method.getName().equals("blit")) continue;
				Class<?>[] p = method.getParameterTypes();
				if (p.length == 13
						&& p[0].isInstance(pipeline)
						&& p[1] == Identifier.class
						&& p[2] == int.class && p[3] == int.class
						&& p[4] == float.class && p[5] == float.class
						&& p[6] == int.class && p[7] == int.class
						&& p[8] == int.class && p[9] == int.class
						&& p[10] == int.class && p[11] == int.class
						&& p[12] == int.class) {
					method.setAccessible(true);
					guiTexturedPipeline = pipeline;
					blitMethod = method;
					return;
				}
			}
		} catch (Throwable ignored) {
			// Leave blitMethod null; callers skip drawing the texture.
		}
	}

	static boolean available() {
		if (!initialized) init();
		return blitMethod != null && guiTexturedPipeline != null;
	}

	static boolean blit(GuiGraphicsExtractor graphics, Identifier texture,
			int x, int y, float u, float v,
			int width, int height, int texWidth, int texHeight,
			int uWidth, int vHeight, int color) {
		if (!initialized) init();
		Method method = blitMethod;
		Object pipeline = guiTexturedPipeline;
		if (graphics == null || method == null || pipeline == null) return false;
		try {
			method.invoke(graphics, pipeline, texture, x, y, u, v,
					width, height, texWidth, texHeight, uWidth, vHeight, color);
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}
}
