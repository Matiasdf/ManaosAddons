package com.cointoss;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * "Block Changer": purely visual, client-side block replacement.
 *
 * <p>Categories hold two kinds of entries:
 * <ul>
 *   <li>type rules: block A is rendered as block B everywhere in the loaded world;</li>
 *   <li>hand-picked positions: an exact X/Y/Z coordinate is always rendered as the
 *       chosen block (highest priority, entry by entry, over every type rule).</li>
 * </ul>
 *
 * <p>Only the client-side section mesh compiler uses the resolved replacement
 * ({@code RenderSectionRegionMixin}); the real world, collisions, raycasts,
 * inventory and the server are never touched and no packets are ever sent.
 */
public final class BlockChanger {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final String HEADER = "# ManaosAddons block changer v1";
	private static final String CATEGORY_PREFIX = "category=";
	private static final String RULE_PREFIX = "rule=";
	private static final String POSITION_PREFIX = "position=";
	private static final int MAX_COORD = 30_000_000;

	public static final class Category {
		public int id;
		public String name;
		public boolean enabled = true;

		public String displayName() {
			return name == null || name.isBlank() ? I18n.bcDefaultCategoryName() + " " + id : name.trim();
		}
	}

	public static final class Rule {
		public int id;
		public int categoryId;
		public String sourceBlock = "";
		public String targetBlock = "";
		public boolean enabled = true;

		public boolean complete() {
			return BlockCatalog.normalizeId(sourceBlock).length() > 0
					&& BlockCatalog.normalizeId(targetBlock).length() > 0;
		}
	}

	public static final class PositionOverride {
		public int id;
		public int categoryId;
		public int x;
		public int y;
		public int z;
		/** Informational only: the block captured when aiming. Never blocks the override. */
		public String sourceBlock = "";
		public String targetBlock = "";
		public boolean enabled = true;
	}

	private record Snapshot(Map<Block, BlockState> rules, Long2ObjectOpenHashMap<BlockState> positions) {
		static final Snapshot EMPTY = new Snapshot(Map.of(), new Long2ObjectOpenHashMap<>());

		boolean isEmpty() {
			return rules.isEmpty() && positions.isEmpty();
		}

		boolean sameAs(Snapshot other) {
			return other != null && rules.equals(other.rules) && positions.equals(other.positions);
		}
	}

	private static final List<Category> CATEGORIES = new ArrayList<>();
	private static final List<Rule> RULES = new ArrayList<>();
	private static final List<PositionOverride> POSITIONS = new ArrayList<>();
	private static Path file;
	private static int nextCategoryId = 1;
	private static int nextRuleId = 1;
	private static int nextPositionId = 1;
	private static volatile Snapshot snapshot = Snapshot.EMPTY;
	private static volatile boolean pendingRefresh = false;

	private BlockChanger() {}

	// ---------- Initialization / persistence ----------

	public static synchronized void init() {
		try {
			Path dir = FabricLoader.getInstance().getConfigDir().resolve(CoinTossClient.MOD_ID);
			Files.createDirectories(dir);
			file = dir.resolve("blockchanger.txt");
			if (Files.exists(file)) {
				load();
			} else {
				save();
			}
		} catch (Throwable e) {
			LOGGER.warn("Could not load block changer rules, using defaults", e);
		}
	}

	public static synchronized void load() {
		CATEGORIES.clear();
		RULES.clear();
		POSITIONS.clear();
		nextCategoryId = 1;
		nextRuleId = 1;
		nextPositionId = 1;
		if (file == null || !Files.exists(file)) {
			rebuildSnapshot();
			return;
		}
		boolean migrated = false;
		try {
			List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
			// Categories first so rules/positions can reference any category regardless of line order.
			for (String raw : lines) {
				String line = raw == null ? "" : raw.trim();
				if (!line.startsWith(CATEGORY_PREFIX)) continue;
				Category cat = decodeCategory(line.substring(CATEGORY_PREFIX.length()));
				if (cat != null && categoryById(cat.id) == null) {
					CATEGORIES.add(cat);
					if (cat.id >= nextCategoryId) nextCategoryId = cat.id + 1;
				}
			}
			for (String raw : lines) {
				String line = raw == null ? "" : raw.trim();
				if (line.startsWith(RULE_PREFIX)) {
					Rule r = decodeRule(line.substring(RULE_PREFIX.length()));
					if (r != null && ruleById(r.id) == null) {
						RULES.add(r);
						if (r.id >= nextRuleId) nextRuleId = r.id + 1;
					}
				} else if (line.startsWith(POSITION_PREFIX)) {
					PositionOverride p = decodePosition(line.substring(POSITION_PREFIX.length()));
					if (p != null && positionById(p.id) == null) {
						POSITIONS.add(p);
						if (p.id >= nextPositionId) nextPositionId = p.id + 1;
					}
				}
			}
			// Orphan rules/positions (missing/corrupt category) go to a fallback category.
			Category fallback = null;
			for (Rule r : RULES) {
				if (categoryById(r.categoryId) != null) continue;
				if (fallback == null) fallback = addFallbackCategory();
				r.categoryId = fallback.id;
				migrated = true;
			}
			for (PositionOverride p : POSITIONS) {
				if (categoryById(p.categoryId) != null) continue;
				if (fallback == null) fallback = addFallbackCategory();
				p.categoryId = fallback.id;
				migrated = true;
			}
		} catch (IOException e) {
			LOGGER.warn("Could not read block changer rules", e);
		}
		rebuildSnapshot();
		if (migrated) save();
	}

