package com.cointoss;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.mojang.blaze3d.platform.NativeImage;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Femme Soule Mode (50/50 tab): on every coin win a small animated character
 * appears on the right side of the screen with sparkles; after ~2 seconds it
 * starts floating slowly in a random direction and bounces off the screen
 * edges like a DVD logo. Characters accumulate on consecutive wins. On a loss
 * every character freezes for 2 seconds and then explodes one by one.
 */
public final class FemmeSoule implements HudElement {
	public static final FemmeSoule INSTANCE = new FemmeSoule();

	private static final String GIF_RESOURCE = "/assets/cointoss/textures/gui/femme.gif";
	private static final float DISPLAY_HEIGHT = 60f;
	private static final long SPARKLE_MS = 2000L;
	private static final long FREEZE_MS = 2000L;
	private static final long EXPLODE_STAGGER_MS = 220L;
	private static final long EXPLODE_MS = 500L;
	private static final float MIN_SPEED = 16f; // pixels per second
	private static final float MAX_SPEED = 28f;
	private static final int EDGE_MARGIN = 4;
	private static final int MAX_CHARACTERS = 64;

	private static final class Character {
		float x;
		float y;
		float vx;
		float vy;
		boolean placed;
		boolean moving;
		long spawnAt;
		long animMs;
		long frozenUntil;
		long explodeAt; // 0 => not exploding
		int explodeSeed;
	}

	private static final List<Character> CHARACTERS = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static long lastFrameNanos = 0L;

	// Decoded GIF frames (full canvas, ARGB) and per-frame durations in ms.
	private static boolean decodeAttempted;
	private static int gifWidth = 0;
	private static int gifHeight = 0;
	private static int[][] framePixels;
	private static int[] frameDelaysMs;
	private static int totalAnimMs = 1;
	private static List<Identifier> frameTextures;

	private FemmeSoule() {}

