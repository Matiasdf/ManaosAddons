package com.cointoss;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.metadata.IIOMetadata;
import javax.imageio.stream.ImageInputStream;

import org.joml.Matrix4f;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

/**
 * Renders the bundled {@code gatopapa.gif} animation in front of the player
 * while they hold the SkyBlock item "Re-heated Gummy Polar Bear".
 */
public final class GummyPolarBear {
	private static final String GIF_RESOURCE = "/assets/cointoss/textures/gui/gatopapa.gif";
	private static final String DISPLAY_NAME = "Re-heated Gummy Polar Bear";
	private static final String SKULL_ID = "skyblock_REHEATED_GUMMY_POLAR_BEAR";
	private static final String MATCH_ID = "REHEATED_GUMMY_POLAR_BEAR";
	private static final String DISPLAY_NAME_LOWER = DISPLAY_NAME.toLowerCase(Locale.ROOT);
	private static final String SKULL_ID_LOWER = SKULL_ID.toLowerCase(Locale.ROOT);
	private static final String MATCH_ID_LOWER = MATCH_ID.toLowerCase(Locale.ROOT);
	private static final Pattern COLOR_CODE = Pattern.compile("(?i)(?:\\u00A7|&)[0-9a-fk-orx]");
	private static final float DISPLAY_HEIGHT = 2.4f;
	private static final float FORWARD_DISTANCE = 1.0f;
	private static final int FULL_BRIGHT = 0x00F000F0;
	// Upload a couple of frame textures per client tick so the first appearance
	// never stalls a frame with all 69 texture uploads at once.
	private static final int FRAMES_PER_TICK = 2;

	private static final class GifData {
		volatile int width;
		volatile int height;
		volatile int[][] framePixels;
		volatile int[] frameDelaysMs;
		volatile int totalAnimMs = 1;
		volatile int frameCount;
		List<Identifier> frameTextures;
		List<RenderType> frameRenderTypes;
		int uploadNext;
		boolean uploadComplete;
	}

	private static final GifData GIF = new GifData();
	private static boolean decodeAttempted;
	private static volatile boolean decodeFinished;
	private static boolean preloadStarted;
	private static ItemStack cachedMainStack;
	private static Item cachedMainItem;
	private static boolean cachedMainMatch;
	private static ItemStack cachedOffStack;
	private static Item cachedOffItem;
	private static boolean cachedOffMatch;
	private static long animStartMs = -1L;

	private GummyPolarBear() {}

	public static void register() {
		startPreload();
		ClientTickEvents.END_CLIENT_TICK.register(GummyPolarBear::tickPreload);
		LevelRenderEvents.COLLECT_SUBMITS.register(GummyPolarBear::collectSubmits);
	}

	private static synchronized void startPreload() {
		if (preloadStarted) return;
		preloadStarted = true;
		Thread thread = new Thread(() -> {
			try {
				ensureGif();
			} catch (Throwable ignored) {
				decodeFinished = true;
			}
		}, "ManaosAddons-GummyPreload");
		thread.setDaemon(true);
		thread.setPriority(Thread.MIN_PRIORITY);
		thread.start();
	}

	private static void tickPreload(Minecraft client) {
		try {
			if (client == null || !decodeFinished) return;
			GifData gif = GIF;
			int[][] pixels = gif.framePixels;
			if (pixels == null || pixels.length == 0 || gif.uploadComplete) return;
			if (gif.frameTextures == null) {
				gif.frameTextures = new ArrayList<>(pixels.length);
				gif.frameRenderTypes = new ArrayList<>(pixels.length);
				for (int k = 0; k < pixels.length; k++) {
					gif.frameTextures.add(null);
					gif.frameRenderTypes.add(null);
				}
			}
			TextureManager tm = client.getTextureManager();
			if (tm == null) return;
			for (int n = 0; n < FRAMES_PER_TICK && gif.uploadNext < pixels.length; n++) {
				uploadFrame(tm, gif, gif.uploadNext++);
			}
			if (gif.uploadNext >= pixels.length) {
				gif.uploadComplete = true;
			}
		} catch (Throwable ignored) {
		}
	}