	private static Category addFallbackCategory() {
		Category c = new Category();
		c.id = nextCategoryId++;
		c.name = nextDefaultCategoryName();
		c.enabled = true;
		CATEGORIES.add(c);
		return c;
	}

	public static synchronized void save() {
		rebuildSnapshot();
		if (file == null) return;
		try {
			Path parent = file.getParent();
			if (parent != null && !Files.exists(parent)) Files.createDirectories(parent);
			StringBuilder sb = new StringBuilder(HEADER).append('\n');
			for (Category c : CATEGORIES) {
				sb.append(CATEGORY_PREFIX).append(encodeCategory(c)).append('\n');
			}
			for (Rule r : RULES) {
				sb.append(RULE_PREFIX).append(encodeRule(r)).append('\n');
			}
			for (PositionOverride p : POSITIONS) {
				sb.append(POSITION_PREFIX).append(encodePosition(p)).append('\n');
			}
			Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			LOGGER.warn("Could not save block changer rules", e);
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
			RULES.removeIf(r -> r.categoryId == id);
			POSITIONS.removeIf(p -> p.categoryId == id);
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
			String candidate = I18n.bcDefaultCategoryName() + " " + n;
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
		save();
	}

	// ---------- Rule API ----------

	public static synchronized Rule createRule(int categoryId) {
		Category c = categoryById(categoryId);
		if (c == null) return null;
		Rule r = new Rule();
		r.id = nextRuleId++;
		r.categoryId = c.id;
		r.sourceBlock = "";
		r.targetBlock = "";
		r.enabled = true;
		RULES.add(r);
		save();
		return r;
	}

	public static synchronized Rule ruleById(int id) {
		for (Rule r : RULES) {
			if (r.id == id) return r;
		}
		return null;
	}

	public static synchronized List<Rule> rulesIn(int categoryId) {
		List<Rule> out = new ArrayList<>();
		for (Rule r : RULES) {
			if (r.categoryId == categoryId) out.add(r);
		}
		return List.copyOf(out);
	}

	public static synchronized void removeRule(int id) {
		if (RULES.removeIf(r -> r.id == id)) save();
	}

	/** First configured replacement for the given source block inside a category, or "". */
	public static synchronized String defaultTargetForSource(int categoryId, String sourceBlockId) {
		String src = BlockCatalog.normalizeId(sourceBlockId);
		if (src.isEmpty()) return "";
		for (Rule r : RULES) {
			if (r.categoryId != categoryId || !r.enabled) continue;
			if (src.equals(BlockCatalog.normalizeId(r.sourceBlock))) {
				String target = BlockCatalog.normalizeId(r.targetBlock);
				if (!target.isEmpty()) return target;
			}
		}
		return "";
	}

	// ---------- Hand-picked position API ----------

	public static synchronized PositionOverride createPosition(int categoryId, int x, int y, int z, String sourceBlock) {
		Category c = categoryById(categoryId);
		if (c == null) return null;
		PositionOverride existing = findPosition(categoryId, x, y, z);
		if (existing != null) return existing;
		PositionOverride p = new PositionOverride();
		p.id = nextPositionId++;
		p.categoryId = c.id;
		p.x = clampCoord(x);
		p.y = clampCoord(y);
		p.z = clampCoord(z);
		p.sourceBlock = BlockCatalog.normalizeId(sourceBlock);
		p.targetBlock = "";
		p.enabled = true;
		POSITIONS.add(p);
		save();
		return p;
	}

	public static synchronized PositionOverride positionById(int id) {
		for (PositionOverride p : POSITIONS) {
			if (p.id == id) return p;
		}
		return null;
	}

	public static synchronized List<PositionOverride> positionsIn(int categoryId) {
		List<PositionOverride> out = new ArrayList<>();
		for (PositionOverride p : POSITIONS) {
			if (p.categoryId == categoryId) out.add(p);
		}
		return List.copyOf(out);
	}

	public static synchronized PositionOverride findPosition(int categoryId, int x, int y, int z) {
		for (PositionOverride p : POSITIONS) {
			if (p.categoryId == categoryId && p.x == x && p.y == y && p.z == z) return p;
		}
		return null;
	}

	public static synchronized void removePosition(int id) {
		if (POSITIONS.removeIf(p -> p.id == id)) save();
	}

	// ---------- Runtime snapshot / rendering hook ----------

	private static void rebuildSnapshot() {
		Map<Block, BlockState> rules = new HashMap<>();
		Long2ObjectOpenHashMap<BlockState> positions = new Long2ObjectOpenHashMap<>();
		try {
			for (Category c : CATEGORIES) {
				if (!c.enabled) continue;
				for (Rule r : RULES) {
					if (!r.enabled || r.categoryId != c.id) continue;
					Block src = BlockCatalog.blockById(r.sourceBlock);
					Block dst = BlockCatalog.blockById(r.targetBlock);
					if (src == null || dst == null || src == dst) continue;
					if (src.defaultBlockState().isAir()) continue;
					rules.putIfAbsent(src, dst.defaultBlockState());
				}
			}
			for (Category c : CATEGORIES) {
				if (!c.enabled) continue;
				for (PositionOverride p : POSITIONS) {
					if (!p.enabled || p.categoryId != c.id) continue;
					Block dst = BlockCatalog.blockById(p.targetBlock);
					if (dst == null) continue;
					long key = BlockPos.asLong(p.x, p.y, p.z);
					if (!positions.containsKey(key)) positions.put(key, dst.defaultBlockState());
				}
			}
		} catch (Throwable ignored) {
			rules.clear();
			positions.clear();
		}
		Snapshot next = new Snapshot(rules, positions);
		if (!next.sameAs(snapshot)) {
			snapshot = next;
			pendingRefresh = true;
		}
	}

	/**
	 * Client-only visual replacement used by {@code RenderSectionRegionMixin} while
	 * chunks are compiled. Hand-picked positions win over block type rules.
	 * Thread-safe: called from chunk-compile worker threads against an immutable snapshot.
	 */
	public static BlockState replacementFor(BlockPos pos, BlockState original) {
		if (pos == null) return original;
		return replacementFor(pos.getX(), pos.getY(), pos.getZ(), original);
	}

	/** Allocation-free variant used by renderer hooks called once per block. */
	public static BlockState replacementFor(int x, int y, int z, BlockState original) {
		if (original == null) return null;
		Snapshot s = snapshot;
		if (s.isEmpty()) return original;
		BlockState at = s.positions.get(BlockPos.asLong(x, y, z));
		if (at != null) return at;
		BlockState rule = s.rules.get(original.getBlock());
		return rule != null ? rule : original;
	}

	/** Client tick: when rules changed, rebuild the loaded chunks' visual meshes. */
	public static void onClientTick(Minecraft client) {
		if (!pendingRefresh) return;
		if (client == null || client.level == null) return;
		pendingRefresh = false;
		try {
			refreshSections(client);
		} catch (Throwable ignored) {
		}
	}

	private static void refreshSections(Minecraft client) {
		ClientLevel level = client.level;
		if (level == null) return;
		int radius = Math.max(2, client.options.getEffectiveRenderDistance() + 1);
		int centerX = 0;
		int centerZ = 0;
		if (client.player != null) {
			centerX = SectionPos.blockToSectionCoord((int) Math.floor(client.player.getX()));
			centerZ = SectionPos.blockToSectionCoord((int) Math.floor(client.player.getZ()));
		}
		// Sodium builds its own chunk meshes from LevelSlice instead of RenderSectionRegion;
		// route the rebuild through its public renderer API when that mod is present.
		if (refreshSodium(client, level, centerX, centerZ, radius)) return;
		level.setSectionRangeDirty(centerX - radius, level.getMinSectionY(), centerZ - radius,
				centerX + radius, level.getMaxSectionY(), centerZ + radius);
	}

	/** Schedules a visual rebuild of all loaded Sodium sections; no-op when Sodium is absent. */
	private static boolean refreshSodium(Minecraft client, ClientLevel level, int centerSectionX, int centerSectionZ, int radius) {
		try {
			Class<?> rendererClass = Class.forName("net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer");
			Object renderer = rendererClass.getMethod("instanceNullable").invoke(null);
			if (renderer == null) return false;
			int centerBlockX = centerSectionX << 4;
			int centerBlockZ = centerSectionZ << 4;
			int blockRadius = radius * 16 + 16;
			rendererClass.getMethod("scheduleRebuildForBlockArea",
					int.class, int.class, int.class, int.class, int.class, int.class, boolean.class)
					.invoke(renderer,
							centerBlockX - blockRadius, level.getMinY(), centerBlockZ - blockRadius,
							centerBlockX + blockRadius, level.getMaxY(), centerBlockZ + blockRadius,
							false);
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}

	// ---------- Persistence encoding ----------

	static String encodeCategory(Category c) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(c.id));
		appendField(sb, Waypoints.escape(c.name == null ? "" : c.name));
		appendField(sb, c.enabled ? "1" : "0");
		return sb.toString();
	}