	public static void register() {
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "femme_soule"),
				INSTANCE
		);
	}

	/** Removes every active character (used when the toggle is turned off). */
	public static void clear() {
		synchronized (CHARACTERS) {
			CHARACTERS.clear();
			lastFrameNanos = 0L;
		}
	}

	/** Called when a coin flip lands. */
	public static void onResult(boolean win) {
		onResultAt(win, System.currentTimeMillis());
	}

	static void onResultAt(boolean win, long now) {
		if (!Config.femmeSouleEnabled) return;
		synchronized (CHARACTERS) {
			if (win) {
				if (CHARACTERS.size() >= MAX_CHARACTERS) CHARACTERS.remove(0);
				Character c = new Character();
				c.spawnAt = now;
				c.animMs = totalAnimMs > 0 ? RANDOM.nextInt(totalAnimMs) : 0L;
				c.explodeSeed = RANDOM.nextInt(100_000);
				CHARACTERS.add(c);
			} else {
				if (CHARACTERS.isEmpty()) return;
				long freezeEnd = now + FREEZE_MS;
				int index = 0;
				for (Character c : CHARACTERS) {
					c.frozenUntil = freezeEnd;
					c.explodeAt = freezeEnd + index * EXPLODE_STAGGER_MS;
					c.moving = false;
					index++;
				}
			}
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		try {
			renderSafe(graphics);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic rendering.
		}
	}

	private static void renderSafe(GuiGraphicsExtractor graphics) {
		if (!Config.femmeSouleEnabled) {
			clear();
			return;
		}
		if (graphics == null) return;
		if (!ensureTextures()) return;

		int screenW = graphics.guiWidth();
		int screenH = graphics.guiHeight();
		if (screenW <= 0 || screenH <= 0) return;

		long now = System.currentTimeMillis();
		long nowNanos = System.nanoTime();
		float dt = 0f;
		if (lastFrameNanos > 0L) {
			dt = Math.min(0.1f, Math.max(0f, (nowNanos - lastFrameNanos) / 1_000_000_000f));
		}
		lastFrameNanos = nowNanos;

		float aspect = gifHeight <= 0 ? 1f : gifWidth / (float) gifHeight;
		float displayH = Math.min(DISPLAY_HEIGHT, screenH * 0.25f);
		float displayW = displayH * aspect;
		int drawW = Math.max(1, Math.round(displayW));
		int drawH = Math.max(1, Math.round(displayH));
		float maxX = Math.max(0f, screenW - displayW);
		float maxY = Math.max(0f, screenH - displayH);

		synchronized (CHARACTERS) {
			if (CHARACTERS.isEmpty()) return;

			// Update state.
			Iterator<Character> it = CHARACTERS.iterator();
			while (it.hasNext()) {
				Character c = it.next();
				if (!c.placed) {
					c.placed = true;
					c.x = Math.max(EDGE_MARGIN, screenW - displayW - 14f - RANDOM.nextInt(8));
					float spawnY = screenH * 0.16f + RANDOM.nextFloat() * Math.max(1f, screenH * 0.56f);
					c.y = Math.max(EDGE_MARGIN, Math.min(Math.max(EDGE_MARGIN, maxY - EDGE_MARGIN), spawnY));
				}

				if (c.explodeAt > 0L) {
					if (now >= c.explodeAt && now - c.explodeAt >= EXPLODE_MS) {
						it.remove();
						continue;
					}
					// Frozen until explodeAt, then exploding (no movement/animation).
				} else if (c.frozenUntil > now) {
					// Frozen by a loss; wait for the 2 second freeze.
				} else {
					c.animMs += Math.round(dt * 1000f);
					if (!c.moving) {
						if (now - c.spawnAt >= SPARKLE_MS) {
							c.moving = true;
							double angle = RANDOM.nextDouble() * Math.PI * 2.0;
							float speed = MIN_SPEED + RANDOM.nextFloat() * (MAX_SPEED - MIN_SPEED);
							c.vx = (float) Math.cos(angle) * speed;
							c.vy = (float) Math.sin(angle) * speed;
						}
					}
					if (c.moving) {
						c.x += c.vx * dt;
						c.y += c.vy * dt;
						if (c.x < 0f) { c.x = 0f; c.vx = Math.abs(c.vx); }
						else if (c.x > maxX) { c.x = maxX; c.vx = -Math.abs(c.vx); }
						if (c.y < 0f) { c.y = 0f; c.vy = Math.abs(c.vy); }
						else if (c.y > maxY) { c.y = maxY; c.vy = -Math.abs(c.vy); }
					}
				}

				// Keep inside the screen if the resolution changed.
				c.x = Math.max(0f, Math.min(maxX, c.x));
				c.y = Math.max(0f, Math.min(maxY, c.y));
			}

			// Draw characters.
			for (Character c : CHARACTERS) {
				drawCharacter(graphics, c, now, displayW, displayH, drawW, drawH);
			}
		}
	}

	private static void drawCharacter(GuiGraphicsExtractor g, Character c, long now,
			float displayW, float displayH, int drawW, int drawH) {
		float alpha = 1f;
		float scale = 1f;
		boolean exploding = false;
		if (c.explodeAt > 0L && now >= c.explodeAt) {
			exploding = true;
			float p = Paint.clamp((now - c.explodeAt) / (float) EXPLODE_MS, 0f, 1f);
			alpha = 1f - p;
			scale = 1f + p * 0.30f;
		}

		if (alpha > 0.01f) {
			Identifier tex = textureForFrame(frameIndexAt(c.animMs));
			if (tex != null) {
				float cx = c.x + displayW / 2f;
				float cy = c.y + displayH / 2f;
				g.pose().pushMatrix();
				g.pose().translate(cx, cy);
				g.pose().scale(scale, scale);
				RenderCompat.blit(g, tex, -drawW / 2, -drawH / 2, 0f, 0f,
						drawW, drawH, gifWidth, gifHeight, gifWidth, gifHeight, ARGB.white(alpha));
				g.pose().popMatrix();
			}
		}

		float cx = c.x + displayW / 2f;
		float cy = c.y + displayH / 2f;
		boolean frozen = c.frozenUntil > now || (c.explodeAt > 0L && now < c.explodeAt);
		if (!frozen && !exploding && now - c.spawnAt < SPARKLE_MS) {
			drawSparkles(g, cx, cy, displayW, displayH, now);
		}
		if (exploding) {
			float p = Paint.clamp((now - c.explodeAt) / (float) EXPLODE_MS, 0f, 1f);
			drawExplosion(g, cx, cy, p, c.explodeSeed);
		}
	}

	private static void drawSparkles(GuiGraphicsExtractor g, float cx, float cy, float w, float h, long now) {
		for (int i = 0; i < 6; i++) {
			double angle = i * Math.PI * 2.0 / 6.0 + now * 0.0012;
			float radius = Math.max(w, h) * (0.58f + 0.08f * (float) Math.sin(now * 0.006 + i));
			float sx = cx + (float) Math.cos(angle) * radius;
			float sy = cy + (float) Math.sin(angle) * radius * 0.8f;
			float twinkle = 0.5f + 0.5f * (float) Math.sin(now * 0.012 + i * 1.7);
			if (twinkle < 0.18f) continue;
			int color = Paint.argb(twinkle, 255, 235, 160);
			int len = 2 + Math.round(twinkle * 2f);
			int ix = Math.round(sx);
			int iy = Math.round(sy);
			g.fill(ix - len, iy, ix + len + 1, iy + 1, color);
			g.fill(ix, iy - len, ix + 1, iy + len + 1, color);
			if (twinkle > 0.65f) {
				Paint.ellipse(g, sx, sy, 1.2f, 1.2f, Paint.argb(twinkle, 255, 255, 255));
			}
		}
	}

	private static void drawExplosion(GuiGraphicsExtractor g, float cx, float cy, float p, int seed) {
		float fade = 1f - Paint.clamp(p, 0f, 1f);
		if (fade <= 0.01f) return;
		Paint.ellipse(g, cx, cy, 6f + p * 26f, 6f + p * 26f,
				Paint.argb(fade * 0.45f, 255, 210, 122));
		Random r = new Random(seed);
		int[] colors = {0xFFFFE08A, 0xFFFF8AC8, 0xFFFFFFFF, 0xFFFF5A5A, 0xFFB06CFF};
		for (int i = 0; i < 14; i++) {
			double angle = r.nextDouble() * Math.PI * 2.0;
			float dist = 6f + p * (18f + r.nextFloat() * 34f);
			float px = cx + (float) Math.cos(angle) * dist;
			float py = cy + (float) Math.sin(angle) * dist;
			float size = 2f + r.nextFloat() * 2.5f * (1f - p * 0.5f);
			int rgb = colors[i % colors.length] & 0x00FFFFFF;
			int color = (Math.round(fade * 255f) << 24) | rgb;
			Paint.ellipse(g, px, py, size, size, color);
		}
	}

	private static Identifier textureForFrame(int frame) {
		if (frameTextures == null || frameTextures.isEmpty()) return null;
		int idx = Math.max(0, Math.min(frameTextures.size() - 1, frame));
		return frameTextures.get(idx);
	}

	private static int frameIndexAt(long animMs) {
		if (frameDelaysMs == null || frameDelaysMs.length == 0 || totalAnimMs <= 0) return 0;
		long t = Math.floorMod(animMs, (long) totalAnimMs);
		int acc = 0;
		for (int i = 0; i < frameDelaysMs.length; i++) {
			acc += frameDelaysMs[i];
			if (t < acc) return i;
		}
		return frameDelaysMs.length - 1;
	}

	private static synchronized void ensureDecoded() {
		if (decodeAttempted) return;
		decodeAttempted = true;
		try (InputStream in = FemmeSoule.class.getResourceAsStream(GIF_RESOURCE)) {
			if (in == null) return;
			decodeGif(in.readAllBytes());
		} catch (Throwable ignored) {
			framePixels = null;
		}
	}

	private static void decodeGif(byte[] bytes) throws Exception {
		ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
		try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			reader.setInput(iis, false, false);
			int count = reader.getNumImages(true);
			if (count <= 0) return;
			int canvasW = reader.getWidth(0);
			int canvasH = reader.getHeight(0);
			if (canvasW <= 0 || canvasH <= 0) return;

			int[] canvas = new int[canvasW * canvasH];
			int[] previous = new int[canvasW * canvasH];
			int[][] frames = new int[count][];
			int[] delays = new int[count];

			for (int i = 0; i < count; i++) {
				BufferedImage img = reader.read(i);
				IIOMetadata meta = reader.getImageMetadata(i);
				int left = 0, top = 0, disposal = 1, delayCs = 0;
				if (meta != null) {
					Node tree = meta.getAsTree("javax_imageio_gif_image_1.0");
					for (Node n = tree.getFirstChild(); n != null; n = n.getNextSibling()) {
						if ("ImageDescriptor".equals(n.getNodeName())) {
							NamedNodeMap a = n.getAttributes();
							left = intAttr(a, "imageLeftPosition", 0);
							top = intAttr(a, "imageTopPosition", 0);
						} else if ("GraphicControlExtension".equals(n.getNodeName())) {
							NamedNodeMap a = n.getAttributes();
							String d = strAttr(a, "disposalMethod");
							if ("restoreToBackgroundColor".equalsIgnoreCase(d)) disposal = 2;
							else if ("restoreToPrevious".equalsIgnoreCase(d)) disposal = 3;
							else disposal = 1;
							delayCs = intAttr(a, "delayTime", 0);
						}
					}
				}

				System.arraycopy(canvas, 0, previous, 0, canvas.length);

				int iw = img.getWidth();
				int ih = img.getHeight();
				for (int y = 0; y < ih; y++) {
					int cy = top + y;
					if (cy < 0 || cy >= canvasH) continue;
					int row = cy * canvasW;
					for (int x = 0; x < iw; x++) {
						int cx = left + x;
						if (cx < 0 || cx >= canvasW) continue;
						int p = img.getRGB(x, y);
						if ((p >>> 24) != 0) canvas[row + cx] = p;
					}
				}

				frames[i] = canvas.clone();
				delays[i] = delayCs > 0 ? Math.max(10, delayCs * 10) : 100;

				if (disposal == 2) {
					for (int y = 0; y < ih; y++) {
						int cy = top + y;
						if (cy < 0 || cy >= canvasH) continue;
						int row = cy * canvasW;
						for (int x = 0; x < iw; x++) {
							int cx = left + x;
							if (cx >= 0 && cx < canvasW) canvas[row + cx] = 0;
						}
					}
				} else if (disposal == 3) {
					System.arraycopy(previous, 0, canvas, 0, canvas.length);
				}
			}

			int total = 0;
			for (int d : delays) total += d;
			gifWidth = canvasW;
			gifHeight = canvasH;
			framePixels = frames;
			frameDelaysMs = delays;
			totalAnimMs = Math.max(1, total);
		} finally {
			reader.dispose();
		}
	}

	private static String strAttr(NamedNodeMap a, String name) {
		Node n = a == null ? null : a.getNamedItem(name);
		return n == null ? "" : n.getNodeValue();
	}

	private static int intAttr(NamedNodeMap a, String name, int fallback) {
		try {
			return Integer.parseInt(strAttr(a, name));
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static synchronized boolean ensureTextures() {
		if (frameTextures != null && !frameTextures.isEmpty()) return true;
		ensureDecoded();
		if (framePixels == null || framePixels.length == 0 || gifWidth <= 0 || gifHeight <= 0) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return false;
		TextureManager tm = mc.getTextureManager();
		if (tm == null) return false;
		List<Identifier> ids = new ArrayList<>(framePixels.length);
		for (int i = 0; i < framePixels.length; i++) {
			try {
				NativeImage image = new NativeImage(NativeImage.Format.RGBA, gifWidth, gifHeight, false);
				int[] px = framePixels[i];
				for (int y = 0; y < gifHeight; y++) {
					int row = y * gifWidth;
					for (int x = 0; x < gifWidth; x++) {
						image.setPixel(x, y, px[row + x]);
					}
				}
				Identifier id = Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "femme/frame_" + i);
				String frameName = "cointoss_femme_" + i;
				tm.register(id, new DynamicTexture(() -> frameName, image));
				ids.add(id);
			} catch (Throwable ignored) {
			}
		}
		if (ids.isEmpty()) return false;
		frameTextures = ids;
		return true;
	}

	// ---------- Offline test helpers ----------

	static int frozenCountForTests(long now) {
		synchronized (CHARACTERS) {
			int count = 0;
			for (Character c : CHARACTERS) {
				if (c.frozenUntil > now) count++;
			}
			return count;
		}
	}

	static int scheduledExplosionsForTests() {
		synchronized (CHARACTERS) {
			int count = 0;
			for (Character c : CHARACTERS) {
				if (c.explodeAt > 0L) count++;
			}
			return count;
		}
	}

	static long firstExplodeAtForTests() {
		synchronized (CHARACTERS) {
			long first = Long.MAX_VALUE;
			for (Character c : CHARACTERS) {
				if (c.explodeAt > 0L && c.explodeAt < first) first = c.explodeAt;
			}
			return first == Long.MAX_VALUE ? 0L : first;
		}
	}

	static int characterCountForTests() {
		synchronized (CHARACTERS) {
			return CHARACTERS.size();
		}
	}

	static void clearForTests() {
		clear();
	}

	static int decodedFrameCountForTests() {
		ensureDecoded();
		return framePixels == null ? 0 : framePixels.length;
	}

	static int decodedWidthForTests() {
		ensureDecoded();
		return gifWidth;
	}

	static int decodedHeightForTests() {
		ensureDecoded();
		return gifHeight;
	}
}
