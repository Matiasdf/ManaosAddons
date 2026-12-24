package com.cointoss;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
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
 * Femme Soule Mode (50/50 tab).
 *
 * <p>On every coin win a larger animated character spawns at the fixed spot directly
 * left of the coin (mirroring the queue position on the right), with a bright flashy
 * spawn effect and spawns the four GIFs in order (femme1 → femme2 → femme3 → femme4).
 * After the spawn animation it floats in a random direction and bounces off the
 * screen edges. On a loss every character freezes for two seconds, switches to the
 * femmeo_o GIF, and then explodes one by one with a creeper explosion sound.
 */
public final class FemmeSoule implements HudElement {
	public static final FemmeSoule INSTANCE = new FemmeSoule();

	private static final String GUI = "/assets/cointoss/textures/gui/";
	// Four spawn entries (always spawned in this order) plus the loss GIF.
	private static final String[] ALL_GIF_RESOURCES = {
			GUI + "femme1.gif",
			GUI + "femme2.gif",
			GUI + "femme3.gif",
			GUI + "femme4.gif",
			GUI + "femmeo_o.gif"
	};
	private static final int SPAWN_GIF_COUNT = 4;
	private static final int FEMME_O_O_INDEX = 4;

	// Fixed spawn spot: immediately to the left of the coin (same place every win).
	private static final float COIN_CENTER_X_FRACTION = 0.5f;
	private static final float COIN_CENTER_Y_FRACTION = 0.34f;
	private static final float COIN_RADIUS = 34f;
	private static final float SPAWN_COIN_GAP = 12f;
	private static final float DISPLAY_HEIGHT = 74f;
	private static final long SPARKLE_MS = 2000L;
	private static final long SPAWN_BURST_MS = 800L;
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
		int gifIndex;
		long spawnAt;
		long animMs;
		long frozenUntil;
		long explodeAt; // 0 => not exploding
		int explodeSeed;
		boolean explosionSoundPlayed;
	}

	private static final class GifData {
		int width;
		int height;
		int[][] framePixels;
		int[] frameDelaysMs;
		int totalAnimMs = 1;
		List<Identifier> frameTextures;
		boolean textureAttempted;
	}

	private static final List<Character> CHARACTERS = new ArrayList<>();
	private static final Random RANDOM = new Random();
	private static long lastFrameNanos = 0L;

	private static final Map<String, GifData> GIF_DATA = new HashMap<>();
	private static boolean decodeAttempted;
	// Default (first) GIF dimensions/frames, kept for the offline tests.
	private static GifData defaultGif;
	private static int nextSpawnGifIndex = 0;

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
			nextSpawnGifIndex = 0;
		}
	}

	/** Called when a coin flip lands. */
	public static void onResult(boolean win) {
		onResultAt(win, System.currentTimeMillis());
	}

	static void onResultAt(boolean win, long now) {
		if (!Config.femmeSouleEnabled) return;
		boolean spawned = false;
		synchronized (CHARACTERS) {
			if (win) {
				if (CHARACTERS.size() >= MAX_CHARACTERS) CHARACTERS.remove(0);
				Character c = new Character();
				c.spawnAt = now;
				c.animMs = 0L;
				c.gifIndex = nextSpawnGifIndex % SPAWN_GIF_COUNT;
				nextSpawnGifIndex = (nextSpawnGifIndex + 1) % SPAWN_GIF_COUNT;
				c.explodeSeed = RANDOM.nextInt(100_000);
				CHARACTERS.add(c);
				spawned = true;
			} else {
				if (CHARACTERS.isEmpty()) return;
				long freezeEnd = now + FREEZE_MS;
				int index = 0;
				for (Character c : CHARACTERS) {
					c.frozenUntil = freezeEnd;
					c.explodeAt = freezeEnd + index * EXPLODE_STAGGER_MS;
					c.moving = false;
					c.gifIndex = FEMME_O_O_INDEX;
					c.animMs = 0L;
					c.explosionSoundPlayed = false;
					index++;
				}
			}
		}
		if (spawned) Sfx.femmeSpawn();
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

		float displayH = Math.min(DISPLAY_HEIGHT, screenH * 0.25f);

		synchronized (CHARACTERS) {
			if (CHARACTERS.isEmpty()) return;

			// Update state.
			Iterator<Character> it = CHARACTERS.iterator();
			while (it.hasNext()) {
				Character c = it.next();
				GifData gif = gifForIndex(c.gifIndex);
				float aspect = gif == null || gif.height <= 0 ? 1f : gif.width / (float) gif.height;
				float displayW = displayH * aspect;
				float maxX = Math.max(0f, screenW - displayW);
				float maxY = Math.max(0f, screenH - displayH);

				if (!c.placed) {
					c.placed = true;
					// Fixed spot directly to the left of the coin, centered vertically on it.
					float coinCx = screenW * COIN_CENTER_X_FRACTION;
					float coinCy = screenH * COIN_CENTER_Y_FRACTION;
					c.x = Math.max(EDGE_MARGIN, coinCx - COIN_RADIUS - SPAWN_COIN_GAP - displayW);
					c.y = Math.max(EDGE_MARGIN, Math.min(maxY, coinCy - displayH / 2f));
				}

				if (c.explodeAt > 0L) {
					if (now >= c.explodeAt) {
						if (!c.explosionSoundPlayed) {
							c.explosionSoundPlayed = true;
							Sfx.femmeExplosion();
						}
						if (now - c.explodeAt >= EXPLODE_MS) {
							it.remove();
							continue;
						}
					}
					// Frozen until explodeAt, then exploding (no movement/animation).
				} else if (c.frozenUntil > now) {
					// Frozen by a loss; wait for the 2 second freeze.
					c.animMs += Math.round(dt * 1000f);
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
				drawCharacter(graphics, c, now, displayH);
			}
		}
	}

	private static void drawCharacter(GuiGraphicsExtractor g, Character c, long now, float displayH) {
		GifData gif = gifForIndex(c.gifIndex);
		float aspect = gif == null || gif.height <= 0 ? 1f : gif.width / (float) gif.height;
		float displayW = displayH * aspect;
		float drawScale = 1f;
		float alpha = 1f;
		boolean exploding = false;
		if (c.explodeAt > 0L && now >= c.explodeAt) {
			exploding = true;
			float p = Paint.clamp((now - c.explodeAt) / (float) EXPLODE_MS, 0f, 1f);
			alpha = 1f - p;
			drawScale = 1f + p * 0.30f;
		}

		float cx = c.x + displayW / 2f;
		float cy = c.y + displayH / 2f;

		// Flashy spawn pop: a brief scale-in bounce.
		if (c.explodeAt <= 0L && now >= c.spawnAt && now - c.spawnAt < SPAWN_BURST_MS) {
			float p = (now - c.spawnAt) / (float) SPAWN_BURST_MS;
			drawScale *= 0.62f + 0.38f * Paint.clamp(p * 3.2f, 0f, 1f)
					+ 0.08f * (float) Math.sin(p * Math.PI * 2.5f) * (1f - p);
		}

		if (alpha > 0.01f && gif != null) {
			Identifier tex = textureForFrame(gif, frameIndexAt(gif, c.animMs));
			if (tex != null) {
				int drawW = Math.max(1, Math.round(displayW * drawScale));
				int drawH = Math.max(1, Math.round(displayH * drawScale));
				g.pose().pushMatrix();
				g.pose().translate(cx, cy);
				g.pose().scale(drawScale, drawScale);
				RenderCompat.blit(g, tex, -drawW / 2, -drawH / 2, 0f, 0f,
						drawW, drawH, gif.width, gif.height, gif.width, gif.height, ARGB.white(alpha));
				g.pose().popMatrix();
			}
		}

		boolean frozen = c.frozenUntil > now || (c.explodeAt > 0L && now < c.explodeAt);
		if (!frozen && !exploding && now - c.spawnAt < SPARKLE_MS) {
			long since = now - c.spawnAt;
			if (since < SPAWN_BURST_MS) drawSpawnBurst(g, cx, cy, displayW, displayH, since);
			drawSparkles(g, cx, cy, displayW, displayH, now);
		}
		if (exploding) {
			float p = Paint.clamp((now - c.explodeAt) / (float) EXPLODE_MS, 0f, 1f);
			drawExplosion(g, cx, cy, p, c.explodeSeed);
		}
	}

	private static void drawSpawnBurst(GuiGraphicsExtractor g, float cx, float cy, float w, float h, long elapsedMs) {
		float p = Paint.clamp(elapsedMs / (float) SPAWN_BURST_MS, 0f, 1f);
		float fade = 1f - p;
		float r = Math.max(w, h) * (0.35f + p * 0.65f);
		// Bright expanding ring.
		int ringColor = Paint.argb(fade * 0.85f, 255, 245, 190);
		int dots = 24;
		for (int i = 0; i < dots; i++) {
			double angle = i * Math.PI * 2.0 / dots;
			float px = cx + (float) Math.cos(angle) * r;
			float py = cy + (float) Math.sin(angle) * r * 0.8f;
			Paint.ellipse(g, px, py, 2.2f + fade * 1.8f, 2.2f + fade * 1.8f, ringColor);
		}
		// Cross-shaped glow flash and rays.
		int core = Paint.argb(fade * 0.55f, 255, 255, 235);
		Paint.ellipse(g, cx, cy, w * 0.55f * (0.5f + p * 0.5f), h * 0.55f * (0.5f + p * 0.5f), core);
		if (p < 0.55f) {
			float rayFade = 1f - p / 0.55f;
			int rayColor = Paint.argb(rayFade, 255, 250, 210);
			float len = Math.max(w, h) * (0.55f + p * 0.9f);
			int ix = Math.round(cx);
			int iy = Math.round(cy);
			g.fill(Math.round(cx - len), iy, Math.round(cx - len * 0.45f), iy + 1, rayColor);
			g.fill(Math.round(cx + len * 0.45f), iy, Math.round(cx + len), iy + 1, rayColor);
			g.fill(ix, Math.round(cy - len * 0.8f), ix + 1, Math.round(cy - len * 0.35f), rayColor);
			g.fill(ix, Math.round(cy + len * 0.35f), ix + 1, Math.round(cy + len * 0.8f), rayColor);
		}
	}

	private static void drawSparkles(GuiGraphicsExtractor g, float cx, float cy, float w, float h, long now) {
		for (int i = 0; i < 12; i++) {
			double angle = i * Math.PI * 2.0 / 12.0 + now * 0.0018;
			float radius = Math.max(w, h) * (0.58f + 0.11f * (float) Math.sin(now * 0.007 + i));
			float sx = cx + (float) Math.cos(angle) * radius;
			float sy = cy + (float) Math.sin(angle) * radius * 0.8f;
			float twinkle = 0.5f + 0.5f * (float) Math.sin(now * 0.014 + i * 1.7);
			if (twinkle < 0.12f) continue;
			int color = (i % 3 == 0)
					? Paint.argb(twinkle, 255, 255, 255)
					: (i % 3 == 1 ? Paint.argb(twinkle, 255, 238, 140) : Paint.argb(twinkle, 160, 240, 255));
			int len = 2 + Math.round(twinkle * 3f);
			int ix = Math.round(sx);
			int iy = Math.round(sy);
			g.fill(ix - len, iy, ix + len + 1, iy + 1, color);
			g.fill(ix, iy - len, ix + 1, iy + len + 1, color);
			if (twinkle > 0.55f) {
				Paint.ellipse(g, sx, sy, 1.6f, 1.6f, Paint.argb(twinkle, 255, 255, 255));
			}
		}
	}

	private static void drawExplosion(GuiGraphicsExtractor g, float cx, float cy, float p, int seed) {
		float fade = 1f - Paint.clamp(p, 0f, 1f);
		if (fade <= 0.01f) return;
		Paint.ellipse(g, cx, cy, 6f + p * 30f, 6f + p * 30f,
				Paint.argb(fade * 0.45f, 255, 210, 122));
		Random r = new Random(seed);
		int[] colors = {0xFFFFE08A, 0xFFFF8AC8, 0xFFFFFFFF, 0xFFFF5A5A, 0xFFB06CFF};
		for (int i = 0; i < 18; i++) {
			double angle = r.nextDouble() * Math.PI * 2.0;
			float dist = 6f + p * (18f + r.nextFloat() * 38f);
			float px = cx + (float) Math.cos(angle) * dist;
			float py = cy + (float) Math.sin(angle) * dist;
			float size = 2f + r.nextFloat() * 2.5f * (1f - p * 0.5f);
			int rgb = colors[i % colors.length] & 0x00FFFFFF;
			int color = (Math.round(fade * 255f) << 24) | rgb;
			Paint.ellipse(g, px, py, size, size, color);
		}
	}

	private static GifData gifForIndex(int index) {
		if (index < 0 || index >= ALL_GIF_RESOURCES.length) index = 0;
		return ensureGif(ALL_GIF_RESOURCES[index]);
	}

	private static Identifier textureForFrame(GifData gif, int frame) {
		if (gif == null || gif.frameTextures == null || gif.frameTextures.isEmpty()) return null;
		int idx = Math.max(0, Math.min(gif.frameTextures.size() - 1, frame));
		return gif.frameTextures.get(idx);
	}

	private static int frameIndexAt(GifData gif, long animMs) {
		if (gif == null || gif.frameDelaysMs == null || gif.frameDelaysMs.length == 0 || gif.totalAnimMs <= 0) return 0;
		long t = Math.floorMod(animMs, (long) gif.totalAnimMs);
		int acc = 0;
		for (int i = 0; i < gif.frameDelaysMs.length; i++) {
			acc += gif.frameDelaysMs[i];
			if (t < acc) return i;
		}
		return gif.frameDelaysMs.length - 1;
	}

	private static synchronized GifData ensureGif(String resource) {
		GifData existing = GIF_DATA.get(resource);
		if (existing != null) return existing;
		GifData data = new GifData();
		GIF_DATA.put(resource, data);
		try (InputStream in = FemmeSoule.class.getResourceAsStream(resource)) {
			if (in != null) decodeGif(in.readAllBytes(), data);
		} catch (Throwable ignored) {
			data.framePixels = null;
		}
		if (resource.equals(ALL_GIF_RESOURCES[0])) defaultGif = data;
		return data;
	}

	private static void decodeGif(byte[] bytes, GifData data) throws Exception {
		ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
		try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			reader.setInput(iis, false, false);
			int count = reader.getNumImages(true);
			if (count <= 0) return;
			// Use the GIF logical screen size, not the first frame size: some GIFs
			// store smaller frames centered on a larger canvas, which would crop them.
			int[] screenSize = readLogicalScreenSize(reader);
			int canvasW = screenSize[0] > 0 ? screenSize[0] : reader.getWidth(0);
			int canvasH = screenSize[1] > 0 ? screenSize[1] : reader.getHeight(0);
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
			data.width = canvasW;
			data.height = canvasH;
			data.framePixels = frames;
			data.frameDelaysMs = delays;
			data.totalAnimMs = Math.max(1, total);
		} finally {
			reader.dispose();
		}
	}

	private static int[] readLogicalScreenSize(ImageReader reader) {
		try {
			IIOMetadata meta = reader.getStreamMetadata();
			if (meta != null) {
				Node tree = meta.getAsTree("javax_imageio_gif_stream_1.0");
				for (Node n = tree.getFirstChild(); n != null; n = n.getNextSibling()) {
					if ("LogicalScreenDescriptor".equals(n.getNodeName())) {
						NamedNodeMap a = n.getAttributes();
						return new int[]{
								intAttr(a, "logicalScreenWidth", 0),
								intAttr(a, "logicalScreenHeight", 0)
						};
					}
				}
			}
		} catch (Throwable ignored) {
		}
		return new int[]{0, 0};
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

	private static boolean ensureTextures() {
		GifData first = gifForIndex(0);
		if (first == null || first.framePixels == null || first.framePixels.length == 0) return false;
		// Lazily upload only the GIFs that actually exist; missing optional GIFs are skipped.
		for (int i = 0; i < ALL_GIF_RESOURCES.length; i++) {
			GifData gif = ensureGif(ALL_GIF_RESOURCES[i]);
			if (gif == null || gif.framePixels == null || gif.framePixels.length == 0) continue;
			ensureGifTextures(gif, ALL_GIF_RESOURCES[i]);
		}
		return first.frameTextures != null && !first.frameTextures.isEmpty();
	}

	private static synchronized void ensureGifTextures(GifData gif, String resource) {
		if (gif.textureAttempted) return;
		gif.textureAttempted = true;
		if (gif.framePixels == null || gif.width <= 0 || gif.height <= 0) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		TextureManager tm = mc.getTextureManager();
		if (tm == null) return;
		String key = Integer.toHexString(resource.hashCode());
		List<Identifier> ids = new ArrayList<>(gif.framePixels.length);
		for (int i = 0; i < gif.framePixels.length; i++) {
			try {
				NativeImage image = new NativeImage(NativeImage.Format.RGBA, gif.width, gif.height, false);
				int[] px = gif.framePixels[i];
				for (int y = 0; y < gif.height; y++) {
					int row = y * gif.width;
					for (int x = 0; x < gif.width; x++) {
						image.setPixel(x, y, px[row + x]);
					}
				}
				Identifier id = Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "femme/" + key + "_" + i);
				String frameName = "cointoss_femme_" + key + "_" + i;
				tm.register(id, new DynamicTexture(() -> frameName, image));
				ids.add(id);
			} catch (Throwable ignored) {
			}
		}
		if (!ids.isEmpty()) gif.frameTextures = ids;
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

	static List<Integer> gifIndicesForTests() {
		synchronized (CHARACTERS) {
			List<Integer> out = new ArrayList<>();
			for (Character c : CHARACTERS) out.add(c.gifIndex);
			return out;
		}
	}

	static int decodedWidthForIndexForTests(int index) {
		GifData gif = ensureGif(ALL_GIF_RESOURCES[Math.max(0, Math.min(ALL_GIF_RESOURCES.length - 1, index))]);
		return gif == null ? 0 : gif.width;
	}

	static int decodedHeightForIndexForTests(int index) {
		GifData gif = ensureGif(ALL_GIF_RESOURCES[Math.max(0, Math.min(ALL_GIF_RESOURCES.length - 1, index))]);
		return gif == null ? 0 : gif.height;
	}

	static int decodedFrameCountForIndexForTests(int index) {
		GifData gif = ensureGif(ALL_GIF_RESOURCES[Math.max(0, Math.min(ALL_GIF_RESOURCES.length - 1, index))]);
		return gif == null || gif.framePixels == null ? 0 : gif.framePixels.length;
	}

	static int decodedFrameCountForTests() {
		decodeDefault();
		return defaultGif == null || defaultGif.framePixels == null ? 0 : defaultGif.framePixels.length;
	}

	static int decodedWidthForTests() {
		decodeDefault();
		return defaultGif == null ? 0 : defaultGif.width;
	}

	static int decodedHeightForTests() {
		decodeDefault();
		return defaultGif == null ? 0 : defaultGif.height;
	}

	private static void decodeDefault() {
		if (decodeAttempted) return;
		decodeAttempted = true;
		ensureGif(ALL_GIF_RESOURCES[0]);
	}
}
