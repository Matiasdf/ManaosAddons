package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * User-created waypoints saved per base island, plus their runtime logic:
 * world rendering with Minecraft gizmos, area entry actions (party chat and/or
 * on-screen note with a per-waypoint cooldown) and the fixed HUD note.
 */
public final class Waypoints {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final String HEADER = "# ManaosAddons waypoints v1";
	private static final String LINE_PREFIX = "waypoint=";

	public static final double MIN_SIZE = 0.5;
	public static final double MAX_SIZE = 20.0;
	public static final double SIZE_STEP = 0.5;
	public static final double MIN_PILLAR_HEIGHT = 1.0;
	public static final double MAX_PILLAR_HEIGHT = 32.0;
	public static final int MAX_COOLDOWN_SECONDS = 300;
	public static final double VERTICAL_TOLERANCE = 3.0;
	private static final double RENDER_DISTANCE_SQR = 512.0 * 512.0;

	private static final List<Waypoint> LIST = new ArrayList<>();
	private static Path file;
	private static int nextId = 1;
	private static volatile String currentIsland = null;
	private static volatile List<Note> activeNotes = List.of();

	public static final class Waypoint {
		public int id;
		public String name;
		public String island;
		public double x;
		public double y;
		public double z;
		public boolean enabled = true;
		/** Detection radius in blocks (circle radius), in 0.5 increments. */
		public double size = 1.0;
		public boolean showCircle = true;
		public boolean showPillar = true;
		public double pillarHeight = 6.0;
		/** Hue in degrees, 0..360. */
		public float hue = 270f;
		/** Opacity 0..1. */
		public float opacity = 0.65f;
		public boolean sendParty = false;
		public boolean noteEnabled = true;
		public int cooldownSeconds = 5;
		public String message = "";

		// Runtime only (never persisted)
		transient boolean wasInside;
		transient long lastTriggerMs;

		public String displayName() {
			return name == null || name.isBlank() ? "Waypoint " + id : name;
		}
	}

	/** Immutable note shown on the HUD while the player is inside a waypoint area. */
	public record Note(String message, int color) {}

