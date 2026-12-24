package com.cointoss;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.IntBuffer;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineEvent;

import org.lwjgl.BufferUtils;
import org.lwjgl.stb.STBVorbis;
import org.lwjgl.stb.STBVorbisInfo;
import org.lwjgl.system.MemoryStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;

/**
 * Local audio output that does NOT go through Minecraft's SoundEngine categories.
 * That means the mod sliders are independent from the Minecraft master/UI sliders.
 * Sounds are decoded once from the resource pack and played via Java Sound clips.
 */
public final class DirectAudio {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final Map<Identifier, Pcm> CACHE = new ConcurrentHashMap<>();
	private static boolean warned = false;
	private static final java.util.concurrent.ExecutorService AUDIO_EXECUTOR =
			java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
				Thread t = new Thread(r, "ManaosAddons-Audio");
				t.setDaemon(true);
				return t;
			});

	private DirectAudio() {}

	private record Pcm(byte[] bytes, int sampleRate, int channels) {}

	/** Play locally with an explicit 0..1 volume (already scaled by the mod slider). */
	public static void play(SoundEvent event, float pitch, float volume) {
		if (event == null || volume <= 0f) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;

		try {
			Identifier file = resolvePath(event, mc);
			if (file == null) return;
			playFile(file, pitch, volume);
		} catch (Exception e) {
			warnOnce(e);
		}
	}

	/** Plays an exact .ogg resource from any resource pack (vanilla or mod), with explicit volume. */
	public static void playFile(Identifier file, float pitch, float volume) {
		if (file == null || volume <= 0f) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null) return;
		// Decoding and Java Sound clip handling can block; keep it off the render/client thread.
		AUDIO_EXECUTOR.execute(() -> {
			try {
				playFileSync(file, pitch, volume);
			} catch (Throwable t) {
				warnOnce(t instanceof Exception e ? e : new RuntimeException(t));
			}
		});
	}

	private static void playFileSync(Identifier file, float pitch, float volume) throws Exception {
		Pcm pcm = CACHE.computeIfAbsent(file, DirectAudio::loadPcm);
		if (pcm == null || pcm.bytes.length == 0) return;

		float safePitch = Math.max(0.25f, Math.min(4.0f, pitch <= 0f ? 1.0f : pitch));
		AudioFormat format = new AudioFormat(
				pcm.sampleRate() * safePitch, 16, pcm.channels(), true, false);

		Clip clip = AudioSystem.getClip();
		clip.addLineListener(e -> {
			if (e.getType() == LineEvent.Type.STOP) clip.close();
		});
		try (AudioInputStream stream = new AudioInputStream(
				new ByteArrayInputStream(pcm.bytes()), format, pcm.bytes.length / format.getFrameSize())) {
			clip.open(stream);
		}

		if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
			FloatControl gain = (FloatControl) clip.getControl(FloatControl.Type.MASTER_GAIN);
			float v = Math.max(0.0001f, Math.min(1f, volume));
			gain.setValue(20f * (float) Math.log10(v));
		}
		clip.start();
	}

	private static void warnOnce(Exception e) {
		if (!warned) {
			warned = true;
			LOGGER.warn("Could not play mod audio independently", e);
		}
	}

	/** Resolve a SoundEvent to its real .ogg resource (supports vanilla variants and mod sounds). */
	private static Identifier resolvePath(SoundEvent event, Minecraft mc) {
		Identifier location = event.location();
		SoundManager manager = mc.getSoundManager();
		if (manager != null) {
			WeighedSoundEvents weighed = manager.getSoundEvent(location);
			if (weighed != null) {
				Sound sound = weighed.getSound(RandomSource.create());
				if (sound != null && sound.getPath() != null) return sound.getPath();
			}
		}
		// Fallback works for the custom "ohyes" sound even before sounds.json is queried.
		return Identifier.fromNamespaceAndPath(
				location.getNamespace(), "sounds/" + location.getPath() + ".ogg");
	}

	private static Pcm loadPcm(Identifier file) {
		try (InputStream in = openResource(file); MemoryStack stack = MemoryStack.stackPush()) {
			byte[] ogg = in.readAllBytes();
			ByteBuffer direct = BufferUtils.createByteBuffer(ogg.length);
			direct.put(ogg);
			direct.flip();

			IntBuffer error = BufferUtils.createIntBuffer(1);
			long decoder = STBVorbis.stb_vorbis_open_memory(direct, error, null);
			if (decoder == 0L) {
				throw new IOException("STB could not open " + file + " (error " + error.get(0) + ")");
			}
			try {
				STBVorbisInfo info = STBVorbisInfo.malloc(stack);
				STBVorbis.stb_vorbis_get_info(decoder, info);
				int channels = Math.max(1, info.channels());
				int sampleRate = info.sample_rate();

				short[] chunk = new short[4096 * channels];
				ByteBuffer little = ByteBuffer.allocate(chunk.length * 2).order(ByteOrder.LITTLE_ENDIAN);
				ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(1024, ogg.length * 3));
				while (true) {
					int got = STBVorbis.stb_vorbis_get_samples_short_interleaved(decoder, channels, chunk);
					if (got <= 0) break;
					little.clear();
					int count = got * channels;
					for (int i = 0; i < count; i++) {
						little.putShort(chunk[i]);
					}
					out.write(little.array(), 0, little.position());
				}
				return new Pcm(out.toByteArray(), sampleRate, channels);
			} finally {
				STBVorbis.stb_vorbis_close(decoder);
			}
		} catch (Exception e) {
			LOGGER.warn("Could not decode sound {}", file, e);
			throw new RuntimeException(e);
		}
	}

	private static InputStream openResource(Identifier file) throws IOException {
		Resource resource = Minecraft.getInstance().getResourceManager()
				.getResource(file)
				.orElseThrow(() -> new IOException("Missing sound: " + file));
		return resource.open();
	}
}
