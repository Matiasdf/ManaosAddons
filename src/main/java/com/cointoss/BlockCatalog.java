package com.cointoss;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Lazy list of selectable Minecraft blocks for the Block Changer picker.
 * Purely client-side; it only reads the vanilla block registry.
 */
public final class BlockCatalog {
	public record Entry(Block block, String id, String displayName) {}

	private static List<Entry> all;
	private static List<Entry> allWithAir;
	private static final Map<String, Entry> BY_ID = new HashMap<>();
	private static Entry airEntry;
	private static String cachedQuery;
	private static boolean cachedWithAir;
	private static List<Entry> cachedResults = List.of();

	private BlockCatalog() {}

	private static Entry air() {
		if (airEntry == null) airEntry = new Entry(Blocks.AIR, "minecraft:air", "Air");
		return airEntry;
	}

	public static String label(Entry entry) {
		if (entry == null) return "";
		if (isAirId(entry.id())) return I18n.bcAir();
		return entry.displayName() == null ? entry.id() : entry.displayName();
	}

	public static synchronized void ensureBuilt() {
		if (all != null) return;
		List<Entry> list = new ArrayList<>();
		Map<String, Entry> byId = new HashMap<>();
		try {
			for (Block block : BuiltInRegistries.BLOCK) {
				try {
					if (block == null || block == Blocks.AIR) continue;
					// Water and lava are fluids without an item; keep them selectable too.
					if (!isFluidBlock(block)) {
						Item item = block.asItem();
						if (item == null || item == Items.AIR) continue;
					}
					Identifier key = BuiltInRegistries.BLOCK.getKey(block);
					if (key == null) continue;
					String id = key.toString();
					list.add(new Entry(block, id, block.getName().getString()));
				} catch (Throwable ignored) {
				}
			}
		} catch (Throwable ignored) {
		}
		list.sort(Comparator.comparing((Entry e) -> e.displayName() == null ? ""
				: e.displayName().toLowerCase(Locale.ROOT)).thenComparing(Entry::id));
		List<Entry> withAir = new ArrayList<>();
		withAir.add(air());
		withAir.addAll(list);
		for (Entry e : withAir) byId.put(e.id(), e);
		all = List.copyOf(list);
		allWithAir = List.copyOf(withAir);
		BY_ID.clear();
		BY_ID.putAll(byId);
		cachedQuery = null;
	}

	/** Filtered block list; the result is cached per query so rendering stays cheap. */
	public static List<Entry> filter(String rawQuery, boolean includeAir) {
		ensureBuilt();
		String query = rawQuery == null ? "" : rawQuery.trim().toLowerCase(Locale.ROOT);
		if (query.equals(cachedQuery) && includeAir == cachedWithAir) return cachedResults;
		List<Entry> source = includeAir ? allWithAir : all;
		List<Entry> out;
		if (query.isEmpty()) {
			out = source;
		} else {
			String[] tokens = query.split("\\s+");
			List<Entry> found = new ArrayList<>();
			for (Entry e : source) {
				String hay = (label(e) + " " + e.id()).toLowerCase(Locale.ROOT);
				boolean ok = true;
				for (String token : tokens) {
					if (!token.isEmpty() && !hay.contains(token)) {
						ok = false;
						break;
					}
				}
				if (ok) found.add(e);
			}
			out = found.size() == source.size() ? source : List.copyOf(found);
		}
		cachedQuery = query;
		cachedWithAir = includeAir;
		cachedResults = out;
		return out;
	}

	public static String normalizeId(String raw) {
		if (raw == null) return "";
		String s = raw.trim().toLowerCase(Locale.ROOT);
		if (s.isEmpty()) return "";
		if (!s.contains(":")) s = "minecraft:" + s;
		if (s.length() > 160) s = s.substring(0, 160);
		return s;
	}

	public static boolean isAirId(String id) {
		if (id == null) return false;
		String s = id.trim().toLowerCase(Locale.ROOT);
		return s.equals("minecraft:air") || s.equals("air");
	}

	private static boolean isFluidBlock(Block block) {
		return block == Blocks.WATER || block == Blocks.LAVA;
	}

	public static boolean isFluidId(String id) {
		String norm = normalizeId(id);
		return norm.equals("minecraft:water") || norm.equals("minecraft:lava");
	}

	public static Block blockById(String id) {
		String norm = normalizeId(id);
		if (norm.isEmpty()) return null;
		try {
			Identifier key = Identifier.tryParse(norm);
			if (key == null) return null;
			return BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
		} catch (Throwable ignored) {
			return null;
		}
	}

	public static String idOf(Block block) {
		if (block == null) return "";
		try {
			Identifier key = BuiltInRegistries.BLOCK.getKey(block);
			return key == null ? "" : key.toString();
		} catch (Throwable ignored) {
			return "";
		}
	}

	public static String displayName(String id) {
		String norm = normalizeId(id);
		if (norm.isEmpty()) return "";
		if (isAirId(norm)) return I18n.bcAir();
		Entry e = BY_ID.get(norm);
		if (e != null) return label(e);
		Block block = blockById(norm);
		if (block == null) return norm;
		try {
			return block.getName().getString();
		} catch (Throwable ignored) {
			return norm;
		}
	}
}