	private Waypoints() {}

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
		LIST.clear();
		nextId = 1;
		if (file == null || !Files.exists(file)) return;
		try {
			for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
				String line = raw == null ? "" : raw.trim();
				if (line.isEmpty() || line.startsWith("#")) continue;
				String payload = line.startsWith(LINE_PREFIX) ? line.substring(LINE_PREFIX.length()) : line;
				Waypoint w = decode(payload);
				if (w != null) {
					LIST.add(w);
					if (w.id >= nextId) nextId = w.id + 1;
				}
			}
		} catch (IOException e) {
			LOGGER.warn("Could not read waypoints", e);
		}
	}

	public static synchronized void save() {
		if (file == null) return;
		try {
			StringBuilder sb = new StringBuilder(HEADER).append('\n');
			for (Waypoint w : LIST) {
				sb.append(LINE_PREFIX).append(encode(w)).append('\n');
			}
			Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Could not save waypoints", e);
		}
	}

	public static synchronized Waypoint create(String name, String island, double x, double y, double z) {
		Waypoint w = new Waypoint();
		w.id = nextId++;
		w.name = (name == null || name.isBlank()) ? "Waypoint " + w.id : name.trim();
		w.island = (island == null || island.isBlank()) ? IslandDetector.UNKNOWN_ISLAND : island.trim();
		w.x = x;
		w.y = y;
		w.z = z;
		w.enabled = true;
		w.size = 1.0;
		w.showCircle = true;
		w.showPillar = true;
		w.pillarHeight = 6.0;
		w.hue = 270f;
		w.opacity = 0.65f;
		w.sendParty = false;
		w.noteEnabled = true;
		w.cooldownSeconds = 5;
		w.message = I18n.wpDefaultMessage();
		w.wasInside = isPlayerInsideNow(w);
		LIST.add(w);
		save();
		return w;
	}

	public static synchronized void remove(int id) {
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

	/** Waypoints grouped by base island, sorted case-insensitively by island and name. */
	public static synchronized Map<String, List<Waypoint>> grouped() {
		List<Waypoint> sorted = new ArrayList<>(LIST);
		sorted.sort(Comparator.comparing(Waypoint::displayName, String.CASE_INSENSITIVE_ORDER)
				.thenComparingInt(w -> w.id));
		Map<String, List<Waypoint>> out = new LinkedHashMap<>();
		List<String> islands = new ArrayList<>();
		for (Waypoint w : sorted) {
			String isl = (w.island == null || w.island.isBlank()) ? IslandDetector.UNKNOWN_ISLAND : w.island;
			if (!out.containsKey(isl)) islands.add(isl);
			out.computeIfAbsent(isl, k -> new ArrayList<>()).add(w);
		}
		islands.sort(String.CASE_INSENSITIVE_ORDER);
		Map<String, List<Waypoint>> ordered = new LinkedHashMap<>();
		for (String isl : islands) ordered.put(isl, out.get(isl));
		return ordered;
	}

	public static synchronized void resetRuntime() {
		for (Waypoint w : LIST) {
			w.wasInside = false;
			w.lastTriggerMs = 0L;
		}
		currentIsland = null;
		activeNotes = List.of();
	}

	public static synchronized String nextDefaultName() {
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

	public static String currentIsland() {
		return currentIsland;
	}

	public static List<Note> activeNotes() {
		return activeNotes;
	}

	/** Called when a waypoint is enabled so standing inside it does not fire immediately. */
	public static void prepareOnEnable(Waypoint w) {
		if (w == null) return;
		w.wasInside = isPlayerInsideNow(w);
	}

	public static boolean isPlayerInsideNow(Waypoint w) {
		if (w == null) return false;
		try {
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.player == null) return false;
			String island = IslandDetector.detect(client).baseIsland();
			if (!sameIsland(w.island, island)) return false;
			return isInside(w, client.player.getX(), client.player.getY(), client.player.getZ());
		} catch (Throwable ignored) {
			return false;
		}
	}

	/** Horizontal circle of radius {@code size} and a small vertical tolerance. */
	static boolean isInside(Waypoint w, double px, double py, double pz) {
		if (w == null) return false;
		double dx = px - w.x;
		double dz = pz - w.z;
		double radius = Math.max(0.0, w.size);
		if (dx * dx + dz * dz > radius * radius) return false;
		return Math.abs(py - w.y) <= VERTICAL_TOLERANCE;
	}

	static boolean sameIsland(String a, String b) {
		if (a == null || b == null) return false;
		String x = a.trim();
		String y = b.trim();
		if (x.isEmpty() || y.isEmpty()) return false;
		return x.equalsIgnoreCase(y);
	}

	/** Client tick: detects the current island, shows HUD notes and fires entry actions. */
	public static synchronized void onClientTick(Minecraft client) {
		if (client == null || client.player == null || client.level == null) {
			currentIsland = null;
			activeNotes = List.of();
			for (Waypoint w : LIST) w.wasInside = false;
			return;
		}
		String island;
		try {
			island = IslandDetector.detect(client).baseIsland();
		} catch (Throwable ignored) {
			island = null;
		}
		currentIsland = island;
		double px = client.player.getX();
		double py = client.player.getY();
		double pz = client.player.getZ();
		long now = System.currentTimeMillis();
		List<Note> notes = new ArrayList<>();
		List<String> commands = new ArrayList<>();
		for (Waypoint w : LIST) {
			boolean islandMatch = w.enabled && sameIsland(w.island, island);
			if (!islandMatch) {
				w.wasInside = false;
				continue;
			}
			boolean inside = isInside(w, px, py, pz);
			if (!inside) {
				w.wasInside = false;
				continue;
			}
			if (w.noteEnabled && w.message != null && !w.message.isBlank()) {
				notes.add(new Note(w.message, fullColor(w.hue)));
			}
			if (!w.wasInside) {
				w.wasInside = true;
				long cooldownMs = Math.max(0, Math.min(MAX_COOLDOWN_SECONDS, w.cooldownSeconds)) * 1000L;
				boolean canTrigger = w.lastTriggerMs == 0L || now - w.lastTriggerMs >= cooldownMs;
				if (canTrigger) {
					w.lastTriggerMs = now;
					if (w.sendParty && w.message != null && !w.message.isBlank()) {
						commands.add(w.message);
					}
				}
			}
		}
		activeNotes = List.copyOf(notes);
		if (!commands.isEmpty() && client.getConnection() != null) {
			for (String message : commands) {
				try {
					client.getConnection().sendCommand("pc " + message);
				} catch (Throwable ignored) {
				}
			}
		}
	}

	/** Draws all enabled waypoints of the current island using Minecraft gizmos. */
	public static void renderWorld() {
		try {
			Minecraft client = Minecraft.getInstance();
			if (client == null || client.player == null || client.level == null) return;
			String island = currentIsland;
			if (island == null) return;
			List<Waypoint> snapshot = all();
			if (snapshot.isEmpty()) return;
			double px = client.player.getX();
			double py = client.player.getY();
			double pz = client.player.getZ();
			for (Waypoint w : snapshot) {
				if (!w.enabled) continue;
				if (!sameIsland(w.island, island)) continue;
				double dx = px - w.x;
				double dy = py - w.y;
				double dz = pz - w.z;
				if (dx * dx + dy * dy + dz * dz > RENDER_DISTANCE_SQR) continue;
				float opacity = clamp01(w.opacity);
				int stroke = colorArgb(w.hue, 0.85f, 1.0f, Math.max(0.15f, opacity));
				int fill = colorArgb(w.hue, 0.85f, 1.0f, opacity * 0.30f);
				if (w.showCircle) {
					float radius = (float) Math.max(0.05, Math.min(MAX_SIZE, w.size));
					Gizmos.circle(new Vec3(w.x, w.y + 0.06, w.z), radius,
							GizmoStyle.strokeAndFill(stroke, 2.5f, fill)).setAlwaysOnTop();
				}
				if (w.showPillar) {
					double height = Math.max(MIN_PILLAR_HEIGHT, Math.min(MAX_PILLAR_HEIGHT, w.pillarHeight));
					Gizmos.line(new Vec3(w.x, w.y + 0.02, w.z), new Vec3(w.x, w.y + height, w.z),
							colorArgb(w.hue, 0.85f, 1.0f, Math.max(0.2f, opacity)), 3.5f).setAlwaysOnTop();
				}
				try {
					double labelY = w.y + (w.showPillar
							? Math.max(MIN_PILLAR_HEIGHT, Math.min(MAX_PILLAR_HEIGHT, w.pillarHeight)) + 0.4
							: 1.6);
					Gizmos.billboardTextOverBlock(w.displayName(),
							BlockPos.containing(w.x, labelY, w.z), 0,
							fullColor(w.hue), 1.0f);
				} catch (Throwable ignored) {
				}
			}
		} catch (Throwable ignored) {
		}
	}

	// ---------- Color helpers ----------

	static float clamp01(float v) {
		return v < 0f ? 0f : (v > 1f ? 1f : v);
	}

	/** ARGB from hue (degrees) with the default saturation/brightness used by waypoints. */
	public static int colorArgb(float hueDegrees, float saturation, float brightness, float alpha) {
		return hsvToArgb(hueDegrees, saturation, brightness, alpha);
	}

	/** Full-opacity waypoint color for menu text and HUD notes. */
	public static int fullColor(float hueDegrees) {
		return hsvToArgb(hueDegrees, 0.78f, 1.0f, 1.0f);
	}

	/** ARGB color with the waypoint hue and a custom opacity (0..1) for menu previews. */
	public static int colorWithOpacity(float hueDegrees, float opacity) {
		return hsvToArgb(hueDegrees, 0.85f, 1.0f, clamp01(opacity));
	}

	static int hsvToArgb(float hueDegrees, float saturation, float brightness, float alpha) {
		float h = ((hueDegrees % 360f) + 360f) % 360f / 60f;
		float s = clamp01(saturation);
		float v = clamp01(brightness);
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
		int a = Math.round(clamp01(alpha) * 255f);
		int ri = Math.max(0, Math.min(255, Math.round(r * 255f)));
		int gi = Math.max(0, Math.min(255, Math.round(g * 255f)));
		int bi = Math.max(0, Math.min(255, Math.round(b * 255f)));
		return (a << 24) | (ri << 16) | (gi << 8) | bi;
	}

	// ---------- Persistence helpers ----------

	static String encode(Waypoint w) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(w.id));
		appendField(sb, escape(w.name == null ? "" : w.name));
		appendField(sb, escape(w.island == null ? "" : w.island));
		appendField(sb, formatDouble(w.x));
		appendField(sb, formatDouble(w.y));
		appendField(sb, formatDouble(w.z));
		appendField(sb, w.enabled ? "1" : "0");
		appendField(sb, formatDouble(w.size));
		appendField(sb, w.showCircle ? "1" : "0");
		appendField(sb, w.showPillar ? "1" : "0");
		appendField(sb, formatDouble(w.pillarHeight));
		appendField(sb, formatDouble(w.hue));
		appendField(sb, formatDouble(w.opacity));
		appendField(sb, w.sendParty ? "1" : "0");
		appendField(sb, w.noteEnabled ? "1" : "0");
		appendField(sb, String.valueOf(w.cooldownSeconds));
		appendField(sb, escape(w.message == null ? "" : w.message));
		return sb.toString();
	}

	static Waypoint decode(String line) {
		if (line == null || line.isEmpty()) return null;
		List<String> parts = splitEscaped(line);
		if (parts.size() < 17) return null;
		try {
			Waypoint w = new Waypoint();
			w.id = Integer.parseInt(parts.get(0).trim());
			if (w.id < 0) return null;
			w.name = unescape(parts.get(1));
			if (w.name.isBlank()) w.name = "Waypoint " + w.id;
			w.island = unescape(parts.get(2));
			if (w.island.isBlank()) w.island = IslandDetector.UNKNOWN_ISLAND;
			w.x = parseDouble(parts.get(3), Double.NaN);
			w.y = parseDouble(parts.get(4), Double.NaN);
			w.z = parseDouble(parts.get(5), Double.NaN);
			if (!Double.isFinite(w.x) || !Double.isFinite(w.y) || !Double.isFinite(w.z)) return null;
			w.enabled = parseBool(parts.get(6), true);
			w.size = clampDouble(parseDouble(parts.get(7), 1.0), MIN_SIZE, MAX_SIZE);
			w.size = Math.round(w.size / SIZE_STEP) * SIZE_STEP;
			w.showCircle = parseBool(parts.get(8), true);
			w.showPillar = parseBool(parts.get(9), true);
			w.pillarHeight = clampDouble(parseDouble(parts.get(10), 6.0), MIN_PILLAR_HEIGHT, MAX_PILLAR_HEIGHT);
			w.hue = (float) clampDouble(parseDouble(parts.get(11), 270.0), 0.0, 360.0);
			w.opacity = (float) clampDouble(parseDouble(parts.get(12), 0.65), 0.0, 1.0);
			w.sendParty = parseBool(parts.get(13), false);
			w.noteEnabled = parseBool(parts.get(14), true);
			w.cooldownSeconds = (int) Math.round(clampDouble(parseDouble(parts.get(15), 5.0), 0.0, MAX_COOLDOWN_SECONDS));
			w.message = unescape(parts.get(16));
			return w;
		} catch (Exception e) {
			return null;
		}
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
