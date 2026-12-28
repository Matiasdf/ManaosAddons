package com.cointoss;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;

/**
 * Ragnarock helper.
 *
 * <p>Detection is based on the action bar (and chat copies of it) showing
 * {@code CASTING IN 3s/2s/1s}, followed by a wolf howl sound. The casting
 * countdown has three selectable modes:
 * <ul>
 *   <li>{@code first3}: only the first {@code CASTING IN 3s} starts a 3s countdown
 *       and later 2s/1s updates do not re-anchor it.</li>
 *   <li>{@code one}: only {@code CASTING IN 1s} starts a 1s millisecond countdown.</li>
 *   <li>{@code each}: every {@code CASTING IN} second resets a 1s countdown,
 *       re-anchored by the Ragnarock lever-click sound when the action bar is
 *       missing or late.</li>
 * </ul>
 * The wolf howl starts the damage buff, the big cast text and the local
 * configured sound. The damage/cooldown HUD shows fixed 10s damage and 20s base
 * cooldown countdowns (reduced when the Mage dungeon option is enabled); the
 * cast text has its own position, size, duration and {@code &} colour codes.
 */
public final class RagnarockHud implements HudElement {
	public static final RagnarockHud INSTANCE = new RagnarockHud();

	private static final long BUFF_MS = 10_000L;
	private static final double BASE_COOLDOWN_SECONDS = 20.0;
	private static final double MAGE_MIN_COOLDOWN_SECONDS = 5.0;
	private static final int MAGE_LEVEL_MIN = 1;
	private static final int MAGE_LEVEL_MAX = 50;
	private static final long CASTING_TRIGGER_WINDOW_MS = 3500L;
	private static final long LEVER_CHAIN_WINDOW_MS = 1500L;
	private static final long LEVER_BACKDATE_WINDOW_MS = 300L;
	private static final long LEVER_DOUBLE_CLICK_GUARD_MS = 80L;
	private static final long MUTE_HOWL_WINDOW_MS = 4000L;
	private static final long CANCELLED_DISPLAY_MS = 3000L;
	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;

	private static final Pattern CASTING_ACTIONBAR = Pattern.compile("casting\\s+in\\s+\\d+\\s*s", Pattern.CASE_INSENSITIVE);
	private static final Pattern CASTING_NUMBER = Pattern.compile("casting\\s+in\\s+(\\d+)\\s*s", Pattern.CASE_INSENSITIVE);

	/** Timestamp of the current casting countdown anchor (may be backdated to a lever click). */
	private static volatile long lastCastingMs = 0L;
	/** Duration in milliseconds of the current anchored countdown step. */
	private static volatile long castingDurationMs = 0L;
	/** Last {@code CASTING IN Ns} number that anchored the countdown. */
	private static volatile int castingNumber = 0;
	/** Receipt time of the last accepted countdown anchor (for duplicate filtering). */
	private static volatile long lastAnchorAtMs = 0L;
	/** Number of the last accepted casting signal. */
	private static volatile int lastSignalNumber = 0;
	/** Static 3s/2s label shown in the 1s mode before CASTING IN 1s starts the countdown. */
	private static volatile int staticCastingNumber = 0;
	private static volatile long staticCastingUntilMs = 0L;
	/** Last CASTING IN (action bar/chat) or accepted fallback lever click; keeps the cast context alive. */
	private static volatile long lastCastingSignalMs = 0L;
	/** Last lever-click (Ragnarock use sound) timestamp. */
	private static volatile long lastLeverClickMs = 0L;
	private static volatile long castTextEndMs = 0L;
	private static volatile long buffEndMs = 0L;
	private static volatile long cooldownEndMs = 0L;
	private static volatile long muteHowlUntilMs = 0L;
	private static volatile long cancelledUntilMs = 0L;

