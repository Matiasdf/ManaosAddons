package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User-created waypoint categories and waypoints, plus their runtime logic:
 * world rendering with Minecraft gizmos, area entry actions (party chat and/or
 * on-screen note with a per-waypoint cooldown) and the screen note.
 *
 * <p>Everything here is purely client-side. The only server-bound action is the
 * optional {@code /pc} message when a waypoint with "send party" enabled is
 * entered, protected by both a per-waypoint cooldown (minimum 5 s) and a global
 * minimum interval between sends (3 s). No packets are sent for anything else.
 */
public final class Waypoints {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final String HEADER = "# ManaosAddons waypoints v2";
	private static final String CATEGORY_PREFIX = "category=";
	private static final String WAYPOINT_PREFIX = "waypoint=";

	public static final double MIN_SIZE = 0.5;
	public static final double MAX_SIZE = 500.0;
	public static final double SIZE_STEP = 0.5;
	public static final double MIN_PILLAR_HEIGHT = 1.0;
	public static final double MAX_PILLAR_HEIGHT = 100.0;
	public static final int MIN_COOLDOWN_SECONDS = 5;
	public static final int MAX_COOLDOWN_SECONDS = 300;
	/** Hard global safety net: at most one waypoint /pc message every 3 seconds. */
	public static final long MIN_PARTY_SEND_INTERVAL_MS = 3000L;
	public static final float MIN_HUD_SCALE = 0.5f;
	public static final float MAX_HUD_SCALE = 4.0f;
	public static final double VERTICAL_TOLERANCE = 3.0;
	private static final double RENDER_DISTANCE_SQR = 2048.0 * 2048.0;
	private static final int MAX_PARTY_MESSAGE_LENGTH = 180;

	private static final List<Category> CATEGORIES = new ArrayList<>();
	private static final List<Waypoint> LIST = new ArrayList<>();
	private static Path file;
	private static int nextCategoryId = 1;
	private static int nextWaypointId = 1;
	private static volatile List<Note> activeNotes = List.of();
	private static long lastPartySendMs = 0L;
	private static Object lastLevel = null;

	public static final class Category {
		public int id;
		public String name;
		public boolean enabled = true;

		public String displayName() {
			return name == null || name.isBlank() ? I18n.wpDefaultCategoryName() + " " + id : name.trim();
		}
	}

	public static final class Waypoint {
		public int id;
		public int categoryId;
		public String name;
		public double x;
		public double y;
		public double z;
		public boolean enabled = true;
		/** Area radius in blocks, in 0.5 increments (max 500). */
		public double size = 1.0;
		public boolean showName = true;
		public boolean showCircle = true;
		public boolean showBorders = true;
		public boolean showPillar = true;
		public double pillarHeight = 6.0;
		/** HSV color (hue degrees 0..360, saturation 0..1, brightness 0..1). */
		public float hue = 270f;
		public float saturation = 0.58f;
		public float brightness = 1.0f;
		/** Opacity 0..1. */
		public float opacity = 0.65f;
		public boolean sendParty = false;
		public boolean noteEnabled = true;
		public int cooldownSeconds = 5;
		public String partyMessage = "";
		public String hudMessage = "";
		/** On-screen note position (0..1 fractions of the screen) and scale. */
		public float hudX = 0.5f;
		public float hudY = 0.18f;
		public float hudScale = 1.0f;

		// Runtime only (never persisted)
		transient boolean wasInside;
		transient long lastTriggerMs;

		public String displayName() {
			return name == null || name.isBlank() ? "Waypoint " + id : name.trim();
		}

		/** RGB color (0xRRGGBB) computed from the HSV fields. */
		public int rgb() {
			return hsvToRgb(hue, saturation, brightness);
		}

		public void setFromRgb(int rgb) {
			float[] hsv = rgbToHsv(rgb);
			hue = hsv[0];
			saturation = hsv[1];
			brightness = hsv[2];
		}

		public void setFromHex(String hex) {
			Integer rgb = parseHexColor(hex);
			if (rgb != null) setFromRgb(rgb);
		}
	}

	/** Immutable note shown on the HUD while the player is inside a waypoint area. */
	public record Note(String message, int color, float x, float y, float scale) {}

	private Waypoints() {}

	// ---------- Initialization / persistence ----------

