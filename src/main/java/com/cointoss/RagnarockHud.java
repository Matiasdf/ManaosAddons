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
 * <p>Detection is based on the action bar ({@code CASTING IN 3s/2s/1s}) followed
 * by a wolf howl sound. The cooldown countdown starts the instant the casting
 * action bar appears, so the HUD counts down immediately. The wolf howl (only
 * valid while a casting action bar was just seen) then starts the damage buff,
 * the big cast text and the local configured sound, without extending the
 * cooldown. The damage/cooldown HUD shows fixed 10s damage and 20s base cooldown
 * countdowns (reduced when the Mage dungeon option is enabled); the cast text
 * has its own position, size, duration and {@code &} colour codes.
 */
public final class RagnarockHud implements HudElement {
	public static final RagnarockHud INSTANCE = new RagnarockHud();

	private static final long BUFF_MS = 10_000L;
	private static final double BASE_COOLDOWN_SECONDS = 20.0;
	private static final double MAGE_MIN_COOLDOWN_SECONDS = 5.0;
	private static final int MAGE_LEVEL_MIN = 1;
	private static final int MAGE_LEVEL_MAX = 50;
	private static final long CASTING_WINDOW_MS = 3000L;
	private static final long MUTE_HOWL_WINDOW_MS = 4000L;
	private static final long CANCELLED_DISPLAY_MS = 3000L;
	private static final double MIN_SCALE = 0.4;
	private static final double MAX_SCALE = 4.0;

	private static final Pattern CASTING_ACTIONBAR = Pattern.compile("casting\\s+in\\s+\\d+\\s*s", Pattern.CASE_INSENSITIVE);
	private static final Pattern CASTING_NUMBER = Pattern.compile("casting\\s+in\\s+(\\d+)\\s*s", Pattern.CASE_INSENSITIVE);
	private static final Pattern CASTING_ONE_SECOND = Pattern.compile("casting\\s+in\\s+1\\s*s", Pattern.CASE_INSENSITIVE);

	private static volatile long lastCastingMs = 0L;
	private static volatile int castingNumber = 0;
	private static volatile long castTextEndMs = 0L;
	private static volatile long buffEndMs = 0L;
	private static volatile long cooldownEndMs = 0L;
	private static volatile long muteHowlUntilMs = 0L;
	private static volatile long cancelledUntilMs = 0L;

	private RagnarockHud() {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			String plain = message == null ? "" : message.getString();
			if (overlay) {
				onActionbar(plain);
			} else if (isCancelledMessage(plain)) {
				onCancelledAt(System.currentTimeMillis());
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
			lastCastingMs = 0L;
			castingNumber = 0;
			muteHowlUntilMs = 0L;
			cancelledUntilMs = 0L;
		}
	}

	/** Reads the action bar looking for the Ragnarock casting countdown. */
	static void onActionbar(String raw) {
		onActionbarAt(raw, System.currentTimeMillis());
	}

	/**
	 * Action bar handler with an explicit clock (also used by the offline tests).
	 * The cooldown starts on the first {@code CASTING IN Ns} message; the later
	 * 2s/1s updates and the wolf howl must not extend it.
	 */
	static void onActionbarAt(String raw, long now) {
		if (!Config.ragnarockEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw);
		if (plain.isEmpty()) return;
		if (CASTING_ACTIONBAR.matcher(plain).find()) {
			synchronized (RagnarockHud.class) {
				lastCastingMs = now;
				castingNumber = parseCastingNumber(plain);
				if (now >= cooldownEndMs) {
					cooldownEndMs = now + cooldownMs();
				}
				// Only the "CASTING IN 1s" action bar arms the default wolf howl mute
				// (for the next ~4 seconds) when the option is enabled.
				if (Config.ragnarockMuteDefaultHowl && CASTING_ONE_SECOND.matcher(plain).find()) {
					muteHowlUntilMs = now + MUTE_HOWL_WINDOW_MS;
				}
			}
		}
	}

	/**
	 * Remaining casting time in seconds, counted from the last
	 * {@code CASTING IN Ns} action bar message using the client clock. Each
	 * action bar update re-anchors the count so lag doesn't desync it.
	 */
	static double castingRemainingAt(long now) {
		long seen = lastCastingMs;
		int number = castingNumber;
		if (seen <= 0L || number <= 0) return 0.0;
		if (now <= seen) return number;
		double elapsed = (now - seen) / 1000.0;
		return Math.max(0.0, number - elapsed);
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
			lastCastingMs = 0L;
			castingNumber = 0;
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
		if (!isWolfHowl(sound, soundEvent)) return;
		triggerCastAt(System.currentTimeMillis());
	}

	/**
	 * Triggered by the wolf howl after the casting action bar was seen. Starts
	 * the buff, cast text and local sound. The cooldown was already started by
	 * the action bar, so it is not reset or extended here.
	 */
	static boolean triggerCastAt(long now) {
		if (!Config.ragnarockEnabled) return false;
		synchronized (RagnarockHud.class) {
			long seen = lastCastingMs;
			if (seen <= 0L || now - seen > CASTING_WINDOW_MS) return false;
			// Consume the casting state so extra wolf sounds don't retrigger it.
			lastCastingMs = 0L;
			castingNumber = 0;
			cast(now);
			return true;
		}
	}

	private static void cast(long now) {
		long textMs = Math.round(Config.ragnarockTextSeconds * 1000.0);
		castTextEndMs = now + Math.max(0L, textMs);
		buffEndMs = now + BUFF_MS;
		// Safety fallback if a wolf howl was somehow accepted without an action bar.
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
			lastCastingMs = 0L;
			castingNumber = 0;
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

	static boolean isWolfSoundId(String id) {
		if (id == null || id.isEmpty()) return false;
		String s = id.toLowerCase(Locale.ROOT);
		return s.contains("wolf") || s.contains("howl") || s.contains("ragna");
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
		if (!preview && lastCastingMs > 0L && now - lastCastingMs <= CASTING_WINDOW_MS && castingNumber > 0) {
			castingLine = I18n.ragCasting(castingRemainingAt(now));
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
