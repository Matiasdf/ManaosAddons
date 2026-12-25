package com.cointoss;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Casino / slot machine style sound effects, built from vanilla sounds only.
 * They are played locally, so no packet is ever sent to the server.
 */
public final class Sfx {
	private static final float[] WIN_NOTES = {
			0.70f, 0.84f, 1.00f, 1.12f, 1.26f, 1.40f, 1.60f, 1.80f, 2.00f, 2.20f,
			1.60f, 1.80f, 2.00f, 2.20f, 2.40f
	};
	private static final float[] WIN_TIMES = {
			0.00f, 0.06f, 0.12f, 0.18f, 0.24f, 0.30f, 0.36f, 0.42f, 0.50f, 0.58f,
			0.72f, 0.78f, 0.84f, 0.92f, 1.00f
	};
	// Extra-dopaminic, longer jingle for DYE wins only
	private static final float[] DYE_WIN_NOTES = {
			0.74f, 0.88f, 1.00f, 1.18f, 1.32f, 1.50f, 1.68f, 1.88f, 2.00f, 2.24f,
			1.50f, 1.68f, 1.88f, 2.00f, 2.24f, 2.50f, 2.24f, 2.50f, 2.80f, 3.00f
	};
	private static final float[] DYE_WIN_TIMES = {
			0.00f, 0.05f, 0.10f, 0.16f, 0.22f, 0.28f, 0.34f, 0.40f, 0.48f, 0.56f,
			0.72f, 0.80f, 0.88f, 0.96f, 1.06f, 1.18f, 1.32f, 1.46f, 1.62f, 1.80f
	};
	private static final SoundEvent OHYES = SoundEvent.createVariableRangeEvent(
			Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "ohyes"));
	private static final SoundEvent FEMME_SPAWN = SoundEvent.createVariableRangeEvent(
			Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "femmeaudio"));

	private static int winNoteIndex = -1;
	private static boolean winJingleActive = false;
	private static boolean dyeWinJingle = false;
	private static boolean dyeOhYesPlayed = false;

	private Sfx() {
	}

	private static void play(SoundEvent sound, float pitch, float volume) {
		try {
			if (Minecraft.getInstance() == null || !Config.soundsEnabled) {
				return;
			}

			// Fully local output: the coin slider does not follow Minecraft's master/UI sliders.
			float modVolume = Math.max(0, Math.min(100, Config.coinVolumePercent)) / 100f;
			float vol = Math.max(0f, Math.min(1f, volume)) * modVolume;
			if (vol <= 0f) return;
			DirectAudio.play(sound, pitch, vol);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic audio.
		}
	}

	/** Lever "clack" when the coin starts spinning. */
	public static void start() {
		winJingleActive = false;
		dyeWinJingle = false;
		dyeOhYesPlayed = false;
		winNoteIndex = -1;
		play(SoundEvents.UI_BUTTON_CLICK.value(), 0.80f, 0.30f);
	}

	/** Slot machine tick while the coin spins. */
	public static void tick(float pitch) {
		play(SoundEvents.NOTE_BLOCK_HAT.value(), pitch, 0.30f);
	}

	/** The coin hits the table. */
	public static void clink() {
		play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.45f, 0.35f);
	}

	/**
	 * Local boop sound for the Boop notifier. Uses its own volume slider
	 * ({@link Config#boopVolumePercent}), independent from the coin volume.
	 */
	public static void boop() {
		try {
			if (Minecraft.getInstance() == null || !Config.boopEnabled) {
				return;
			}
			float volume = Math.max(0, Math.min(100, Config.boopVolumePercent)) / 100f;
			if (volume <= 0f) {
				return;
			}
			DirectAudio.play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.8f, volume);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic audio.
		}
	}

	/** Plays the configured Ragnarock cast sound using its own volume slider. */
	public static void ragnarock() {
		playRagnarockSound(Config.ragnarockSound, Config.ragnarockVolumePercent);
	}

	/** Plays a Ragnarock sound locally (used by the cast and the menu play button). */
	public static void playRagnarockSound(String soundKey, int volumePercent) {
		try {
			if (Minecraft.getInstance() == null) return;
			float volume = Math.max(0, Math.min(100, volumePercent)) / 100f;
			if (volume <= 0f) return;
			RagnarockSound sound = RagnarockSound.byKey(soundKey);
			DirectAudio.playFile(sound.file(), 1.0f, volume);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic audio.
		}
	}

	/** Plays the Femme Soule spawn audio locally using its own volume slider. */
	public static void femmeSpawn() {
		playFemmeSpawn(Config.femmeVolumePercent);
	}

	/** Plays the Femme Soule spawn audio locally with an explicit 0..100 volume (also used by the menu Play button). */
	public static void playFemmeSpawn(int volumePercent) {
		try {
			if (Minecraft.getInstance() == null) return;
			float volume = Math.max(0, Math.min(100, volumePercent)) / 100f;
			if (volume <= 0f) return;
			DirectAudio.play(FEMME_SPAWN, 1.0f, volume);
		} catch (Throwable ignored) {
			// Never crash the game because of cosmetic audio.
		}
	}

	/** Creeper-style explosion sound played once for each exploding Femme Soule character. */
	public static void femmeExplosion() {
		play(SoundEvents.GENERIC_EXPLODE.value(), 0.95f, 0.85f);
	}

	/** Result jingle. */
	public static void land(boolean win) {
		land(win, false);
	}

	/** Result jingle. */
	public static void land(boolean win, boolean dyeMode) {
		clink();

		if (win) {
			// Casino jackpot (Minecraft sounds only) - sequenced in tickWin()
			winJingleActive = true;
			dyeWinJingle = dyeMode;
			winNoteIndex = -1;
			// Initial hit
			play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.80f, 0.45f);
			play(SoundEvents.NOTE_BLOCK_BELL.value(), 0.90f, 0.35f);
			// Firework celebration (client-side only)
			play(SoundEvents.FIREWORK_ROCKET_LAUNCH, dyeWinJingle ? 1.20f : 1.10f, dyeWinJingle ? 0.85f : 0.70f);
			play(SoundEvents.FIREWORK_ROCKET_BLAST, dyeWinJingle ? 1.15f : 1.00f, dyeWinJingle ? 0.95f : 0.80f);
			play(SoundEvents.FIREWORK_ROCKET_TWINKLE, dyeWinJingle ? 1.35f : 1.20f, dyeWinJingle ? 0.85f : 0.70f);
			if (dyeWinJingle) {
				play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.40f, 0.75f);
				play(SoundEvents.PLAYER_LEVELUP, 0.95f, 0.25f);
			}
		} else {
			winJingleActive = false;
			dyeWinJingle = false;
			winNoteIndex = -1;
			play(SoundEvents.VILLAGER_NO, 0.85f, 0.55f);
			play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.55f, 0.50f);
			// Creeper-like explosion (client-side only)
			play(SoundEvents.CREEPER_PRIMED, 1.05f, 0.60f);
			play(SoundEvents.GENERIC_EXPLODE.value(), 0.90f, 0.90f);
		}
	}

	/**
	 * Called every frame while spinning. Plays the custom "ohyes" 1s before the coin lands,
	 * ONLY for a DYE win. (No-op for normal wins / losses.)
	 */
	public static void tickDyeWinPreLand(float time, float spinSeconds, boolean win, boolean dyeMode) {
		try {
			if (!win || !dyeMode || dyeOhYesPlayed) return;
			if (time >= spinSeconds - 1.0f) {
				dyeOhYesPlayed = true;
				play(OHYES, 1.0f, 1.0f);
			}
		} catch (Throwable ignored) {}
	}

	/** Call every frame while landed; plays a casino-style rising jingle. */
	public static void tickWin(float timeSinceLand) {
		tickWin(timeSinceLand, false);
	}

	/** Call every frame while landed; plays a casino-style rising jingle. */
	public static void tickWin(float timeSinceLand, boolean dyeMode) {
		try {
			if (!winJingleActive) return;
			// Use the mode locked in at land() so it stays consistent.
			boolean dye = dyeWinJingle;
			float[] notes = dye ? DYE_WIN_NOTES : WIN_NOTES;
			float[] times = dye ? DYE_WIN_TIMES : WIN_TIMES;
			while (winNoteIndex + 1 < times.length && timeSinceLand >= times[winNoteIndex + 1]) {
				winNoteIndex++;
				float pitch = notes[winNoteIndex];
				// Layered casino notes for richness
				play(SoundEvents.NOTE_BLOCK_PLING.value(), pitch, dye ? 0.46f : 0.42f);
				play(SoundEvents.NOTE_BLOCK_CHIME.value(), pitch, dye ? 0.34f : 0.28f);
				if (winNoteIndex % 2 == 0) {
					play(SoundEvents.NOTE_BLOCK_BELL.value(), Math.min(2.0f, pitch * 0.85f), dye ? 0.26f : 0.20f);
				}
				if (winNoteIndex >= 6) {
					play(SoundEvents.NOTE_BLOCK_BIT.value(), Math.min(2.0f, pitch * 0.5f), dye ? 0.22f : 0.18f);
				}
				if (dye && (winNoteIndex == 8 || winNoteIndex == 14)) {
					play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.30f + (winNoteIndex * 0.01f), 0.55f);
					play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.60f + (winNoteIndex * 0.02f), 0.55f);
				}
				if (winNoteIndex == times.length - 1) {
					// Final jackpot sparkle
					play(SoundEvents.PLAYER_LEVELUP, dye ? 1.25f : 1.10f, dye ? 0.45f : 0.35f);
					play(SoundEvents.AMETHYST_BLOCK_CHIME, dye ? 2.0f : 1.80f, dye ? 0.95f : 0.80f);
					play(SoundEvents.FIREWORK_ROCKET_TWINKLE, dye ? 1.60f : 1.40f, dye ? 0.80f : 0.60f);
					if (dye) {
						play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1.10f, 0.85f);
						play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.55f);
						play(SoundEvents.NOTE_BLOCK_CHIME.value(), 2.0f, 0.35f);
					}
				}
			}
		} catch (Throwable ignored) {}
	}
}