	private RagnarockHud() {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			String plain = message == null ? "" : message.getString();
			long now = System.currentTimeMillis();
			if (overlay) {
				onActionbarAt(plain, now);
			} else {
				if (isCancelledMessage(plain)) onCancelledAt(now);
				onChatLineAt(plain, now);
			}
		});
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			if (client != null && client.getSoundManager() != null) {
				client.getSoundManager().addListener(RagnarockHud::onSound);
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(RagnarockHud::tick);
		HudElementRegistry.attachElementAfter(
				VanillaHudElements.MISC_OVERLAYS,
				Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "ragnarock_hud"),
				INSTANCE
		);
	}

	private static void tick(Minecraft client) {
		if (!Config.ragnarockEnabled || client == null || client.player == null || client.level == null) {
			clearCastingState();
			muteHowlUntilMs = 0L;
			cancelledUntilMs = 0L;
			lastLeverClickMs = 0L;
		}
	}

	/** Reads the action bar looking for the Ragnarock casting countdown. */
	static void onActionbar(String raw) {
		onActionbarAt(raw, System.currentTimeMillis());
	}

	/**
	 * Action bar handler with an explicit clock (also used by the offline tests).
	 */
	static void onActionbarAt(String raw, long now) {
		if (!Config.ragnarockEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (!CASTING_ACTIONBAR.matcher(plain).find()) return;
		handleCastingSignal(parseCastingNumber(plain), now);
	}

	/** Chat copy of the casting countdown (non-action-bar line). */
	static void onChatLineAt(String raw, long now) {
		if (!Config.ragnarockEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (!CASTING_ACTIONBAR.matcher(plain).find()) return;
		handleCastingSignal(parseCastingNumber(plain), now);
	}

	private static void handleCastingSignal(int number, long now) {
		if (number <= 0) return;
		RagnarockCountdownMode mode = RagnarockCountdownMode.parse(Config.ragnarockCountdownMode);
		synchronized (RagnarockHud.class) {
			// Only "CASTING IN 1s" arms the default wolf howl mute window.
			if (Config.ragnarockMuteDefaultHowl && number == 1) {
				muteHowlUntilMs = now + MUTE_HOWL_WINDOW_MS;
			}
			// Any CASTING IN line keeps the cast context alive for the wolf howl.
			lastCastingSignalMs = now;
			switch (mode) {
				case FIRST_3S -> {
					if (number != 3) break;
					// Ignore repeated 3s lines while the 3s countdown is already running.
					if (castingDurationMs > 0L && lastCastingMs > 0L && now - lastCastingMs < 3000L) break;
					anchorCasting(now, 3000L, number, now);
				}
				case ONE_SECOND -> {
					if (number > 1) {
						// 3s and 2s are static labels (they do not tick down); only 1s starts the countdown.
						staticCastingNumber = number;
						staticCastingUntilMs = now + CASTING_TRIGGER_WINDOW_MS;
						lastCastingMs = 0L;
						castingDurationMs = 0L;
						castingNumber = 0;
						break;
					}
					if (number != 1) break;
					// The server repeats "CASTING IN 1s" while the countdown runs; ignore duplicates.
					if (castingDurationMs > 0L && lastCastingMs > 0L
							&& lastSignalNumber == number && now - lastCastingMs < 1000L) break;
					staticCastingNumber = 0;
					staticCastingUntilMs = 0L;
					anchorCasting(now, 1000L, number, now);
				}
				case EACH_SECOND -> {
					// Ignore repeated lines for the same second while its 1s countdown is running.
					if (castingDurationMs > 0L && lastCastingMs > 0L
							&& lastSignalNumber == number && now - lastCastingMs < 1000L) break;
					long anchor = backdatedAnchor(now);
					anchorCasting(anchor, 1000L, number, now);
				}
			}
		}
	}

	/** Uses a very recent lever click as the exact anchor for the current second. */
	private static long backdatedAnchor(long now) {
		long click = lastLeverClickMs;
		if (click > 0L && now >= click && now - click <= LEVER_BACKDATE_WINDOW_MS) return click;
		return now;
	}

	private static void anchorCasting(long anchorMs, long durationMs, int number, long now) {
		lastCastingMs = anchorMs;
		castingDurationMs = durationMs;
		castingNumber = number;
		lastAnchorAtMs = now;
		lastSignalNumber = number;
		if (now >= cooldownEndMs) {
			cooldownEndMs = now + cooldownMs();
		}
	}

	/** Clears the active casting countdown and cast context. */
	private static void clearCastingState() {
		lastCastingMs = 0L;
		castingDurationMs = 0L;
		castingNumber = 0;
		lastAnchorAtMs = 0L;
		lastSignalNumber = 0;
		lastCastingSignalMs = 0L;
		staticCastingNumber = 0;
		staticCastingUntilMs = 0L;
	}

	/**
	 * Remaining casting time in seconds, counted with the client clock from the
	 * current countdown anchor. Exact (no cumulative drift): remaining is always
	 * computed directly from the anchor timestamp.
	 */
	static double castingRemainingAt(long now) {
		long seen = lastCastingMs;
		long duration = castingDurationMs;
		if (seen <= 0L || duration <= 0L) return 0.0;
		if (now <= seen) return duration / 1000.0;
		double remaining = (seen + duration - now) / 1000.0;
		return Math.max(0.0, remaining);
	}

	/**
	 * Casting line shown in the HUD.
	 * <ul>
	 *   <li>{@code FIRST_3S}: one 3s countdown anchored only on CASTING IN 3s,
	 *       shown with tenths for every value (3.0, 2.9, ..., 0.9, ...).</li>
	 *   <li>{@code ONE_SECOND}: CASTING IN 3s/2s are static labels (3s, 2s) and
	 *       only CASTING IN 1s starts the tenths countdown (1s, 0.9s, 0.8s, ...).</li>
	 *   <li>{@code EACH_SECOND}: keeps the server number and ticks it down with
	 *       tenths, reset on every CASTING IN second.</li>
	 * </ul>
	 */
	static String castingLineAt(long now) {
		RagnarockCountdownMode mode = RagnarockCountdownMode.parse(Config.ragnarockCountdownMode);
		double remaining = castingRemainingAt(now);
		if (mode == RagnarockCountdownMode.ONE_SECOND) {
			if (remaining > 0.0) return I18n.ragCastingWholeThenTenths(remaining);
			int number = staticCastingNumber;
			if (number > 1 && now <= staticCastingUntilMs) {
				return I18n.ragCastingWholeThenTenths(number);
			}
			return null;
		}
		if (remaining <= 0.0) return null;
		if (mode == RagnarockCountdownMode.FIRST_3S) {
			return I18n.ragCasting(remaining);
		}
		if (mode == RagnarockCountdownMode.EACH_SECOND) {
			int number = castingNumber;
			double shown = Math.max(0.0, (number - 1) + remaining);
			return I18n.ragCasting(shown);
		}
		return I18n.ragCasting(remaining);
	}

	private static int parseCastingNumber(String plain) {
		Matcher m = CASTING_NUMBER.matcher(plain == null ? "" : plain);
		if (!m.find()) return 0;
		try {
			return Math.max(0, Integer.parseInt(m.group(1)));
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}

	static boolean isCancelledMessage(String raw) {
		if (raw == null || raw.isEmpty()) return false;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		return plain.contains("ragnarock was cancelled due to taking damage")
				|| plain.contains("ragnarock was canceled due to taking damage");
	}

	/** Shows CANCELLED in the HUD when the server cancels Ragnarock. */
	static void onCancelledAt(long now) {
		if (!Config.ragnarockEnabled) return;
		synchronized (RagnarockHud.class) {
			cancelledUntilMs = now + CANCELLED_DISPLAY_MS;
			clearCastingState();
		}
	}

	static long cancelledUntilMsForTests() {
		return cancelledUntilMs;
	}

	static int castingNumberForTests() {
		return castingNumber;
	}

	private static void onSound(SoundInstance sound, WeighedSoundEvents soundEvent, float volume) {
		if (!Config.ragnarockEnabled || sound == null) return;
		long now = System.currentTimeMillis();
		if (isWolfHowl(sound, soundEvent)) {
			triggerCastAt(now);
			return;
		}
		if (isLeverClick(sound, soundEvent)) {
			onLeverClickAt(now);
		}
	}

	/**
	 * Lever-click (Ragnarock use sound) fallback for {@code each}-second mode:
	 * re-anchors the 1s countdown precisely and keeps it working when the
	 * {@code CASTING IN} action bar line is hidden by another action bar.
	 */
	static void onLeverClickAt(long now) {
		if (!Config.ragnarockEnabled) return;
		synchronized (RagnarockHud.class) {
			long previousClick = lastLeverClickMs;
			lastLeverClickMs = now;
			if (RagnarockCountdownMode.parse(Config.ragnarockCountdownMode) != RagnarockCountdownMode.EACH_SECOND) return;
			if (previousClick > 0L && now >= previousClick && now - previousClick < LEVER_DOUBLE_CLICK_GUARD_MS) return;
			long signal = lastCastingSignalMs;
			if (signal <= 0L || now < signal || now - signal > LEVER_CHAIN_WINDOW_MS) return;
			// If the countdown is already anchored at (or after) this click, keep it.
			if (lastCastingMs >= now) return;
			int number = lastSignalNumber > 0 ? lastSignalNumber : 1;
			anchorCasting(now, 1000L, number, now);
			lastCastingSignalMs = now;
		}
	}

	/**
	 * Triggered by the wolf howl after the casting action bar was seen. Starts
	 * the buff, cast text and local sound. The cooldown was already started by
	 * the casting signal, so it is not reset or extended here.
	 */
	static boolean triggerCastAt(long now) {
		if (!Config.ragnarockEnabled) return false;
		synchronized (RagnarockHud.class) {
			long signal = lastCastingSignalMs > 0L ? lastCastingSignalMs : lastCastingMs;
			if (signal <= 0L || now - signal > CASTING_TRIGGER_WINDOW_MS) return false;
			// Consume the casting state so extra wolf sounds don't retrigger it.
			clearCastingState();
			cast(now);
			return true;
		}
	}

	private static void cast(long now) {
		long textMs = Math.round(Config.ragnarockTextSeconds * 1000.0);
		castTextEndMs = now + Math.max(0L, textMs);
		buffEndMs = now + BUFF_MS;
		// Safety fallback if a wolf howl was somehow accepted without an accepted countdown signal.
		if (cooldownEndMs <= now) cooldownEndMs = now + cooldownMs();
		Sfx.ragnarock();
	}

	static long cooldownEndMsForTests() {
		return cooldownEndMs;
	}

	static long buffEndMsForTests() {
		return buffEndMs;
	}

	static long castTextEndMsForTests() {
		return castTextEndMs;
	}

	static void resetTimersForTests() {
		synchronized (RagnarockHud.class) {
			clearCastingState();
			lastLeverClickMs = 0L;
			castTextEndMs = 0L;
			buffEndMs = 0L;
			cooldownEndMs = 0L;
			muteHowlUntilMs = 0L;
			cancelledUntilMs = 0L;
		}
	}

	static long muteHowlUntilMsForTests() {
		return muteHowlUntilMs;
	}

	/**
	 * Ragnarock cooldown in seconds. Without Mage it is always 20s; with Mage it
	 * scales with the dungeon Mage level: {@code 20 * (1 - 0.25 - level * 0.01)}
	 * (level 1 = 14.8s, level 50 = 5.0s).
	 */
	static double cooldownSeconds() {
		if (!Config.ragnarockMageEnabled) return BASE_COOLDOWN_SECONDS;
		int level = Math.max(MAGE_LEVEL_MIN, Math.min(MAGE_LEVEL_MAX, Config.ragnarockMageLevel));
		double reduced = BASE_COOLDOWN_SECONDS * (1.0 - 0.25 - level * 0.01);
		return Math.max(MAGE_MIN_COOLDOWN_SECONDS, reduced);
	}

	static long cooldownMs() {
		return Math.round(cooldownSeconds() * 1000.0);
	}

	private static boolean isWolfHowl(SoundInstance sound, WeighedSoundEvents soundEvent) {
		try {
			Identifier id = sound.getIdentifier();
			if (id != null && isWolfSoundId(id.toString())) return true;
			if (soundEvent != null) {
				Sound resolved = soundEvent.getSound(SoundInstance.createUnseededRandom());
				if (resolved != null) {
					if (resolved.getLocation() != null && isWolfSoundId(resolved.getLocation().toString())) return true;
					if (resolved.getPath() != null && isWolfSoundId(resolved.getPath().toString())) return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	private static boolean isLeverClick(SoundInstance sound, WeighedSoundEvents soundEvent) {
		try {
			Identifier id = sound.getIdentifier();
			if (id != null && isLeverClickSoundId(id.toString())) return true;
			if (soundEvent != null) {
				Sound resolved = soundEvent.getSound(SoundInstance.createUnseededRandom());
				if (resolved != null) {
					if (resolved.getLocation() != null && isLeverClickSoundId(resolved.getLocation().toString())) return true;
					if (resolved.getPath() != null && isLeverClickSoundId(resolved.getPath().toString())) return true;
				}
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	static boolean isWolfSoundId(String id) {
		if (id == null || id.isEmpty()) return false;
		String s = id.toLowerCase(Locale.ROOT);
		return s.contains("wolf") || s.contains("howl") || s.contains("ragna");
	}

	/** True for the vanilla lever click sound ({@code block.lever.click}) used by Ragnarock. */
	static boolean isLeverClickSoundId(String id) {
		if (id == null || id.isEmpty()) return false;
		String s = id.toLowerCase(Locale.ROOT);
		return s.contains("lever") && (s.contains("click") || s.contains("toggle"));
	}

	/**
	 * True for the vanilla/default wolf howl sounds ({@code wolf.howl1},
	 * {@code wolf.howl2} and the {@code entity.wolf.howl} sound event).
	 */
	static boolean isDefaultWolfHowlId(String id) {
		if (id == null || id.isEmpty()) return false;
		String s = id.toLowerCase(Locale.ROOT);
		return s.contains("wolf.howl")
				|| s.contains("wolf/howl")
				|| s.contains("wolf_howl")
				|| s.contains("entity.wolf.howl");
	}

	/**
	 * True when the default wolf howl should be muted right now: the option is
	 * enabled, a {@code CASTING IN 1s} action bar was seen in the last ~4s and
	 * the sound is the default wolf howl.
	 */
	static boolean shouldMuteWolfHowlAt(String id, long now) {
		if (!Config.ragnarockEnabled || !Config.ragnarockMuteDefaultHowl) return false;
		long until = muteHowlUntilMs;
		if (until <= 0L || now > until) return false;
		return isDefaultWolfHowlId(id);
	}

	/** Sound-instance variant used by the sound playback mixin. */
	public static boolean shouldMuteDefaultWolfHowl(SoundInstance sound, long now) {
		if (!Config.ragnarockEnabled || !Config.ragnarockMuteDefaultHowl) return false;
		long until = muteHowlUntilMs;
		if (until <= 0L || now > until || sound == null) return false;
		try {
			Identifier id = sound.getIdentifier();
			if (id != null && isDefaultWolfHowlId(id.toString())) return true;
			Sound resolved = sound.getSound();
			if (resolved != null) {
				if (resolved.getLocation() != null && isDefaultWolfHowlId(resolved.getLocation().toString())) return true;
				if (resolved.getPath() != null && isDefaultWolfHowlId(resolved.getPath().toString())) return true;
			}
		} catch (Exception ignored) {
		}
		return false;
	}

	/**
	 * Called by the sound mixin right before cancelling a muted default wolf
	 * howl: the howl is not played, but it still counts as the Ragnarock cast.
	 */
	public static void onDefaultWolfHowlMuted(long now) {
		triggerCastAt(now);
	}

	/** Parses a decimal number of seconds, accepting a comma as separator. */
	static double parseSeconds(String raw, double fallback) {
		if (raw == null) return fallback;
		String s = raw.trim().replace(',', '.');
		if (s.isEmpty()) return fallback;
		try {
			double v = Double.parseDouble(s);
			return Double.isFinite(v) ? v : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	static double hudScale() {
		double s = Config.ragnarockHudScale;
		if (!Double.isFinite(s)) return 1.0;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	static double textScale() {
		double s = Config.ragnarockTextScale;
		if (!Double.isFinite(s)) return 2.5;
		return Math.max(MIN_SCALE, Math.min(MAX_SCALE, s));
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
		if (!Config.ragnarockEnabled) return;
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;

		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		long now = System.currentTimeMillis();

		// Damage/cooldown HUD (no cast text here anymore).
		int hx = Config.ragnarockHudX >= 0 ? Config.ragnarockHudX : width / 2;
		int hy = Config.ragnarockHudY >= 0 ? Config.ragnarockHudY : Math.round(height * 0.28f);
		hx = Math.max(0, Math.min(width, hx));
		hy = Math.max(0, Math.min(height, hy));
		renderHud(graphics, client.font, hx, hy, now, false);

		// Separate big movable cast text, centered on screen by default.
		int tx = Config.ragnarockTextX >= 0 ? Config.ragnarockTextX : width / 2;
		int ty = Config.ragnarockTextY >= 0 ? Config.ragnarockTextY : height / 2;
		tx = Math.max(0, Math.min(width, tx));
		ty = Math.max(0, Math.min(height, ty));
		renderText(graphics, client.font, tx, ty, now, false);
	}

	/** Renders the damage/cooldown HUD preview (used by the drag-position screen). */
	public static void renderPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderHud(graphics, client.font, cx, cy, System.currentTimeMillis(), true);
	}

	/** Renders the big cast text preview (used by its drag-position screen). */
	public static void renderTextPreview(GuiGraphicsExtractor graphics, int cx, int cy) {
		Minecraft client = Minecraft.getInstance();
		if (client == null || client.font == null) return;
		renderText(graphics, client.font, cx, cy, System.currentTimeMillis(), true);
	}

	private static void renderHud(GuiGraphicsExtractor graphics, Font font, int cx, int cy,
			long now, boolean preview) {
		String buffLine = null;
		if (Config.ragnarockShowBuff) {
			if (preview) buffLine = I18n.ragBuff(BUFF_MS / 1000.0);
			else if (buffEndMs > now) buffLine = I18n.ragBuff((buffEndMs - now) / 1000.0);
		}
		String cooldownLine = null;
		if (Config.ragnarockShowCooldown) {
			if (preview) cooldownLine = I18n.ragCooldown(cooldownSeconds());
			else if (cooldownEndMs > now) cooldownLine = I18n.ragCooldown((cooldownEndMs - now) / 1000.0);
		}
		String castingLine = null;
		if (!preview) {
			castingLine = castingLineAt(now);
		}
		String cancelledLine = null;
		if (!preview && cancelledUntilMs > now) {
			cancelledLine = I18n.ragCancelled();
		}

		int smallStep = font.lineHeight + 2;
		int lines = (buffLine != null ? 1 : 0) + (cooldownLine != null ? 1 : 0)
				+ (castingLine != null ? 1 : 0) + (cancelledLine != null ? 1 : 0);
		if (lines <= 0) return;
		int totalHeight = lines * smallStep;

		int shadow = 0xAA000000;
		float scale = (float) hudScale();

		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		int y = -totalHeight / 2;
		if (buffLine != null) {
			Paint.centeredText(graphics, font, buffLine, 0, y, 0xFF7CFF9B, true, shadow);
			y += smallStep;
		}
		if (cooldownLine != null) {
			Paint.centeredText(graphics, font, cooldownLine, 0, y, 0xFF9BE7FF, true, shadow);
			y += smallStep;
		}
		if (castingLine != null) {
			Paint.centeredText(graphics, font, castingLine, 0, y, 0xFFFFD27A, true, shadow);
			y += smallStep;
		}
		if (cancelledLine != null) {
			Paint.centeredText(graphics, font, cancelledLine, 0, y, 0xFFFF6B6B, true, shadow);
		}
		graphics.pose().popMatrix();
	}

	private static void renderText(GuiGraphicsExtractor graphics, Font font, int cx, int cy,
			long now, boolean preview) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		if (castText.trim().isEmpty()) return;
		boolean show = preview || castTextEndMs > now;
		if (!show) return;

		float scale = (float) textScale();
		int shadow = 0xAA000000;
		graphics.pose().pushMatrix();
		graphics.pose().translate((float) cx, (float) cy);
		graphics.pose().scale(scale, scale);
		Paint.legacyCenteredText(graphics, font, castText, 0, -(font.lineHeight / 2), 0xFFFFD27A, true, shadow);
		graphics.pose().popMatrix();
	}

	/** Approximate half-width of the damage/cooldown HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfWidth(Font font) {
		int maxW = 20;
		if (Config.ragnarockShowBuff) maxW = Math.max(maxW, font.width(I18n.ragBuff(BUFF_MS / 1000.0)));
		if (Config.ragnarockShowCooldown) {
			maxW = Math.max(maxW, font.width(I18n.ragCooldown(cooldownSeconds())));
		}
		maxW = Math.max(maxW, font.width(I18n.ragCasting(3.9)));
		maxW = Math.max(maxW, font.width(I18n.ragCasting(3.0)));
		maxW = Math.max(maxW, font.width(I18n.ragCastingWholeThenTenths(3.0)));
		maxW = Math.max(maxW, font.width(I18n.ragCastingWholeThenTenths(0.9)));
		maxW = Math.max(maxW, font.width(I18n.ragCancelled()));
		return Math.round(maxW * (float) hudScale() / 2f) + 8;
	}

	/** Approximate half-height of the damage/cooldown HUD in pixels, for the drag screen hitbox. */
	public static int hudHalfHeight(Font font) {
		int lines = (Config.ragnarockShowBuff ? 1 : 0) + (Config.ragnarockShowCooldown ? 1 : 0);
		if (lines <= 0) return 8;
		int total = lines * (font.lineHeight + 2);
		return Math.max(8, Math.round(total * (float) hudScale() / 2f) + 6);
	}

	/** Approximate half-width of the big cast text in pixels, for the drag screen hitbox. */
	public static int textHalfWidth(Font font) {
		String castText = Config.ragnarockText == null ? "" : Config.ragnarockText;
		int maxW = castText.trim().isEmpty() ? 20 : Math.max(20, Paint.legacyWidth(font, castText));
		return Math.round(maxW * (float) textScale() / 2f) + 8;
	}

	/** Approximate half-height of the big cast text in pixels, for the drag screen hitbox. */
	public static int textHalfHeight(Font font) {
		return Math.max(8, Math.round(font.lineHeight * (float) textScale() / 2f) + 6);
	}

	private static String stripFormatting(String value) {
		if (value == null) return "";
		return value
				.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "")
				.replace('\u00A0', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}
}