	static Category decodeCategory(String payload) {
		if (payload == null || payload.isEmpty()) return null;
		List<String> parts = Waypoints.splitEscaped(payload);
		if (parts.size() < 3) return null;
		try {
			Category c = new Category();
			c.id = Integer.parseInt(parts.get(0).trim());
			if (c.id < 0) return null;
			c.name = Waypoints.unescape(parts.get(1));
			if (c.name.isBlank()) c.name = I18n.bcDefaultCategoryName() + " " + c.id;
			c.enabled = parseBool(parts.get(2), true);
			return c;
		} catch (Exception e) {
			return null;
		}
	}

	static String encodeRule(Rule r) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(r.id));
		appendField(sb, String.valueOf(r.categoryId));
		appendField(sb, Waypoints.escape(BlockCatalog.normalizeId(r.sourceBlock)));
		appendField(sb, Waypoints.escape(BlockCatalog.normalizeId(r.targetBlock)));
		appendField(sb, r.enabled ? "1" : "0");
		return sb.toString();
	}

	static Rule decodeRule(String payload) {
		if (payload == null || payload.isEmpty()) return null;
		List<String> parts = Waypoints.splitEscaped(payload);
		if (parts.size() < 5) return null;
		try {
			Rule r = new Rule();
			r.id = Integer.parseInt(parts.get(0).trim());
			r.categoryId = Integer.parseInt(parts.get(1).trim());
			if (r.id < 0 || r.categoryId < 0) return null;
			r.sourceBlock = BlockCatalog.normalizeId(Waypoints.unescape(parts.get(2)));
			r.targetBlock = BlockCatalog.normalizeId(Waypoints.unescape(parts.get(3)));
			r.enabled = parseBool(parts.get(4), true);
			return r;
		} catch (Exception e) {
			return null;
		}
	}

	static String encodePosition(PositionOverride p) {
		StringBuilder sb = new StringBuilder();
		appendField(sb, String.valueOf(p.id));
		appendField(sb, String.valueOf(p.categoryId));
		appendField(sb, String.valueOf(p.x));
		appendField(sb, String.valueOf(p.y));
		appendField(sb, String.valueOf(p.z));
		appendField(sb, Waypoints.escape(BlockCatalog.normalizeId(p.sourceBlock)));
		appendField(sb, Waypoints.escape(BlockCatalog.normalizeId(p.targetBlock)));
		appendField(sb, p.enabled ? "1" : "0");
		return sb.toString();
	}

	static PositionOverride decodePosition(String payload) {
		if (payload == null || payload.isEmpty()) return null;
		List<String> parts = Waypoints.splitEscaped(payload);
		if (parts.size() < 8) return null;
		try {
			PositionOverride p = new PositionOverride();
			p.id = Integer.parseInt(parts.get(0).trim());
			p.categoryId = Integer.parseInt(parts.get(1).trim());
			if (p.id < 0 || p.categoryId < 0) return null;
			p.x = clampCoord(Integer.parseInt(parts.get(2).trim()));
			p.y = clampCoord(Integer.parseInt(parts.get(3).trim()));
			p.z = clampCoord(Integer.parseInt(parts.get(4).trim()));
			p.sourceBlock = BlockCatalog.normalizeId(Waypoints.unescape(parts.get(5)));
			p.targetBlock = BlockCatalog.normalizeId(Waypoints.unescape(parts.get(6)));
			p.enabled = parseBool(parts.get(7), true);
			return p;
		} catch (Exception e) {
			return null;
		}
	}

	private static void appendField(StringBuilder sb, String value) {
		if (sb.length() > 0) sb.append('|');
		sb.append(value);
	}

	private static boolean parseBool(String raw, boolean def) {
		if (raw == null) return def;
		String s = raw.trim();
		return s.equalsIgnoreCase("1") || s.equalsIgnoreCase("true") || s.equalsIgnoreCase("yes") || s.equalsIgnoreCase("on");
	}

	private static int clampCoord(int v) {
		return Math.max(-MAX_COORD, Math.min(MAX_COORD, v));
	}

	static void setFileForTests(Path path) {
		file = path;
	}

	static Path fileForTests() {
		return file;
	}

	static Snapshot snapshotForTests() {
		return snapshot;
	}
}