	private static void collectSubmits(LevelRenderContext context) {
		try {
			if (context == null) return;
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.level == null || client.player == null) {
				animStartMs = -1L;
				return;
			}
			LocalPlayer player = client.player;
			if (!isHoldingGummyPolarBear(player)) {
				animStartMs = -1L;
				return;
			}
			if (!ensureTextures()) return;
			GifData gif = GIF;
			if (gif.frameTextures == null || gif.frameTextures.isEmpty()) return;

			CameraRenderState camera = context.levelState().cameraRenderState;
			if (camera == null || camera.pos == null) return;
			int frame = frameIndexAt(gif, animTimeMs());
			if (frame < 0 || frame >= gif.frameTextures.size()) return;
			RenderType renderType = gif.frameRenderTypes != null && frame < gif.frameRenderTypes.size()
					? gif.frameRenderTypes.get(frame) : null;
			if (renderType == null) return;

			float partialTick = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 playerPos = player.getPosition(partialTick);
			float yawRad = (float) Math.toRadians(player.getYRot(partialTick));
			double fx = -Math.sin(yawRad);
			double fz = Math.cos(yawRad);
			Vec3 center = new Vec3(
					playerPos.x + fx * FORWARD_DISTANCE,
					playerPos.y,
					playerPos.z + fz * FORWARD_DISTANCE);

			double dx = camera.pos.x - center.x;
			double dz = camera.pos.z - center.z;
			float theta = (dx * dx + dz * dz) < 1.0E-8 ? (float) Math.PI : (float) Math.atan2(dx, dz);
			float height = DISPLAY_HEIGHT;
			float width = gif.height > 0 ? height * (gif.width / (float) gif.height) : height;

			PoseStack poseStack = context.poseStack();
			SubmitNodeCollector collector = context.submitNodeCollector();
			poseStack.pushPose();
			try {
				poseStack.translate(center.x - camera.pos.x, center.y - camera.pos.y, center.z - camera.pos.z);
				// Matrix overload exists in both Minecraft 26.2 and 26.3
				// (26.3 removed the Quaternionf overload of mulPose).
				poseStack.mulPose(new Matrix4f().rotationY(theta));
				collector.submitCustomGeometry(poseStack, renderType, (pose, consumer) -> {
					float hw = width * 0.5f;
					// Front face (normal +Z), texture upright (v=0 at the top).
					vertex(consumer, pose, -hw, 0f, 0f, 0f, 1f, 0f, 0f, 1f);
					vertex(consumer, pose, hw, 0f, 0f, 1f, 1f, 0f, 0f, 1f);
					vertex(consumer, pose, hw, height, 0f, 1f, 0f, 0f, 0f, 1f);
					vertex(consumer, pose, -hw, height, 0f, 0f, 0f, 0f, 0f, 1f);
					// Back face (normal -Z), so the sprite is never culled.
					vertex(consumer, pose, -hw, 0f, 0f, 0f, 1f, 0f, 0f, -1f);
					vertex(consumer, pose, -hw, height, 0f, 0f, 0f, 0f, 0f, -1f);
					vertex(consumer, pose, hw, height, 0f, 1f, 0f, 0f, 0f, -1f);
					vertex(consumer, pose, hw, 0f, 0f, 1f, 1f, 0f, 0f, -1f);
				});
			} finally {
				poseStack.popPose();
			}
		} catch (Throwable ignored) {
			// Never crash the game because of a cosmetic world render.
		}
	}

	private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer consumer,
			PoseStack.Pose pose, float x, float y, float z, float u, float v,
			float nx, float ny, float nz) {
		consumer.addVertex(pose, x, y, z)
				.setColor(255, 255, 255, 255)
				.setUv(u, v)
				.setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(FULL_BRIGHT)
				.setNormal(pose, nx, ny, nz);
	}

	private static long animTimeMs() {
		long now = System.currentTimeMillis();
		if (animStartMs < 0L) animStartMs = now;
		return now - animStartMs;
	}

	private static boolean isHoldingGummyPolarBear(LocalPlayer player) {
		if (player == null) return false;
		ItemStack main = player.getMainHandItem();
		if (main == cachedMainStack && main.getItem() == cachedMainItem) {
			if (!main.isEmpty() && cachedMainMatch) return true;
		} else {
			cachedMainStack = main;
			cachedMainItem = main.getItem();
			cachedMainMatch = isGummyPolarBear(main);
			if (cachedMainMatch) return true;
		}
		ItemStack off = player.getOffhandItem();
		if (off == cachedOffStack && off.getItem() == cachedOffItem) {
			return !off.isEmpty() && cachedOffMatch;
		}
		cachedOffStack = off;
		cachedOffItem = off.getItem();
		cachedOffMatch = isGummyPolarBear(off);
		return cachedOffMatch;
	}

	/** True when {@code stack} is the Re-heated Gummy Polar Bear skull. */
	public static boolean isGummyPolarBear(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		Component hover = stack.getHoverName();
		if (hover != null && isGummyPolarBearName(hover.getString())) return true;
		if (!stack.is(Items.PLAYER_HEAD)) return false;
		try {
			CustomData data = stack.get(DataComponents.CUSTOM_DATA);
			if (data != null && !data.isEmpty()) {
				CompoundTag tag = data.copyTag();
				if (containsGummyId(tag == null ? null : tag.toString())) return true;
			}
			ResolvableProfile profile = stack.get(DataComponents.PROFILE);
			if (profile != null && profile.name().isPresent()
					&& containsGummyId(profile.name().get())) {
				return true;
			}
			if (containsGummyId(String.valueOf(stack.getComponentsPatch()))) return true;
		} catch (Throwable ignored) {
		}
		return false;
	}

	static boolean isGummyPolarBearName(String rawName) {
		if (rawName == null) return false;
		String plain = COLOR_CODE.matcher(rawName).replaceAll("").trim();
		if (plain.equalsIgnoreCase(DISPLAY_NAME)) return true;
		return containsGummyId(plain);
	}

	private static boolean containsGummyId(String text) {
		if (text == null || text.isEmpty()) return false;
		String lower = text.toLowerCase(Locale.ROOT);
		return lower.contains(SKULL_ID_LOWER)
				|| lower.contains(MATCH_ID_LOWER)
				|| lower.contains(DISPLAY_NAME_LOWER);
	}

	// ---------- GIF decoding / textures ----------

	private static boolean ensureTextures() {
		GifData gif = GIF;
		return decodeFinished && gif.uploadComplete
				&& gif.frameTextures != null && !gif.frameTextures.isEmpty();
	}

	private static synchronized boolean ensureGif() {
		if (decodeAttempted) return GIF.framePixels != null && GIF.framePixels.length > 0;
		decodeAttempted = true;
		try {
			try (InputStream in = GummyPolarBear.class.getResourceAsStream(GIF_RESOURCE)) {
				if (in == null) return false;
				decodeGif(in.readAllBytes(), GIF);
			}
			return GIF.framePixels != null && GIF.framePixels.length > 0;
		} catch (Throwable ignored) {
			GIF.framePixels = null;
			return false;
		} finally {
			decodeFinished = true;
		}
	}

	private static void uploadFrame(TextureManager tm, GifData gif, int i) {
		NativeImage image = null;
		try {
			int[] px = gif.framePixels[i];
			if (px == null) return;
			image = new NativeImage(NativeImage.Format.RGBA, gif.width, gif.height, false);
			ByteBuffer buf = image.getPixelBytes();
			buf.order(ByteOrder.LITTLE_ENDIAN);
			int count = Math.min(px.length, gif.width * gif.height);
			for (int k = 0; k < count; k++) {
				int p = px[k];
				int abgr = (p & 0xFF000000) | ((p & 0xFF) << 16) | (p & 0xFF00) | ((p >>> 16) & 0xFF);
				buf.putInt(k * 4, abgr);
			}
			Identifier id = Identifier.fromNamespaceAndPath(CoinTossClient.MOD_ID, "gummy/gatopapa_" + i);
			String frameName = "cointoss_gatopapa_" + i;
			tm.register(id, new DynamicTexture(() -> frameName, image));
			image = null;
			gif.frameTextures.set(i, id);
			gif.frameRenderTypes.set(i, RenderTypes.entityTranslucent(id));
			gif.framePixels[i] = null;
		} catch (Throwable ignored) {
			if (image != null) {
				try {
					image.close();
				} catch (Throwable ignored2) {
				}
			}
		}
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

	private static void decodeGif(byte[] bytes, GifData data) throws Exception {
		ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
		try (ImageInputStream iis = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
			reader.setInput(iis, false, false);
			int count = reader.getNumImages(true);
			if (count <= 0) return;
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
			data.frameDelaysMs = delays;
			data.totalAnimMs = Math.max(1, total);
			data.frameCount = count;
			// Volatile write last: publishes the decoded frame data to the client thread.
			data.framePixels = frames;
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

	// ---------- Offline test helpers ----------

	static int decodedWidthForTests() {
		ensureGif();
		return GIF.width;
	}

	static int decodedHeightForTests() {
		ensureGif();
		return GIF.height;
	}

	static int decodedFrameCountForTests() {
		ensureGif();
		return GIF.framePixels == null ? 0 : GIF.frameCount;
	}
}