	public static synchronized void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("waypoints.txt");
			if (Files.exists(file)) {
				load();
			} else {
				save();
			}
		} catch (Throwable e) {
			LOGGER.warn("Could not load waypoints, using defaults", e);
		}
	}

	public static synchronized void load() {
		CATEGORIES.clear();
		LIST.clear();
		nextCategoryId = 1;
		nextWaypointId = 1;
		lastLevel = null;
		activeNotes = List.of();
		lastPartySendMs = 0L;
		if (file == null || !Files.exists(file)) return;
		boolean migrated = false;
		try {
			for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String line = raw == null ? "" : raw.trim();
				if (line.isEmpty() || line.startsWith("#")) continue;
				if (line.startsWith(CATEGORY_PREFIX)) {
					Category cat = decodeCategory(line.substring(CATEGORY_PREFIX.length()));
					if (cat != null && categoryById(cat.id) == null) {
						CATEGORIES.add(cat);
						if (cat.id >= nextCategoryId) nextCategoryId = cat.id + 1;
					}
				} else if (line.startsWith(WAYPOINT_PREFIX)) {
					String payload = line.substring(WAYPOINT_PREFIX.length());
					List<String> parts = splitEscaped(payload);
					if (parts.size() >= 22) {
						Waypoint w = decodeWaypoint(parts);
						if (w != null && byId(w.id) == null) addLoadedWaypoint(w);
					} else if (parts.size() >= 17) {
						Waypoint legacy = decodeLegacy(parts);
						if (legacy != null && byId(legacy.id) == null) {
							addLoadedWaypoint(legacy);
							migrated = true;
						}
					}
				}
			}
			// Orphan waypoints (missing/corrupt category) go to a fallback category.
			Category fallback = null;
			for (Waypoint w : LIST) {
				if (categoryById(w.categoryId) != null) continue;
				if (fallback == null) {
					fallback = new Category();
					fallback.id = nextCategoryId++;
					fallback.name = nextDefaultCategoryName();
					fallback.enabled = true;
					CATEGORIES.add(fallback);
				}
				w.categoryId = fallback.id;
				migrated = true;
			}
			if (migrated) save();
		} catch (IOException e) {
			LOGGER.warn("Could not read waypoints", e);
		}
	}

	private static void addLoadedWaypoint(Waypoint w) {
		LIST.add(w);
		if (w.id >= nextWaypointId) nextWaypointId = w.id + 1;
	}

	public static synchronized void save() {
		if (file == null) return;
		try {
			Path parent = file.getParent();
			if (parent != null && !Files.exists(parent)) Files.createDirectories(parent);
			StringBuilder sb = new StringBuilder(HEADER).append('\n');
			for (Category c : CATEGORIES) {
				sb.append(CATEGORY_PREFIX).append(encodeCategory(c)).append('\n');
			}
			for (Waypoint w : LIST) {
				sb.append(WAYPOINT_PREFIX).append(encodeWaypoint(w)).append('\n');
			}
			Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Could not save waypoints", e);
		}
	}

	// ---------- Category API ----------

	public static synchronized Category createCategory(String name) {
		Category c = new Category();
		c.id = nextCategoryId++;
		c.name = (name == null || name.isBlank()) ? nextDefaultCategoryName() : name.trim();
		c.enabled = true;
		CATEGORIES.add(c);
		save();
		return c;
	}

	public static synchronized void removeCategory(int id) {
		boolean removed = CATEGORIES.removeIf(c -> c.id == id);
		if (removed) {
			LIST.removeIf(w -> w.categoryId == id);
			save();
		}
	}

	public static synchronized Category categoryById(int id) {
		for (Category c : CATEGORIES) {
			if (c.id == id) return c;
		}
		return null;
	}

	public static synchronized List<Category> categories() {
		return List.copyOf(CATEGORIES);
	}

	public static synchronized String nextDefaultCategoryName() {
		int n = CATEGORIES.size() + 1;
		while (true) {
			String candidate = I18n.wpDefaultCategoryName() + " " + n;
			boolean taken = false;
			for (Category c : CATEGORIES) {
				if (candidate.equalsIgnoreCase(c.displayName())) {
					taken = true;
					break;
				}
			}
			if (!taken) return candidate;
			n++;
		}
	}

	public static synchronized boolean isCategoryEnabled(int categoryId) {
		Category c = categoryById(categoryId);
		return c != null && c.enabled;
	}

	public static synchronized void setCategoryEnabled(Category c, boolean enabled) {
		if (c == null) return;
		c.enabled = enabled;
		if (enabled) {
			for (Waypoint w : LIST) {
				if (w.categoryId == c.id) prepareOnEnable(w);
			}
		}
		save();
	}

	// ---------- Waypoint API ----------

	public static synchronized Waypoint createWaypoint(int categoryId, String name, double x, double y, double z) {
		Category c = categoryById(categoryId);
		if (c == null) return null;
		Waypoint w = new Waypoint();
		w.id = nextWaypointId++;
		w.categoryId = c.id;
		w.name = (name == null || name.isBlank()) ? "Waypoint " + w.id : name.trim();
		w.x = x;
		w.y = y;
		w.z = z;
		w.enabled = true;
		w.size = 1.0;
		w.showName = true;
		w.showCircle = true;
		w.showBorders = true;
		w.showPillar = true;
		w.pillarHeight = 6.0;
		w.hue = 270f;
		w.saturation = 0.58f;
		w.brightness = 1.0f;
		w.opacity = 0.65f;
		w.sendParty = false;
		w.noteEnabled = true;
		w.cooldownSeconds = MIN_COOLDOWN_SECONDS;
		w.partyMessage = I18n.wpDefaultPartyMessage();
		w.hudMessage = I18n.wpDefaultHudMessage();
		w.hudX = 0.5f;
		w.hudY = 0.18f;
		w.hudScale = 1.0f;
		w.wasInside = isPlayerInsideNow(w);
		LIST.add(w);
		save();
		return w;
	}

	public static synchronized void removeWaypoint(int id) {
		boolean removed = LIST.removeIf(w -> w.id == id);
		if (removed) save();
	}

	public static synchronized Waypoint byId(int id) {
		for (Waypoint w : LIST) {
			if (w.id == id) return w;
		}
		return null;
	}

	public static synchronized List<Waypoint> all() {
		return List.copyOf(LIST);
	}

	public static synchronized List<Waypoint> waypointsIn(int categoryId) {
		List<Waypoint> out = new ArrayList<>();
		for (Waypoint w : LIST) {
			if (w.categoryId == categoryId) out.add(w);
		}
		out.sort(Comparator.comparing(Waypoint::displayName, String.CASE_INSENSITIVE_ORDER)
				.thenComparingInt(w -> w.id));
		return out;
	}

	public static synchronized String nextDefaultWaypointName() {
		int n = LIST.size() + 1;
		while (true) {
			String candidate = "Waypoint " + n;
			boolean taken = false;
			for (Waypoint w : LIST) {
				if (candidate.equalsIgnoreCase(w.displayName())) {
					taken = true;
					break;
				}
			}
			if (!taken) return candidate;
			n++;
		}
	}

	// ---------- Runtime ----------

	public static synchronized void resetRuntime() {
		for (Waypoint w : LIST) {
			w.wasInside = false;
			w.lastTriggerMs = 0L;
		}
		activeNotes = List.of();
		lastPartySendMs = 0L;
		lastLevel = null;
	}

	public static List<Note> activeNotes() {
		return activeNotes;
	}

	/** Called when a waypoint/category is enabled so standing inside it does not fire immediately. */
	public static void prepareOnEnable(Waypoint w) {
		if (w == null) return;
		w.wasInside = isPlayerInsideNow(w);
	}

	public static boolean isPlayerInsideNow(Waypoint w) {
		if (w == null) return false;
		try {
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.player == null) return false;
			return isInside(w, client.player.getX(), client.player.getY(), client.player.getZ());
		} catch (Throwable ignored) {
			return false;
		}
	}

	/**
	 * Horizontal circle of radius {@code size}; vertical activation extends
	 * from the waypoint base up to the configured pillar height (so raising the
	 * pillar also raises the height at which the note/party message triggers).
	 */
	static boolean isInside(Waypoint w, double px, double py, double pz) {
		if (w == null) return false;
		double dx = px - w.x;
		double dz = pz - w.z;
		double radius = Math.max(0.0, w.size);
		if (dx * dx + dz * dz > radius * radius) return false;
		double height = effectivePillarHeight(w);
		return py >= w.y - VERTICAL_TOLERANCE && py <= w.y + height;
	}

	static double effectivePillarHeight(Waypoint w) {
		double h = w == null ? MIN_PILLAR_HEIGHT : w.pillarHeight;
		if (!Double.isFinite(h)) return MIN_PILLAR_HEIGHT;
		return Math.max(MIN_PILLAR_HEIGHT, Math.min(MAX_PILLAR_HEIGHT, h));
	}

	static int effectiveCooldownSeconds(Waypoint w) {
		int c = w == null ? MIN_COOLDOWN_SECONDS : w.cooldownSeconds;
		return Math.max(MIN_COOLDOWN_SECONDS, Math.min(MAX_COOLDOWN_SECONDS, c));
	}

	/** Sanitizes a party message: single line, trimmed, capped length, never blank. */
	static String sanitizePartyMessage(String raw) {
		if (raw == null) return "";
		String s = raw.replace('\r', ' ').replace('\n', ' ').trim();
		s = s.replaceAll("\\s+", " ");
		if (s.length() > MAX_PARTY_MESSAGE_LENGTH) s = s.substring(0, MAX_PARTY_MESSAGE_LENGTH).trim();
		return s;
	}

	/** Client tick: shows HUD notes and fires entry actions for active waypoints. */
	public static synchronized void onClientTick(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			activeNotes = List.of();
			for (Waypoint w : LIST) w.wasInside = false;
			lastLevel = null;
			return;
		}
		double px = client.player.getX();
		double py = client.player.getY();
		double pz = client.player.getZ();
		// On dimension/world change, never fire entry actions just for standing there.
		if (lastLevel != client.level) {
			lastLevel = client.level;
			for (Waypoint w : LIST) w.wasInside = isInside(w, px, py, pz);
			activeNotes = List.of();
			return;
		}
		long now = System.currentTimeMillis();
		List<Note> notes = new ArrayList<>();
		String partyToSend = null;
		for (Waypoint w : LIST) {
			Category cat = categoryById(w.categoryId);
			boolean active = cat != null && cat.enabled && w.enabled;
			if (!active) {
				w.wasInside = false;
				continue;
			}
			boolean inside = isInside(w, px, py, pz);
			if (!inside) {
				w.wasInside = false;
				continue;
			}
			if (w.noteEnabled && w.hudMessage != null && !w.hudMessage.isBlank()) {
				notes.add(new Note(w.hudMessage, fullColor(w.rgb()), clamp01(w.hudX), clamp01(w.hudY),
						clampHudScale(w.hudScale)));
			}
			if (!w.wasInside) {
				w.wasInside = true;
				long cooldownMs = effectiveCooldownSeconds(w) * 1000L;
				boolean canTrigger = w.lastTriggerMs == 0L || now - w.lastTriggerMs >= cooldownMs;
				if (canTrigger) {
					w.lastTriggerMs = now;
					if (w.sendParty) {
						String msg = sanitizePartyMessage(w.partyMessage);
						if (!msg.isEmpty() && partyToSend == null) partyToSend = msg;
					}
				}
			}
		}
		activeNotes = List.copyOf(notes);
		// Global safety cooldown: at most one waypoint /pc message every 3 seconds.
		if (partyToSend != null && client.getConnection() != null
				&& now - lastPartySendMs >= MIN_PARTY_SEND_INTERVAL_MS) {
			try {
				client.getConnection().sendCommand("pc " + partyToSend);
				lastPartySendMs = now;
			} catch (Throwable ignored) {
			}
		}
	}

	/** Draws all active waypoints using Minecraft gizmos. */
	public static void renderWorld() {
		try {
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.player == null || client.level == null) return;
			List<Waypoint> snapshot = all();
			if (snapshot.isEmpty()) return;
			double px = client.player.getX();
			double py = client.player.getY();
			double pz = client.player.getZ();
			for (Waypoint w : snapshot) {
				if (!w.enabled) continue;
				Category cat = categoryById(w.categoryId);
				if (cat == null || !cat.enabled) continue;
				double dx = px - w.x;
				double dy = py - w.y;
				double dz = pz - w.z;
				if (dx * dx + dy * dy + dz * dz > RENDER_DISTANCE_SQR) continue;
				float opacity = clamp01(w.opacity);
				int rgb = w.rgb();
				int stroke = colorArgb(rgb, Math.max(0.15f, opacity));
				int fill = colorArgb(rgb, opacity * 0.30f);
				int pillarFill = colorArgb(rgb, Math.max(0.15f, opacity * 0.42f));
				double radius = Math.max(MIN_SIZE, Math.min(MAX_SIZE, w.size));
				double height = effectivePillarHeight(w);
				int segments = circleSegments(radius);
				if (w.showCircle) {
					// Draw the fill with the exact same perimeter as the border ring so it
					// reaches the edge (vanilla Gizmos.circle is only a 20-sided polygon).
					drawFilledCircle(w.x, w.y + 0.05, w.z, radius, fill, segments);
				}
				if (w.showBorders) {
					drawCircleRing(w.x, w.y + 0.07, w.z, radius, stroke, 2.5f, segments);
				}
				if (w.showPillar) {
					drawSolidPillar(w.x, w.y + 0.02, w.z, radius, height, pillarFill, segments);
				}
				if (w.showName) {
					try {
						double labelY = w.y + (w.showPillar ? height + 0.6 : 2.2);
						Gizmos.billboardTextOverBlock(w.displayName(),
								BlockPos.containing(w.x, labelY, w.z), 0,
								fullColor(rgb), 1.0f);
					} catch (Throwable ignored) {
					}
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private static int circleSegments(double radius) {
		return Math.max(64, Math.min(384, (int) Math.ceil(radius * 1.5)));
	}

	private static int multiplyAlpha(int color, float alpha) {
		float a = Math.max(0f, Math.min(1f, alpha));
		int ca = Math.round(((color >>> 24) & 0xFF) * a);
		return (ca << 24) | (color & 0xFFFFFF);
	}

	/** Filled circle using the same perimeter as the border ring (reaches the edge). */
	private static void drawFilledCircle(double x, double y, double z, double radius, int color, int segments) {
		Vec3[] points = new Vec3[segments + 2];
		points[0] = new Vec3(x, y, z);
		double step = Math.PI * 2.0 / segments;
		for (int i = 0; i < segments; i++) {
			double angle = i * step;
			points[i + 1] = new Vec3(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
		}
		points[segments + 1] = points[1];
		Gizmos.addGizmo((primitives, alpha) -> primitives.addTriangleFan(points, multiplyAlpha(color, alpha)))
				.setAlwaysOnTop();
	}

	private static void drawCircleRing(double x, double y, double z, double radius, int color,
			float width, int segments) {
		double step = Math.PI * 2.0 / segments;
		Vec3 first = new Vec3(x + radius, y, z);
		Vec3 prev = first;
		for (int i = 1; i <= segments; i++) {
			double angle = i * step;
			Vec3 p = new Vec3(x + Math.cos(angle) * radius, y, z + Math.sin(angle) * radius);
			Gizmos.line(prev, p, color, width).setAlwaysOnTop();
			prev = p;
		}
	}

	/**
	 * Solid vertical wall around the whole perimeter of the circle (filled quads,
	 * not wireframe lines) using the waypoint color and the configured height.
	 */
	private static void drawSolidPillar(double x, double y, double z, double radius,
			double height, int color, int segments) {
		Vec3[] bottom = new Vec3[segments];
		Vec3[] top = new Vec3[segments];
		double step = Math.PI * 2.0 / segments;
		double topY = y + height;
		for (int i = 0; i < segments; i++) {
			double angle = i * step;
			double px = x + Math.cos(angle) * radius;
			double pz = z + Math.sin(angle) * radius;
			bottom[i] = new Vec3(px, y, pz);
			top[i] = new Vec3(px, topY, pz);
		}
		Gizmos.addGizmo((primitives, alpha) -> {
			int c = multiplyAlpha(color, alpha);
			for (int i = 0; i < segments; i++) {
				int j = (i + 1) % segments;
				primitives.addQuad(bottom[i], bottom[j], top[j], top[i], c);
			}
		}).setAlwaysOnTop();
	}

	// ---------- Color helpers ----------

	static float clamp01(float v) {
		return v < 0f ? 0f : (v > 1f ? 1f : v);
	}

	static float clampHudScale(float v) {
		if (!Float.isFinite(v)) return 1.0f;
		return Math.max(MIN_HUD_SCALE, Math.min(MAX_HUD_SCALE, v));
	}

	/** Opaque ARGB color for menu text and HUD notes. */
	public static int fullColor(int rgb) {
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	/** ARGB color with the given opacity (0..1). */
	public static int colorArgb(int rgb, float opacity) {
		int a = Math.round(clamp01(opacity) * 255f);
		return (a << 24) | (rgb & 0xFFFFFF);
	}

	/** Converts HSV (hue degrees, saturation 0..1, brightness 0..1) to 0xRRGGBB. */
	public static int hsvToRgb(float hueDegrees, float saturation, float brightness) {
		float s = clamp01(saturation);
		float v = clamp01(brightness);
		float h = ((hueDegrees % 360f) + 360f) % 360f / 60f;
		int sector = (int) Math.floor(h) % 6;
		float f = h - (float) Math.floor(h);
		float p = v * (1f - s);
		float q = v * (1f - f * s);
		float t = v * (1f - (1f - f) * s);
		float r;
		float g;
		float b;
		switch (sector) {
			case 0 -> { r = v; g = t; b = p; }
			case 1 -> { r = q; g = v; b = p; }
			case 2 -> { r = p; g = v; b = t; }
			case 3 -> { r = p; g = q; b = v; }
			case 4 -> { r = t; g = p; b = v; }
			default -> { r = v; g = p; b = q; }
		}
		int ri = Math.max(0, Math.min(255, Math.round(r * 255f)));
		int gi = Math.max(0, Math.min(255, Math.round(g * 255f)));
		int bi = Math.max(0, Math.min(255, Math.round(b * 255f)));
		return (ri << 16) | (gi << 8) | bi;
	}

	/** Converts 0xRRGGBB to HSV: { hue degrees 0..360, saturation 0..1, brightness 0..1 }. */
	public static float[] rgbToHsv(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		float rf = r / 255f;
		float gf = g / 255f;
		float bf = b / 255f;
		float max = Math.max(rf, Math.max(gf, bf));
		float min = Math.min(rf, Math.min(gf, bf));
		float delta = max - min;
		float hue = 0f;
		if (delta > 0.00001f) {
			if (max == rf) {
				hue = 60f * (((gf - bf) / delta) % 6f);
			} else if (max == gf) {
				hue = 60f * (((bf - rf) / delta) + 2f);
			} else {
				hue = 60f * (((rf - gf) / delta) + 4f);
			}
			if (hue < 0f) hue += 360f;
		}
		float sat = max <= 0.00001f ? 0f : delta / max;
		return new float[]{hue, sat, max};
	}

	public static String formatHex(int rgb) {
		return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
	}

	/** Parses "#RRGGBB" or "RRGGBB"; returns 0xRRGGBB or null when invalid. */
	public static Integer parseHexColor(String raw) {
		if (raw == null) return null;
		String s = raw.trim();
		if (s.startsWith("#")) s = s.substring(1);
		if (s.length() != 6) return null;
		for (int i = 0; i < 6; i++) {
			char c = s.charAt(i);
			boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
			if (!hex) return null;
		}
		try {
			return Integer.parseInt(s, 16);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	// ---------- Persistence helpers ----------

	static String encodeCategory(Category c) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(c.id));
		appendField(sb, escape(c.name == null ? "" : c.name));
		appendField(sb, c.enabled ? "1" : "0");
		return sb.toString();
	}

	static Category decodeCategory(String payload) {
		if (payload == null || payload.isEmpty()) return null;
		List<String> parts = splitEscaped(payload);
		if (parts.size() < 3) return null;
		try {
			Category c = new Category();
			c.id = Integer.parseInt(parts.get(0).trim());
			if (c.id < 0) return null;
			c.name = unescape(parts.get(1));
			if (c.name.isBlank()) c.name = I18n.wpDefaultCategoryName() + " " + c.id;
			c.enabled = parseBool(parts.get(2), true);
			return c;
		} catch (Exception e) {
			return null;
		}
	}

	static String encodeWaypoint(Waypoint w) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(w.id));
		appendField(sb, String.valueOf(w.categoryId));
		appendField(sb, escape(w.name == null ? "" : w.name));
		appendField(sb, formatDouble(w.x));
		appendField(sb, formatDouble(w.y));
		appendField(sb, formatDouble(w.z));
		appendField(sb, w.enabled ? "1" : "0");
		appendField(sb, formatDouble(w.size));
		appendField(sb, w.showName ? "1" : "0");
		appendField(sb, w.showCircle ? "1" : "0");
		appendField(sb, w.showBorders ? "1" : "0");
		appendField(sb, w.showPillar ? "1" : "0");
		appendField(sb, formatDouble(w.pillarHeight));
		appendField(sb, formatDouble(w.hue));
		appendField(sb, formatDouble(w.saturation));
		appendField(sb, formatDouble(w.brightness));
		appendField(sb, formatDouble(w.opacity));
		appendField(sb, w.sendParty ? "1" : "0");
		appendField(sb, w.noteEnabled ? "1" : "0");
		appendField(sb, String.valueOf(w.cooldownSeconds));
		appendField(sb, escape(w.partyMessage == null ? "" : w.partyMessage));
		appendField(sb, escape(w.hudMessage == null ? "" : w.hudMessage));
		appendField(sb, formatDouble(w.hudX));
		appendField(sb, formatDouble(w.hudY));
		appendField(sb, formatDouble(w.hudScale));
		return sb.toString();
	}

	static Waypoint decodeWaypoint(List<String> parts) {
		if (parts.size() < 22) return null;
		try {
			Waypoint w = new Waypoint();
			w.id = Integer.parseInt(parts.get(0).trim());
			w.categoryId = Integer.parseInt(parts.get(1).trim());
			if (w.id < 0 || w.categoryId < 0) return null;
			w.name = unescape(parts.get(2));
			if (w.name.isBlank()) w.name = "Waypoint " + w.id;
			w.x = parseDouble(parts.get(3), Double.NaN);
			w.y = parseDouble(parts.get(4), Double.NaN);
			w.z = parseDouble(parts.get(5), Double.NaN);
			if (!Double.isFinite(w.x) || !Double.isFinite(w.y) || !Double.isFinite(w.z)) return null;
			w.enabled = parseBool(parts.get(6), true);
			w.size = snapSize(clampDouble(parseDouble(parts.get(7), 1.0), MIN_SIZE, MAX_SIZE));
			w.showName = parseBool(parts.get(8), true);
			w.showCircle = parseBool(parts.get(9), true);
			w.showBorders = parseBool(parts.get(10), true);
			w.showPillar = parseBool(parts.get(11), true);
			w.pillarHeight = clampDouble(parseDouble(parts.get(12), 6.0), MIN_PILLAR_HEIGHT, MAX_PILLAR_HEIGHT);
			w.hue = (float) clampDouble(parseDouble(parts.get(13), 270.0), 0.0, 360.0);
			w.saturation = (float) clampDouble(parseDouble(parts.get(14), 0.58), 0.0, 1.0);
			w.brightness = (float) clampDouble(parseDouble(parts.get(15), 1.0), 0.0, 1.0);
			w.opacity = (float) clampDouble(parseDouble(parts.get(16), 0.65), 0.0, 1.0);
			w.sendParty = parseBool(parts.get(17), false);
			w.noteEnabled = parseBool(parts.get(18), true);
			w.cooldownSeconds = (int) Math.round(clampDouble(parseDouble(parts.get(19), 5.0),
					MIN_COOLDOWN_SECONDS, MAX_COOLDOWN_SECONDS));
			w.partyMessage = unescape(parts.get(20));
			w.hudMessage = unescape(parts.get(21));
			if (parts.size() >= 25) {
				w.hudX = (float) clampDouble(parseDouble(parts.get(22), 0.5), 0.0, 1.0);
				w.hudY = (float) clampDouble(parseDouble(parts.get(23), 0.18), 0.0, 1.0);
				w.hudScale = clampHudScale((float) clampDouble(parseDouble(parts.get(24), 1.0),
						MIN_HUD_SCALE, MAX_HUD_SCALE));
			}
			return w;
		} catch (Exception e) {
			return null;
		}
	}

	/**
	 * Reads the previous v1 waypoint line (island-based, single message). The old
	 * island field is ignored; migrated waypoints are placed in a default category.
	 */
	static Waypoint decodeLegacy(List<String> parts) {
		if (parts.size() < 17) return null;
		try {
			Waypoint w = new Waypoint();
			w.id = Integer.parseInt(parts.get(0).trim());
			if (w.id < 0) return null;
			w.categoryId = -1;
			w.name = unescape(parts.get(1));
			if (w.name.isBlank()) w.name = "Waypoint " + w.id;
			w.x = parseDouble(parts.get(3), Double.NaN);
			w.y = parseDouble(parts.get(4), Double.NaN);
			w.z = parseDouble(parts.get(5), Double.NaN);
			if (!Double.isFinite(w.x) || !Double.isFinite(w.y) || !Double.isFinite(w.z)) return null;
			w.enabled = parseBool(parts.get(6), true);
			w.size = snapSize(clampDouble(parseDouble(parts.get(7), 1.0), MIN_SIZE, MAX_SIZE));
			w.showName = true;
			w.showCircle = parseBool(parts.get(8), true);
			w.showBorders = false;
			w.showPillar = parseBool(parts.get(9), true);
			w.pillarHeight = clampDouble(parseDouble(parts.get(10), 6.0), MIN_PILLAR_HEIGHT, MAX_PILLAR_HEIGHT);
			w.hue = (float) clampDouble(parseDouble(parts.get(11), 270.0), 0.0, 360.0);
			w.saturation = 0.85f;
			w.brightness = 1.0f;
			w.opacity = (float) clampDouble(parseDouble(parts.get(12), 0.65), 0.0, 1.0);
			w.sendParty = parseBool(parts.get(13), false);
			w.noteEnabled = parseBool(parts.get(14), true);
			w.cooldownSeconds = (int) Math.round(clampDouble(parseDouble(parts.get(15), 5.0),
					MIN_COOLDOWN_SECONDS, MAX_COOLDOWN_SECONDS));
			String message = unescape(parts.get(16));
			w.partyMessage = message;
			w.hudMessage = message;
			w.hudX = 0.5f;
			w.hudY = 0.18f;
			w.hudScale = 1.0f;
			return w;
		} catch (Exception e) {
			return null;
		}
	}

	private static double snapSize(double size) {
		double snapped = Math.round(size / SIZE_STEP) * SIZE_STEP;
		return Math.max(MIN_SIZE, Math.min(MAX_SIZE, snapped));
	}

	private static void appendField(StringBuilder sb, String value) {
		if (sb.length() > 0) sb.append('|');
		sb.append(value);
	}

	static String escape(String value) {
		if (value == null) return "";
		StringBuilder sb = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			switch (c) {
				case '\\' -> sb.append("\\\\");
				case '|' -> sb.append("\\p");
				case '\n' -> sb.append("\\n");
				case '\r' -> sb.append("\\r");
				default -> sb.append(c);
			}
		}
		return sb.toString();
	}

	static String unescape(String value) {
		if (value == null || value.isEmpty()) return "";
		StringBuilder sb = new StringBuilder(value.length());
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c == '\\' && i + 1 < value.length()) {
				char n = value.charAt(++i);
				switch (n) {
					case '\\' -> sb.append('\\');
					case 'p' -> sb.append('|');
					case 'n' -> sb.append('\n');
					case 'r' -> sb.append('\r');
					default -> sb.append(n);
				}
			} else {
				sb.append(c);
			}
		}
		return sb.toString();
	}

	static List<String> splitEscaped(String line) {
		List<String> parts = new ArrayList<>();
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < line.length(); i++) {
			char c = line.charAt(i);
			if (c == '\\' && i + 1 < line.length()) {
				cur.append(c).append(line.charAt(++i));
			} else if (c == '|') {
				parts.add(cur.toString());
				cur.setLength(0);
			} else {
				cur.append(c);
			}
		}
		parts.add(cur.toString());
		return parts;
	}

	private static String formatDouble(double value) {
		if (!Double.isFinite(value)) return "0";
		return String.format(Locale.ROOT, "%.6f", value);
	}

	private static double parseDouble(String raw, double def) {
		if (raw == null) return def;
		try {
			String s = raw.trim();
			if (s.isEmpty()) return def;
			double v = Double.parseDouble(s.replace(',', '.'));
			return Double.isFinite(v) ? v : def;
		} catch (NumberFormatException e) {
			return def;
		}
	}

	private static boolean parseBool(String raw, boolean def) {
		if (raw == null) return def;
		String s = raw.trim();
		return s.equalsIgnoreCase("1") || s.equalsIgnoreCase("true") || s.equalsIgnoreCase("yes") || s.equalsIgnoreCase("on");
	}

	private static double clampDouble(double v, double min, double max) {
		if (!Double.isFinite(v)) return min;
		return Math.max(min, Math.min(max, v));
	}

	static void setFileForTests(Path path) {
		file = path;
	}

	static Path fileForTests() {
		return file;
	}
}
