package com.cointoss;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/**
 * Coin flip animation drawn on the HUD.
 *
 * <p>Results are queued and played one by one. Once a coin lands, the original
 * chat message is posted back to the local chat.
 */
public final class CoinFlipOverlay implements HudElement {
	public static final CoinFlipOverlay INSTANCE = new CoinFlipOverlay();
	private static final Identifier CASINO_COIN = Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "textures/gui/moneda.png");

	private static final float SPIN_SECONDS = 3.00f;
	private static final float TOTAL_SECONDS = 6.40f;
	private static final float DYE_SPIN_SECONDS = 5.40f;
	private static final float DYE_TOTAL_SECONDS = 12.20f;
	private static final float FADE_SECONDS = 0.55f;
	private static final float TURNS = 6.0f;
	private static final float DYE_TURNS = 10.0f;
	private static final float RADIUS = 34.0f;
	// Pixelation: draw the coin shape on a coarse grid.
	private static final int PIX = 3; // pixel size (bigger = more pixelated)

	/** Only used when the game is launched with -Dcointoss.demo=1 (development preview). */
	private static final boolean DEMO = Boolean.getBoolean("cointoss.demo");
	private static boolean demoWin;
	private long demoNextAt;

	private final Deque<ChatFilter.Result> queue = new ArrayDeque<>();
	private ChatFilter.Result current;

	private boolean active;
	private boolean win;
	private boolean landed;
	private boolean posted;
	private boolean dyeMode;
	private String itemName = "";
	private net.minecraft.ChatFormatting itemColor = net.minecraft.ChatFormatting.WHITE;
	private long startNanos;
	private volatile long lastSpinStartMs;
	private volatile long lastCoinDetectedMs;
	private float nextTick;
	private int tickCount;

	private CoinFlipOverlay() {
	}

	/** Queues results and plays them one by one. */
	public void enqueue(Collection<ChatFilter.Result> results) {
		try {
			if (results == null || results.isEmpty()) {
				return;
			}

			synchronized (queue) {
				queue.addAll(results);

				if (!active) {
					startNext();
				}
			}
		} catch (Throwable ignored) {
			// Never crash the game because of the coin animation.
		}
	}

	/** Stops current animation and clears all queued coin tosses. */
	public void stopAll() {
		synchronized (queue) {
			queue.clear();
			current = null;
			active = false;
			win = false;
			landed = false;
			posted = false;
			dyeMode = false;
			itemName = "";
			itemColor = net.minecraft.ChatFormatting.WHITE;
			nextTick = 0.0f;
			tickCount = 0;
		}
	}

	public boolean isBusy() {
		synchronized (queue) {
			return active || !queue.isEmpty();
		}
	}

	public boolean isNearSpinStart(long windowMs) {
		long t = lastSpinStartMs;
		if (t <= 0) return false;
		long delta = Math.abs(System.currentTimeMillis() - t);
		return delta <= windowMs;
	}

	public void markCoinDetected() {
		lastCoinDetectedMs = System.currentTimeMillis();
	}

	public boolean isNearCoinEvent(long windowMs) {
		long now = System.currentTimeMillis();
		long s = lastSpinStartMs;
		long d = lastCoinDetectedMs;
		return (s > 0 && Math.abs(now - s) <= windowMs) || (d > 0 && Math.abs(now - d) <= windowMs);
	}

	private void startNext() {
		ChatFilter.Result next;

		synchronized (queue) {
			next = queue.pollFirst();
		}

		if (next == null) {
			current = null;
			active = false;
			return;
		}

		current = next;
		active = true;
		win = next.win();
		landed = false;
		posted = false;
		itemName = next.item() == null || next.item().isEmpty() ? "item" : next.item();
		itemColor = next.color() == null ? Rarity.color(itemName) : next.color();
		dyeMode = isDye(itemName);
		startNanos = System.nanoTime();
		lastSpinStartMs = System.currentTimeMillis();
		nextTick = 0.0f;
		tickCount = 0;
		Sfx.start();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		try {
			renderSafe(graphics, deltaTracker);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic rendering.
			active = false;
			posted = true;
			landed = true;
			synchronized (queue) { queue.clear(); }
		}
	}

	private void renderSafe(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (DEMO) {
			tickDemo();
		}

		if (!active) {
			startNextIfIdle();
		}

		if (!active) {
			return;
		}

		float spinSeconds = dyeMode ? DYE_SPIN_SECONDS : SPIN_SECONDS;
		float totalSeconds = dyeMode ? DYE_TOTAL_SECONDS : TOTAL_SECONDS;
		float turns = dyeMode ? DYE_TURNS : TURNS;
		float time = (System.nanoTime() - startNanos) / 1_000_000_000.0f;

		if (time >= totalSeconds) {
			postCurrentMessage();
			startNext();
			if (!active) {
				return;
			}
			// refresh per-item values after starting next
			spinSeconds = dyeMode ? DYE_SPIN_SECONDS : SPIN_SECONDS;
			totalSeconds = dyeMode ? DYE_TOTAL_SECONDS : TOTAL_SECONDS;
			turns = dyeMode ? DYE_TURNS : TURNS;
			time = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
		}

		boolean spinning = time < spinSeconds;
		float progress = Paint.clamp(time / spinSeconds, 0f, 1f);

		// Dye win: play custom music 1s before the result lands.
		if (!landed) {
			Sfx.tickDyeWinPreLand(time, spinSeconds, win, dyeMode);
		}

		if (spinning) {
			playSpinTicks(time, progress);
		} else if (!landed) {
			landed = true;
			Sfx.land(win, dyeMode);
			postCurrentMessage();
			ChatFilter.sendPartyResult(win, itemName);
			FemmeSoule.onResult(win);
		}

		if (landed && win) {
			Sfx.tickWin(time - spinSeconds, dyeMode);
		}

		float ease = 1f - (float) Math.pow(1f - progress, 4f);
		float theta = (float) (Math.PI * 2.0 * turns * ease);
		float cos = (float) Math.cos(theta);
		float squash = Math.max(0.06f, Math.abs(cos));
		boolean front = cos >= 0f;

		float alpha = 1f;
		if (time > totalSeconds - FADE_SECONDS) {
			alpha = (totalSeconds - time) / FADE_SECONDS;
		}
		alpha = Paint.clamp(alpha, 0f, 1f);

		float centerX = graphics.guiWidth() / 2f;
		float baseY = graphics.guiHeight() * 0.34f;
		float hop = spinning ? (float) Math.sin(Math.PI * progress) * 28f : 0f;
		float settle = spinning ? 0f : (float) Math.sin(Math.min(1f, (time - spinSeconds) / 0.35f) * Math.PI) * 6f;
		float centerY = baseY - hop + settle;

		// Dye special: tremble + grow to 2x while spinning. On loss, return to normal after explosion.
		float trembleX = 0f;
		float trembleY = 0f;
		float sizeScale = 1f;
		if (dyeMode) {
			if (spinning) {
				float growEase = 1f - (float) Math.pow(1f - progress, 3f);
				sizeScale = 1f + growEase * 1.0f; // up to 2x
				float shake = (0.6f + progress * 2.4f) * (0.6f + (float) Math.sin(time * 28f) * 0.4f);
				trembleX = (float) Math.sin(time * 55f) * shake + (float) Math.sin(time * 97f) * shake * 0.35f;
				trembleY = (float) Math.cos(time * 46f) * shake * 0.55f;
			} else {
				float tAfter = time - spinSeconds;
				if (win) {
					// keep it big and pulsing for dopamine
					float pulse = 1f + (float) Math.sin(tAfter * 10f) * 0.04f;
					sizeScale = 2.0f * pulse;
				} else {
					// explosion plays, then coin returns to normal size, then disappears
					float shrink = Paint.clamp((tAfter - 0.35f) / 0.55f, 0f, 1f);
					sizeScale = 2.0f - (1.0f * shrink);
				}
			}
		}
		centerX += trembleX;
		centerY += trembleY;

		// Effects behind the coin
		if (Config.showEffects) {
			drawEffects(graphics, centerX, centerY, alpha, spinning, time, spinSeconds, totalSeconds, sizeScale);
		}
		drawCoin(graphics, centerX, centerY, squash, alpha, spinning, front, time, spinSeconds, sizeScale);
		drawLabels(graphics, centerX, centerY, alpha, spinning, time, spinSeconds, sizeScale);
	}

	private void drawEffects(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, boolean spinning, float time, float spinSeconds, float totalSeconds, float sizeScale) {
		if (spinning) {
			// Anticipation: two counter-rotating rings + rising sparks.
			int count = dyeMode ? 26 : 16;
			float orbit = (dyeMode ? 66f : 50f) * sizeScale;
			for (int i = 0; i < count; i++) {
				float a = (time * (dyeMode ? 4.2f : 3.0f) + i * (float) (Math.PI * 2 / count));
				float r = orbit + (float) Math.sin(time * 5f + i * 1.3f) * (dyeMode ? 16f : 10f);
				float px = cx + (float) Math.cos(a) * r;
				float py = cy + (float) Math.sin(a * 1.25f) * (dyeMode ? 34f : 24f);
				float a2 = (float) (-time * (dyeMode ? 3.1f : 2.0f) + i * (float) (Math.PI * 2 / count));
				float px2 = cx + (float) Math.cos(a2) * r * 0.72f;
				float py2 = cy + (float) Math.sin(a2) * (dyeMode ? 26f : 18f);
				int c = dyeMode
						? hsvToArgb(alpha * (0.35f + (i % 3) * 0.12f), (time * 0.25f + i * 0.07f) % 1f, 0.85f, 1f)
						: Paint.argb(alpha * (0.32f + (i % 2) * 0.18f), 255, 235, 120);
				fillPixel(graphics, px, py, dyeMode ? 4 : 3, c);
				fillPixel(graphics, px2, py2, dyeMode ? 3 : 2, c);
			}
			for (int i = 0; i < (dyeMode ? 18 : 10); i++) {
				float px = cx - 50f + i * 6f + (float) Math.sin(time * 6f + i) * 5f;
				float py = cy + 45f - ((time * 45f + i * 17f) % 90f);
				int c = dyeMode
						? hsvToArgb(alpha * 0.30f, (0.55f + i * 0.05f + time * 0.1f) % 1f, 0.75f, 1f)
						: Paint.argb(alpha * 0.24f, 255, 210, 90);
				fillPixel(graphics, px, py, dyeMode ? 3 : 2, c);
			}
			return;
		}

		float t = time - spinSeconds;
		float burst = Paint.clamp(1f - t / 1.9f, 0f, 1f);

		if (win) {
			drawWinShockwaves(graphics, cx, cy, alpha, t, dyeMode);
			drawFireworksBehind(graphics, cx, cy, alpha, t, burst, dyeMode);
			drawFallingCasinoCoins(graphics, cx, cy, alpha, t, dyeMode);
			if (dyeMode) drawDyeWinBurst(graphics, cx, cy, alpha, t);
		} else {
			drawLoseShockwaves(graphics, cx, cy, alpha, t, dyeMode);
			drawCreeperExplosionBehind(graphics, cx, cy, alpha, t, burst, dyeMode);
		}
	}

	private void drawWinShockwaves(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t, boolean mega) {
		for (int ring = 0; ring < (mega ? 5 : 3); ring++) {
			float rt = t - ring * 0.10f;
			if (rt < 0f) continue;
			float life = Paint.clamp(rt / (mega ? 1.4f : 1.0f), 0f, 1f);
			float a = (1f - life) * alpha * (mega ? 0.55f : 0.42f);
			if (a <= 0.01f) continue;
			float rx = (mega ? 70f : 52f) + life * (mega ? 190f : 120f);
			float ry = rx * 0.58f;
			int dots = mega ? 64 : 44;
			for (int i = 0; i < dots; i++) {
				float ang = (float) (i * (Math.PI * 2 / dots) + rt * 0.7f);
				float px = cx + (float) Math.cos(ang) * rx;
				float py = cy + (float) Math.sin(ang) * ry;
				int c = mega
						? hsvToArgb(a, ((i / (float) dots) + t * 0.22f) % 1f, 0.85f, 1f)
						: Paint.argb(a, 255, 225, 110);
				fillPixel(graphics, px, py, mega ? 4 : 3, c);
			}
		}
	}

	private void drawLoseShockwaves(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t, boolean big) {
		for (int ring = 0; ring < (big ? 4 : 2); ring++) {
			float rt = t - ring * 0.08f;
			if (rt < 0f) continue;
			float life = Paint.clamp(rt / 1.0f, 0f, 1f);
			float a = (1f - life) * alpha * (big ? 0.50f : 0.35f);
			if (a <= 0.01f) continue;
			float rx = (big ? 60f : 44f) + life * (big ? 150f : 100f);
			float ry = rx * 0.55f;
			int dots = big ? 52 : 36;
			for (int i = 0; i < dots; i++) {
				float ang = (float) (i * (Math.PI * 2 / dots) + rt * 0.5f);
				float px = cx + (float) Math.cos(ang) * rx;
				float py = cy + (float) Math.sin(ang) * ry;
				Paint.ellipse(graphics, px, py, big ? 4f : 3f, big ? 3f : 2f, Paint.argb(a, 255, 90, 55));
			}
		}
	}

	private void drawFireworksBehind(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t, float burst, boolean mega) {
		// More Minecraft-like: small square particle bursts that expand, twinkle and fall.
		int[] colors = {0xFF3B3B, 0x55FF55, 0x5BFFFF, 0xFFFF55, 0xFFAA33, 0xFF66FF, 0xFFFFFF, 0x66AAFF};
		int bursts = mega ? 10 : 6;
		for (int b = 0; b < bursts; b++) {
			float spread = mega ? 26f : 34f;
			float bx = cx + (b - (bursts - 1) / 2f) * spread;
			float by = cy - 28f - (b % 2 == 0 ? 14f : 0f) - (b / 2) * 6f - (mega ? (b % 3) * 10f : 0f);
			float bt = t - b * (mega ? 0.05f : 0.08f);
			if (bt < 0f) continue;

			// launch trail (small white squares)
			float launchP = Paint.clamp((t - b * 0.05f) / 0.25f, 0f, 1f);
			float trailTop = cy + 50f - (cy + 50f - by) * launchP;
			if (t < 0.35f + b * 0.05f) {
				for (int tr = 0; tr < 6; tr++) {
					float ty = trailTop + tr * 4f;
					if (ty > cy + 55f) break;
					float ta = (1f - tr / 6f) * 0.6f * alpha * (1f - launchP * 0.6f);
					fillPixel(graphics, bx, ty, 2, Paint.argb(ta, 255, 255, 255));
				}
			}

			// explosion burst
			float life = Paint.clamp(bt / 1.2f, 0f, 1f);
			float fade = Paint.clamp(1f - life, 0f, 1f);
			float expand = 10f + (1f - (float) Math.pow(1f - Math.min(1f, bt / 0.8f), 2f)) * (mega ? 105f : 70f);
			int particles = mega ? 52 : 38;
			for (int i = 0; i < particles; i++) {
				float angle = (float) (i * (Math.PI * 2 / particles)) + b * 0.15f;
				float speed = 0.7f + ((i * 13 + b * 7) % 5) * 0.08f;
				float dist = expand * speed;
				// gravity + slight drag like MC firework particles
				float px = bx + (float) Math.cos(angle) * dist;
				float py = by + (float) Math.sin(angle) * dist * 0.75f + bt * bt * 18f;
				int rgb = colors[(i + b * 2) % colors.length];
				// twinkle/flicker
				float tw = 0.55f + 0.45f * (float) Math.sin(bt * 18f + i * 1.7f + b);
				float a = fade * alpha * tw;
				if (a <= 0.02f) continue;
				// fade to gray near end like minecraft
				if (life > 0.65f) {
					float grayMix = (life - 0.65f) / 0.35f;
					rgb = lerpRgb(rgb, 0xAAAAAA, grayMix);
				}
				fillPixel(graphics, px, py, mega ? 4 : 3, Paint.argb(a, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF));
				// small trailing sparkle
				if (i % 3 == 0 && bt > 0.05f) {
					float tx = bx + (float) Math.cos(angle) * (dist * 0.72f);
					float ty = by + (float) Math.sin(angle) * (dist * 0.72f) * 0.75f + (bt * 0.72f) * (bt * 0.72f) * 18f;
					fillPixel(graphics, tx, ty, 2, Paint.argb(a * 0.45f, 255, 255, 255));
				}
			}
			// center flash
			if (bt < 0.12f) {
				float a = (1f - bt / 0.12f) * 0.8f * alpha;
				fillPixel(graphics, bx, by, 4, Paint.argb(a, 255, 255, 255));
				fillPixel(graphics, bx - 4, by, 2, Paint.argb(a * 0.6f, 255, 255, 220));
				fillPixel(graphics, bx + 4, by, 2, Paint.argb(a * 0.6f, 255, 255, 220));
				fillPixel(graphics, bx, by - 4, 2, Paint.argb(a * 0.6f, 255, 255, 220));
				fillPixel(graphics, bx, by + 4, 2, Paint.argb(a * 0.6f, 255, 255, 220));
			}
		}
	}

	private void drawFallingEmeralds(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t) {
		// Emerald rain behind the coin (visual only).
		int count = 18;
		for (int i = 0; i < count; i++) {
			float seed = i * 37f;
			float x = cx - 120f + (i * 14f) + (float) Math.sin(t * 1.8f + seed) * 10f;
			float fallSpeed = 55f + (i % 5) * 10f;
			float y = (cy - 90f) + ((t * fallSpeed + (i * 23f)) % 180f);
			float a = Paint.clamp(1f - t / 2.2f, 0f, 1f) * alpha * (0.65f + (i % 3) * 0.1f);
			if (a <= 0.02f) continue;
			float bob = (float) Math.sin(t * 6f + i) * 2f;
			drawEmerald(graphics, x + bob, y, 1.0f + (i % 2) * 0.25f, a);
		}
	}

	private void drawEmerald(GuiGraphicsExtractor graphics, float x, float y, float scale, float alpha) {
		// Small pixel emerald (diamond/gem shape)
		int dark = Paint.argb(alpha, 20, 120, 60);
		int mid = Paint.argb(alpha, 40, 200, 100);
		int light = Paint.argb(alpha, 120, 255, 170);
		int shine = Paint.argb(alpha, 200, 255, 220);
		int s = Math.max(2, Math.round(2 * scale));

		// outline-ish diamond
		fillRectPx(graphics, x - s, y - s * 2, s * 2, s, dark);
		fillRectPx(graphics, x - s * 2, y - s, s * 4, s, dark);
		fillRectPx(graphics, x - s * 2, y, s * 4, s, dark);
		fillRectPx(graphics, x - s, y + s, s * 2, s, dark);

		// inner
		fillRectPx(graphics, x - s + 1, y - s * 2 + 1, s * 2 - 2, Math.max(1, s - 1), mid);
		fillRectPx(graphics, x - s * 2 + 1, y - s + 1, s * 4 - 2, Math.max(1, s - 1), mid);
		fillRectPx(graphics, x - s * 2 + 1, y, s * 4 - 2, Math.max(1, s - 1), light);
		fillRectPx(graphics, x - s + 1, y + s, s * 2 - 2, Math.max(1, s - 1), mid);

		// shine
		fillRectPx(graphics, x - s, y - s, Math.max(1, s), Math.max(1, s), shine);
	}

	private static void fillRectPx(GuiGraphicsExtractor graphics, float x, float y, int w, int h, int color) {
		if (w <= 0 || h <= 0) return;
		graphics.fill(Math.round(x), Math.round(y), Math.round(x) + w, Math.round(y) + h, color);
	}

	private void drawFallingCasinoCoins(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t, boolean mega) {
		// Randomized falling casino coins across the screen using textures/gui/moneda.png (16x16)
		float duration = mega ? 5.6f : 3.2f;
		if (t >= duration) return;

		float screenW = Math.max(160f, graphics.guiWidth());
		float screenH = Math.max(120f, graphics.guiHeight());
		float fadeIn = Paint.clamp(t / 0.20f, 0f, 1f);
		float fadeOut = Paint.clamp(1f - Math.max(0f, t - (duration - 0.85f)) / 0.85f, 0f, 1f);

		int count = mega ? 48 : 28;
		for (int i = 0; i < count; i++) {
			float r1 = hash01(i, 11);
			float r2 = hash01(i, 23);
			float r3 = hash01(i, 37);
			float r4 = hash01(i, 41);
			float r5 = hash01(i, 59);
			float r6 = hash01(i, 71);

			// Keep native 16x16 pixel art crisp (1.0x or 1.5x scale)
			float sizeScale = mega ? (r4 < 0.65f ? 1.0f : 1.5f) : 1.0f;
			float size = 16f * sizeScale;
			float spreadW = Math.min(screenW * 0.92f, mega ? 460f : 360f);
			float baseX = cx - spreadW / 2f + r1 * spreadW;
			float swayAmp = 6f + r2 * 18f;
			float swaySpeed = 1.4f + r3 * 2.6f;
			float phase = r4 * (float) (Math.PI * 2.0);
			float x = baseX + (float) Math.sin(t * swaySpeed + phase) * swayAmp;

			float fallSpeed = (mega ? 75f : 65f) + r5 * (mega ? 110f : 90f);
			float topY = -size - 10f;
			// Stop the coins above the bottom of the screen instead of letting them fall out of view.
			float bottomY = screenH * 0.78f;
			float totalTravel = Math.max(80f, bottomY - topY);
			float offset = r6 * totalTravel;
			float travel = (offset + t * fallSpeed) % totalTravel;
			float travelProgress = travel / totalTravel;
			float y = topY + travel;
			// Fade each coin out smoothly before it reaches bottomY.
			float edgeFade = Paint.clamp((1f - travelProgress) / 0.20f, 0f, 1f);

			float a = fadeIn * fadeOut * edgeFade * alpha * (0.72f + r3 * 0.28f);
			if (a <= 0.02f) continue;

			// Smooth horizontal spin around center while keeping exact 16x16 pixel art UV mapping.
			float spin = 0.28f + 0.72f * Math.abs((float) Math.cos(t * (3.6f + r5 * 4.2f) + phase));

			graphics.pose().pushMatrix();
			graphics.pose().translate(x, y);
			graphics.pose().scale(sizeScale * spin, sizeScale);
			RenderCompat.blit(
					graphics,
					CASINO_COIN,
					-8, -8,
					0.0f, 0.0f,
					16, 16,
					16, 16,
					16, 16,
					ARGB.white(Paint.clamp(a, 0f, 1f))
			);
			graphics.pose().popMatrix();
		}
	}

	private static float hash01(int i, int salt) {
		int n = i * 734287 ^ salt * 912931;
		n = (n << 13) ^ n;
		int nn = n * (n * n * 15731 + 789221) + 1376312589;
		return ((nn & 0x7fffffff) / (float) 0x7fffffff);
	}

	private void drawCreeperExplosionBehind(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t, float burst, boolean big) {
		// More Minecraft-like explosion: white/yellow flash then expanding smoke puffs + particles.
		float fade = Paint.clamp(1f - t / 1.4f, 0f, 1f);

		// Initial flash (bigger)
		if (t < 0.24f) {
			float a = (1f - t / 0.24f) * 0.9f * alpha;
			float s = big ? 1.35f : 1f;
			// bright core
			Paint.ellipse(graphics, cx, cy, 40f * s, 24f * s, Paint.argb(a, 255, 255, 245));
			Paint.ellipse(graphics, cx, cy, 64f * s, 36f * s, Paint.argb(a * 0.75f, 255, 235, 130));
			Paint.ellipse(graphics, cx, cy, 92f * s, 50f * s, Paint.argb(a * 0.40f, 255, 180, 80));
		}

		// Smoke/cloud puff rings (square-ish pixels)
		int puffs = big ? 36 : 28;
		for (int i = 0; i < puffs; i++) {
			float angle = (float) (i * (Math.PI * 2 / puffs));
			float rand = ((i * 17) % 7) / 7f;
			float dist = 12f + (float) Math.pow(Math.min(1f, t / 0.9f), 0.7f) * ((big ? 58f : 42f) + rand * (big ? 36f : 28f));
			float px = cx + (float) Math.cos(angle) * dist * 1.2f;
			float py = cy + (float) Math.sin(angle) * dist * 0.6f - 6f + t * 12f;
			float size = 8f + ((i % 4) * 3f) + (1f - fade) * 3f;
			// smoke colors darkening over time
			int gray = (int) (150 - Math.min(90, t * 80) - (i % 3) * 15);
			gray = Math.max(45, Math.min(180, gray));
			float a = fade * alpha * (0.55f - (i % 2) * 0.08f);
			pixelRectCentered(graphics, px, py, size, size * 0.75f, Paint.argb(a, gray, gray, gray));
			// lighter inner puff
			int lg = Math.min(210, gray + 35);
			pixelRectCentered(graphics, px - 1, py - 1, size * 0.55f, size * 0.4f, Paint.argb(a * 0.5f, lg, lg, lg));
		}

		// Small explosion particles shooting outward (MC-like squares)
		int particles = big ? 48 : 34;
		for (int i = 0; i < particles; i++) {
			float angle = (float) (i * (Math.PI * 2 / particles) + 0.3f);
			float sp = 0.6f + ((i * 11) % 7) * 0.08f;
			float dist = 10f + t * (big ? 150f : 110f) * sp;
			float px = cx + (float) Math.cos(angle) * dist;
			float py = cy + (float) Math.sin(angle) * dist * 0.58f + t * t * 28f;
			float a = Paint.clamp(1f - t / 1.2f, 0f, 1f) * alpha;
			if (a <= 0.02f) continue;
			// color shifts from yellow -> orange -> dark gray
			int rgb;
			if (t < 0.15f) rgb = 0xFFF2A8;
			else if (t < 0.35f) rgb = 0xD9A05A;
			else if (t < 0.7f) rgb = 0x8A8A8A;
			else rgb = 0x5A5A5A;
			fillPixel(graphics, px, py, (i % 4 == 0 ? 4 : 3), Paint.argb(a, (rgb >> 16) & 0xFF, (rgb >> 8) & 0xFF, rgb & 0xFF));
		}

		// lingering smoke rising
		for (int i = 0; i < 8; i++) {
			float x = cx - 28f + i * 8f + (float) Math.sin(t * 1.8f + i) * 4f;
			float y = cy - 10f - t * (22f + (i % 3) * 6f);
			float a = Paint.clamp(1f - t / 1.6f, 0f, 1f) * alpha * 0.35f;
			int g = 90 + (i * 9 % 35);
			pixelRectCentered(graphics, x, y, 8f, 6f, Paint.argb(a, g, g, g));
		}
	}

	private void startNextIfIdle() {
		synchronized (queue) {
			if (!active && !queue.isEmpty()) {
				startNext();
			}
		}
	}

	private void postCurrentMessage() {
		if (posted || current == null) {
			return;
		}
		posted = true;
		// Show chat again at result time (before replaying the result message).
		if (current.originalMessage() == null) {
			return;
		}
		ChatFilter.replayToChat(current.originalMessage());
	}

	private void playSpinTicks(float time, float progress) {
		if (time < nextTick) {
			return;
		}
		float interval = 0.032f + 0.20f * progress * progress + 0.60f * progress * progress * progress * progress;
		tickCount++;
		Sfx.tick(0.85f + progress * 0.75f + (tickCount & 1) * 0.035f);
		nextTick = time + interval;
	}

	private void tickDemo() {
		if (Minecraft.getInstance().player == null) {
			return;
		}
		long now = System.nanoTime();
		if (demoNextAt == 0L) {
			demoNextAt = now + 1_200_000_000L;
			return;
		}
		if (now < demoNextAt) {
			return;
		}
		demoWin = !demoWin;
		fire(demoWin ? "JACKPOT! You just DOUBLED a Necron's Handle" : "WOMP WOMP! You just DELETED a Necron's Handle");
		fire(demoWin ? "WOMP WOMP! You just DELETED a Summoning Eye" : "JACKPOT! You just DOUBLED a Summoning Eye");
		fire(demoWin ? "JACKPOT! You just DOUBLED a Judgement Core" : "WOMP WOMP! You just DELETED a Judgement Core");
		fire(demoWin ? "WOMP WOMP! You just DELETED a Warden Heart" : "JACKPOT! You just DOUBLED a Warden Heart");
		demoNextAt = now + 25_000_000_000L;
	}

	private void fire(String text) {
		ClientReceiveMessageEvents.ALLOW_GAME.invoker().allowReceiveGameMessage(Component.literal(text), false);
	}

	private void drawCoin(GuiGraphicsExtractor graphics, float cx, float cy, float squash, float alpha, boolean spinning, boolean front, float time, float spinSeconds, float sizeScale) {
		// The whole face rotates by squashing on X (including symbol).
		boolean showGreen = win ? (!spinning || front) : (spinning && !front);
		// Fixed size (no breathing/wobble) unless dye mode scales it.
		float rx = RADIUS * sizeScale;
		float ry = RADIUS * sizeScale;

		int rimColor = showGreen ? Paint.argb(alpha, 24, 92, 32) : Paint.argb(alpha, 110, 24, 24);
		int faceColor = showGreen ? Paint.argb(alpha, 56, 196, 86) : Paint.argb(alpha, 212, 62, 62);
		int innerColor = showGreen ? Paint.argb(alpha, 40, 150, 68) : Paint.argb(alpha, 170, 44, 44);
		int shineColor = Paint.argb(alpha * 0.35f, 255, 255, 255);
		int shadowColor = Paint.argb(0.32f * alpha, 0, 0, 0);

		// Shadow follows coin width
		pixelEllipse(graphics, cx, cy + ry + 5f, rx * squash * 0.85f, 5f, shadowColor);

		if (squash < 0.08f) {
			fillPixelRect(graphics, cx - 2, cy - ry, 4, ry * 2f, rimColor);
			fillPixelRect(graphics, cx - 1, cy - ry + 2, 2, ry * 2f - 4, faceColor);
			return;
		}

		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, cy);
		graphics.pose().scale(squash, 1f);

		pixelEllipse(graphics, 0, 0, rx, ry, rimColor);
		pixelEllipse(graphics, 0, 0, rx - PIX, ry - PIX, faceColor);
		pixelEllipse(graphics, 0, 0, rx - PIX * 3, ry - PIX * 3, innerColor);

		// Bevel highlight
		float hlRx = Math.max(2f, rx - PIX * 2);
		float hlRy = Math.max(2f, ry - PIX * 2);
		for (int py = -Math.round(hlRy); py <= -Math.round(hlRy * 0.15f); py += PIX) {
			float trow = (float) py / hlRy;
			float nx = (float) Math.sqrt(Math.max(0f, 1f - trow * trow));
			float rowW = hlRx * nx;
			int yy = snap(py);
			int x1 = snap(-rowW + PIX);
			int x2 = snap(-rowW * 0.2f);
			if (x2 > x1) {
				graphics.fill(x1, yy, x2, yy + PIX, shineColor);
			}
		}

		int markColor = showGreen ? Paint.argb(alpha, 225, 255, 210) : Paint.argb(alpha, 255, 225, 225);
		int markDark = Paint.argb(alpha * 0.25f, 0, 0, 0);
		if (showGreen) {
			drawCheckMark(graphics, 0, 0, rx, ry, markColor, markDark);
		} else {
			drawXMark(graphics, 0, 0, rx, ry, markColor, markDark);
		}

		graphics.pose().popMatrix();
	}

	private static void drawCheckMark(GuiGraphicsExtractor graphics, float cx, float cy, float rx, float ry, int color, int shadow) {
		float s = Math.min(rx, ry);
		float thickness = Math.max(PIX, snap(s * 0.24f));
		// Clean pixel checkmark (two segments), centered and big.
		float x1 = cx - s * 0.55f;
		float y1 = cy - s * 0.05f;
		float x2 = cx - s * 0.12f;
		float y2 = cy + s * 0.42f;
		float x3 = cx + s * 0.60f;
		float y3 = cy - s * 0.48f;
		drawThickPixelLine(graphics, x1, y1 + PIX, x2, y2 + PIX, (int) thickness, shadow);
		drawThickPixelLine(graphics, x2, y2 + PIX, x3, y3 + PIX, (int) thickness, shadow);
		drawThickPixelLine(graphics, x1, y1, x2, y2, (int) thickness, color);
		drawThickPixelLine(graphics, x2, y2, x3, y3, (int) thickness, color);
	}

	private static void drawXMark(GuiGraphicsExtractor graphics, float cx, float cy, float rx, float ry, int color, int shadow) {
		float s = Math.min(rx, ry) * 0.62f;
		float thickness = Math.max(PIX, snap(Math.min(rx, ry) * 0.24f));
		drawThickPixelLine(graphics, cx - s, cy - s + PIX, cx + s, cy + s + PIX, (int) thickness, shadow);
		drawThickPixelLine(graphics, cx + s, cy - s + PIX, cx - s, cy + s + PIX, (int) thickness, shadow);
		drawThickPixelLine(graphics, cx - s, cy - s, cx + s, cy + s, (int) thickness, color);
		drawThickPixelLine(graphics, cx + s, cy - s, cx - s, cy + s, (int) thickness, color);
	}

	private static void pixelEllipse(GuiGraphicsExtractor graphics, float cx, float cy, float rx, float ry, int color) {
		if (rx <= 0 || ry <= 0) return;
		int minY = snap(cy - ry);
		int maxY = snap(cy + ry);
		for (int y = minY; y <= maxY; y += PIX) {
			float dy = (y + PIX * 0.5f - cy) / ry;
			float inside = 1f - dy * dy;
			if (inside < 0f) continue;
			float dx = (float) Math.sqrt(inside) * rx;
			int x1 = snap(cx - dx);
			int x2 = snap(cx + dx) + PIX;
			graphics.fill(x1, y, x2, y + PIX, color);
		}
	}

	private static void fillPixel(GuiGraphicsExtractor graphics, float x, float y, int size, int color) {
		int sx = snap(x);
		int sy = snap(y);
		int s = Math.max(PIX, ((size + PIX - 1) / PIX) * PIX);
		graphics.fill(sx, sy, sx + s, sy + s, color);
	}

	private static void fillPixelRect(GuiGraphicsExtractor graphics, float x, float y, float w, float h, int color) {
		int x1 = snap(x);
		int y1 = snap(y);
		int x2 = snap(x + w) + PIX;
		int y2 = snap(y + h) + PIX;
		graphics.fill(x1, y1, x2, y2, color);
	}

	private static int snap(float v) {
		return Math.round(v / PIX) * PIX;
	}

	private static void pixelRectCentered(GuiGraphicsExtractor graphics, float cx, float cy, float w, float h, int color) {
		int x1 = Math.round(cx - w / 2f);
		int y1 = Math.round(cy - h / 2f);
		int x2 = Math.round(cx + w / 2f);
		int y2 = Math.round(cy + h / 2f);
		if (x2 <= x1) x2 = x1 + 1;
		if (y2 <= y1) y2 = y1 + 1;
		graphics.fill(x1, y1, x2, y2, color);
	}

	private static int lerpRgb(int a, int b, float t) {
		t = Paint.clamp(t, 0f, 1f);
		int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
		int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
		int r = Math.round(ar + (br - ar) * t);
		int g = Math.round(ag + (bg - ag) * t);
		int bl = Math.round(ab + (bb - ab) * t);
		return (r << 16) | (g << 8) | bl;
	}

	private static void drawThickPixelLine(GuiGraphicsExtractor graphics, float x1, float y1, float x2, float y2, int thickness, int color) {
		float dx = x2 - x1;
		float dy = y2 - y1;
		int steps = Math.max(1, (int) (Math.max(Math.abs(dx), Math.abs(dy)) / PIX));
		int ss = Math.max(PIX, (thickness / PIX) * PIX);
		int tHalf = ss / 2;
		for (int i = 0; i <= steps; i++) {
			float t = (float) i / (float) steps;
			float x = x1 + dx * t;
			float y = y1 + dy * t;
			int sx = snap(x) - tHalf;
			int sy = snap(y) - tHalf;
			graphics.fill(sx, sy, sx + ss, sy + ss, color);
		}
	}

	private void drawLabels(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, boolean spinning, float time, float spinSeconds, float sizeScale) {
		Font font = Minecraft.getInstance().font;
		int shadow = Paint.argb(alpha * 0.7f, 0, 0, 0);
		float textScale = 1.15f;
		float coinR = RADIUS * sizeScale;

		// Queue: show on the RIGHT of the coin (not below). Secret: names only.
		List<ChatFilter.Result> upcoming;
		synchronized (queue) {
			upcoming = new ArrayList<>(queue);
		}
		if (!upcoming.isEmpty()) {
			ChatFilter.Result next = upcoming.get(0);
			String nextName = next.item() == null ? I18n.itemFallback() : next.item();
			String nextDisplay = displayItemName(nextName);
			int baseX = Math.round(cx + coinR + 18);
			int baseY = Math.round(cy - 10);
			// Queued drops are always shown in grey; only the item currently
			// spinning shows its real rarity colour.
			int queuedNextColor = Paint.argb(alpha * 0.85f, 170, 170, 170);
			int queuedMoreColor = Paint.argb(alpha * 0.60f, 170, 170, 170);

			graphics.pose().pushMatrix();
			graphics.pose().translate(baseX, baseY);
			graphics.pose().scale(textScale, textScale);
			Paint.text(graphics, font, I18n.nextLabel(), 0, 0, Paint.argb(alpha * 0.75f, 200, 200, 200), true, shadow);
			Paint.fittedText(graphics, font, nextDisplay, 0, 11, 140, queuedNextColor, true, shadow);
			int extra = Math.min(2, upcoming.size() - 1);
			for (int i = 0; i < extra; i++) {
				String n = upcoming.get(i + 1).item();
				if (n == null) n = I18n.itemFallback();
				Paint.fittedText(graphics, font, displayItemName(n), 0, 24 + i * 10, 140, queuedMoreColor, true, shadow);
			}
			graphics.pose().popMatrix();
		}

		int textY = Math.round(cy + coinR + 16f);

		if (spinning) {
			String rolling = displayItemName(itemName);
			int rollingColor = Rarity.argb(itemColor, alpha * 0.98f);
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, textY);
			graphics.pose().scale(textScale, textScale);
			Paint.centeredFittedText(graphics, font, rolling, 0, 0, 190, rollingColor, true, shadow);
			graphics.pose().popMatrix();
			return;
		}

		float appear = Paint.clamp((time - spinSeconds) / 0.18f, 0f, 1f);
		String title = win ? "JACKPOT!" : "WOMP WOMP!";

		float pop = 1f + (1f - appear) * 0.65f + (win ? (float) Math.sin((time - spinSeconds) * 10f) * 0.04f : 0f);
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, textY + 4);
		graphics.pose().scale(textScale * pop, textScale * pop);
		if (win) {
			drawRainbowCenteredText(graphics, font, title, 0, -4, alpha * appear, time);
		} else {
			int titleColor = Paint.argb(alpha * appear, 255, 95, 95);
			Paint.centeredText(graphics, font, title, 0, -4, titleColor, true, shadow);
		}
		graphics.pose().popMatrix();

		String itemText = displayItemName(itemName);
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, textY + 18);
		graphics.pose().scale(textScale, textScale);
		int landedColor = Rarity.argb(itemColor, alpha * appear);
		Paint.centeredFittedText(graphics, font, itemText, 0, 0, 190, landedColor, true, shadow);
		graphics.pose().popMatrix();

		String action = win ? I18n.overlayWin() : I18n.overlayLoss();
		int actionColor = win ? Paint.argb(alpha * appear, 150, 255, 180) : Paint.argb(alpha * appear, 255, 130, 130);
		graphics.pose().pushMatrix();
		graphics.pose().translate(cx, textY + 33);
		graphics.pose().scale(textScale, textScale);
		Paint.centeredText(graphics, font, action, 0, 0, actionColor, true, shadow);
		graphics.pose().popMatrix();
	}

	private static void drawRainbowCenteredText(GuiGraphicsExtractor graphics, Font font, String text, int centerX, int y, float alpha, float time) {
		int totalWidth = font.width(text);
		int x = centerX - totalWidth / 2;
		int shadow = Paint.argb(alpha * 0.7f, 0, 0, 0);
		for (int i = 0; i < text.length(); i++) {
			char ch = text.charAt(i);
			String s = String.valueOf(ch);
			// Fast per-letter rainbow
			float hue = (time * 0.8f + i * 0.12f) % 1.0f;
			if (hue < 0) hue += 1.0f;
			int rgb = hsvToRgb(hue, 0.85f, 1.0f);
			int color = (Math.round(Paint.clamp(alpha, 0f, 1f) * 255) << 24) | (rgb & 0x00FFFFFF);
			graphics.text(font, s, x + 1, y + 1, shadow, false);
			graphics.text(font, s, x, y, color, false);
			x += font.width(s);
		}
	}

	private static int hsvToRgb(float h, float s, float v) {
		h = h - (float) Math.floor(h);
		float c = v * s;
		float x = c * (1f - Math.abs((h * 6f) % 2f - 1f));
		float m = v - c;
		float r1, g1, b1;
		float hh = h * 6f;
		if (hh < 1f) { r1 = c; g1 = x; b1 = 0; }
		else if (hh < 2f) { r1 = x; g1 = c; b1 = 0; }
		else if (hh < 3f) { r1 = 0; g1 = c; b1 = x; }
		else if (hh < 4f) { r1 = 0; g1 = x; b1 = c; }
		else if (hh < 5f) { r1 = x; g1 = 0; b1 = c; }
		else { r1 = c; g1 = 0; b1 = x; }
		int r = Math.round((r1 + m) * 255f);
		int g = Math.round((g1 + m) * 255f);
		int b = Math.round((b1 + m) * 255f);
		r = Math.max(0, Math.min(255, r));
		g = Math.max(0, Math.min(255, g));
		b = Math.max(0, Math.min(255, b));
		return (r << 16) | (g << 8) | b;
	}

	private static boolean isDye(String itemName) {
		if (itemName == null) return false;
		String n = itemName.toLowerCase(java.util.Locale.ROOT).trim();
		return n.endsWith(" dye") || n.endsWith("dye") && n.contains(" ");
	}

	private static int hsvToArgb(float alpha, float h, float s, float v) {
		int rgb = hsvToRgb(h, s, v);
		int a = Math.round(Paint.clamp(alpha, 0f, 1f) * 255);
		return (a << 24) | (rgb & 0x00FFFFFF);
	}

	private void drawDyeWinBurst(GuiGraphicsExtractor graphics, float cx, float cy, float alpha, float t) {
		// Extra dopamine burst for dye wins: rainbow shockwaves + confetti sparkles
		float fade = Paint.clamp(1f - t / 2.2f, 0f, 1f);
		for (int ring = 0; ring < 3; ring++) {
			float rt = t - ring * 0.12f;
			if (rt < 0f) continue;
			float radius = 18f + rt * 90f;
			float a = Paint.clamp(1f - rt / 1.1f, 0f, 1f) * alpha * 0.35f;
			if (a <= 0.01f) continue;
			int dots = 36;
			for (int i = 0; i < dots; i++) {
				float ang = (float) (i * (Math.PI * 2 / dots) + rt * 0.8f);
				float px = cx + (float) Math.cos(ang) * radius;
				float py = cy + (float) Math.sin(ang) * radius * 0.55f;
				int c = hsvToArgb(a, ((i / (float) dots) + t * 0.25f) % 1f, 0.85f, 1f);
				fillPixel(graphics, px, py, 3, c);
			}
		}

		// Confetti rain/sparkles
		for (int i = 0; i < 60; i++) {
			float r1 = hash01(i, 101);
			float r2 = hash01(i, 203);
			float r3 = hash01(i, 307);
			float x = cx - 140f + r1 * 280f + (float) Math.sin(t * (2f + r2 * 2f) + i) * 10f;
			float y = cy - 90f + ((t * (45f + r3 * 90f) + r2 * 220f) % 220f);
			float tw = 0.5f + 0.5f * (float) Math.sin(t * 16f + i * 0.7f);
			float a = fade * alpha * (0.25f + 0.55f * tw);
			if (a <= 0.02f) continue;
			int c = hsvToArgb(a, (r1 + t * 0.3f + i * 0.03f) % 1f, 0.9f, 1f);
			int w = 2 + (i % 3);
			int h = 2 + ((i / 3) % 3);
			graphics.fill(Math.round(x), Math.round(y), Math.round(x) + w, Math.round(y) + h, c);
		}

		// Bright center rays
		if (t < 1.1f) {
			float a = (1f - t / 1.1f) * alpha * 0.45f;
			for (int i = 0; i < 12; i++) {
				float ang = (float) (i * (Math.PI * 2 / 12) + t * 0.6f);
				float len = 35f + t * 55f;
				float x2 = cx + (float) Math.cos(ang) * len;
				float y2 = cy + (float) Math.sin(ang) * len * 0.6f;
				drawThickPixelLine(graphics, cx, cy, x2, y2, 3, hsvToArgb(a, (i / 12f + t * 0.2f) % 1f, 0.7f, 1f));
			}
		}
	}

	private static String displayItemName(String itemName) {
		return ChatFilter.displayItemName(itemName);
	}

}