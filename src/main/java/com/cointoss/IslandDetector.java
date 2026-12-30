package com.cointoss;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerScoreEntry;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Detects the current SkyBlock island using the sidebar scoreboard
 * ({@code Location: ...}) confirmed by the biome/dimension.
 *
 * <p>Sub-zones of the Crimson Isle (the Nether island) such as Stronghold,
 * Forgotten Skull or The Wasteland are grouped under the base island
 * {@code Crimson Isle}, because the scoreboard location changes between them.
 */
public final class IslandDetector {
	public static final String CRIMSON_ISLE = "Crimson Isle";
	public static final String UNKNOWN_ISLAND = "Unknown";

	/** Known Crimson Isle sub-zones (lower-case) that must be grouped into the base island. */
	private static final Set<String> CRIMSON_SUBZONES = Set.of(
			"crimson isle",
			"stronghold",
			"forgotten skull",
			"the wasteland",
			"wasteland",
			"dragontail",
			"scarleton",
			"mage outpost",
			"barbarian outpost",
			"the dojo",
			"dojo",
			"kuudra",
			"kuudra's hollow",
			"kuudras hollow",
			"the docks",
			"burning desert",
			"blazing fortress",
			"smoldering tomb",
			"the bastion",
			"abandoned camp",
			"crimson fields"
	);

	private static final Pattern FORMATTING = Pattern.compile("\u00A7[0-9A-Fa-fK-ORk-or]");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	public record Info(String baseIsland, String rawLocation, String biome) {
		public boolean known() {
			return baseIsland != null && !baseIsland.isBlank() && !UNKNOWN_ISLAND.equalsIgnoreCase(baseIsland);
		}
	}

	private IslandDetector() {}

	/** Detects the current island, or returns an info with {@code null}/unknown fields when not in a world. */
	public static Info detect(Minecraft client) {
		if (client == null || client.level == null || client.player == null) {
			return new Info(null, null, null);
		}
		String dimensionPath = "";
		String biomePath = "";
		try {
			if (client.level.dimension() != null && client.level.dimension().identifier() != null) {
				dimensionPath = client.level.dimension().identifier().getPath();
			}
		} catch (Throwable ignored) {
		}
		try {
			BlockPos pos = client.player.blockPosition();
			Holder<Biome> holder = client.level.getBiome(pos);
			if (holder != null) {
				Optional<ResourceKey<Biome>> key = holder.unwrapKey();
				if (key.isPresent() && key.get().identifier() != null) {
					biomePath = key.get().identifier().getPath();
				}
			}
		} catch (Throwable ignored) {
		}
		String location = sidebarLocation(client);
		String base = baseIslandFrom(location, dimensionPath, biomePath);
		return new Info(base, location, biomePath);
	}

	/** Pure grouping/normalization helper (offline-testable). */
	static String baseIslandFrom(String rawLocation, String dimensionPath, String biomePath) {
		String loc = sanitizeLocation(rawLocation);
		String dim = dimensionPath == null ? "" : dimensionPath.toLowerCase(Locale.ROOT);
		String bio = biomePath == null ? "" : biomePath.toLowerCase(Locale.ROOT);
		boolean nether = dim.contains("nether")
				|| bio.equals("crimson_forest")
				|| bio.equals("warped_forest")
				|| bio.equals("soul_sand_valley")
				|| bio.equals("nether_wastes")
				|| bio.equals("basalt_deltas")
				|| bio.contains("crimson_isle")
				|| bio.contains("crimsonisle");
		if (loc != null && !loc.isEmpty()) {
			String lower = loc.toLowerCase(Locale.ROOT);
			if (nether || CRIMSON_SUBZONES.contains(lower)) {
				return CRIMSON_ISLE;
			}
			return loc;
		}
		if (nether) return CRIMSON_ISLE;
		String pretty = prettifyBiome(bio);
		return pretty.isEmpty() ? UNKNOWN_ISLAND : pretty;
	}

	static String sanitizeLocation(String raw) {
		if (raw == null) return null;
		String s = FORMATTING.matcher(raw).replaceAll("");
		s = SPACES.matcher(s).replaceAll(" ").trim();
		if (s.isEmpty()) return null;
		// Strip leading decorative glyphs/spaces ("⏣ Crimson Isle" => "Crimson Isle").
		int start = 0;
		while (start < s.length()) {
			int cp = s.codePointAt(start);
			if (Character.isLetterOrDigit(cp)) break;
			start += Character.charCount(cp);
		}
		s = s.substring(start).trim();
		s = SPACES.matcher(s).replaceAll(" ");
		// Some scoreboards append extra info separated by " | " or " - "; keep only the name part.
		int cut = s.indexOf(" | ");
		if (cut > 0) s = s.substring(0, cut).trim();
		return s.isEmpty() ? null : s;
	}

	private static String prettifyBiome(String biomePath) {
		if (biomePath == null || biomePath.isBlank()) return "";
		String s = biomePath.toLowerCase(Locale.ROOT).replace('_', ' ').trim();
		StringBuilder out = new StringBuilder();
		for (String word : s.split(" +")) {
			if (word.isEmpty()) continue;
			if (out.length() > 0) out.append(' ');
			out.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
		}
		return out.toString();
	}

	/** Reads the sidebar scoreboard and extracts the text after the {@code Location:} label. */
	static String sidebarLocation(Minecraft client) {
		if (client == null || client.level == null) return null;
		try {
			Scoreboard scoreboard = client.level.getScoreboard();
			if (scoreboard == null) return null;
			Objective objective = scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
			if (objective == null) return null;
			String fromTitle = extractLocationFromText(componentText(objective.getDisplayName()));
			if (fromTitle != null) return fromTitle;
			fromTitle = extractLocationFromText(componentText(objective.getFormattedDisplayName()));
			if (fromTitle != null) return fromTitle;
			for (PlayerScoreEntry entry : scoreboard.listPlayerScores(objective)) {
				if (entry == null || entry.isHidden()) continue;
				String owner = entry.owner() == null ? "" : entry.owner();
				PlayerTeam team = entry.owner() == null ? null : scoreboard.getPlayerTeam(entry.owner());
				String prefix = team == null ? "" : componentText(team.getPlayerPrefix());
				String suffix = team == null ? "" : componentText(team.getPlayerSuffix());
				List<String> candidates = new ArrayList<>(6);
				candidates.add(componentText(entry.display()));
				candidates.add(componentText(entry.ownerName()));
				candidates.add(prefix + owner + suffix);
				candidates.add(prefix + owner);
				candidates.add(owner + suffix);
				candidates.add(owner);
				for (String candidate : candidates) {
					String loc = extractLocationFromText(candidate);
					if (loc != null) return loc;
				}
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static String componentText(Component component) {
		if (component == null) return "";
		try {
			return component.getString();
		} catch (Throwable ignored) {
			return "";
		}
	}

	/** Extracts the value following a {@code Location:} label, case-insensitive. */
	static String extractLocationFromText(String text) {
		if (text == null || text.isEmpty()) return null;
		String clean = FORMATTING.matcher(text).replaceAll("");
		String lower = clean.toLowerCase(Locale.ROOT);
		int idx = lower.indexOf("location:");
		if (idx < 0) return null;
		String value = clean.substring(idx + "location:".length()).trim();
		if (value.isEmpty()) return null;
		String sanitized = sanitizeLocation(value);
		return sanitized == null || sanitized.isEmpty() ? null : sanitized;
	}
}
