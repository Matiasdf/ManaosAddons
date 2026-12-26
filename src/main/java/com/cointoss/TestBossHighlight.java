package com.cointoss;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Pattern;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * TEST tab helper. Draws world-space circle + pillar waypoints (no box, no
 * text) at ground level using the 26.2 gizmo system through
 * {@code LevelRenderEvents.BEFORE_GIZMOS}.
 *
 * <ul>
 * <li>Red (boss spawn): a burst of {@code minecraft:witch} particles or four
 * rapid {@code entity.wither.spawn} sounds snap to the ground under the
 * detection point. After a red boss-spawn waypoint is detected, no other red
 * waypoint is detected for the next 20 seconds.</li>
 * <li>Green (flying Inferno Demonlord): after the boss spawn chat or
 * {@code {player}'s SLAYER BOSS}, a live blaze named SPIRIT (and not ASHEN)
 * hovering above solid ground marks the ground directly below the entity's
 * exact center.</li>
 * <li>Mobs/entities named Corrupted or Totem of Corruption never produce a
 * waypoint.</li>
 * </ul>
 */
public final class TestBossHighlight {
	/** Window in which a live SPIRIT blaze belongs to the announced boss. */
	private static final long BOSS_WINDOW_MS = 300_000L;
	/** After adding a red spawn waypoint, ignore any new red waypoint for 20s. */
	private static final long RED_SPAWN_COOLDOWN_MS = 20_000L;
	/** Rolling window for the 4 wither spawn sounds. */
	private static final long WITHER_SOUND_WINDOW_MS = 3000L;
	private static final int WITHER_SOUND_COUNT = 4;
	/** After the 4th sound, wait this long for the mob death to be reported. */
	private static final long WITHER_PENDING_MS = 2000L;
	/** Stop tracking a mob that was hit but never died (e.g. despawned). */
	private static final long ATTACK_TRACK_TTL_MS = 300_000L;
	private static final double SPIRIT_SEARCH_RANGE = 48.0;
	private static final int GROUND_SCAN_DEPTH = 64;

	/** A "lot" of witch particles clustered around the boss spawn point. */
	private static final long WITCH_BURST_WINDOW_MS = 2500L;
	private static final int WITCH_BURST_THRESHOLD = 20;
	private static final double WITCH_CLUSTER_RADIUS = 8.0;
	private static final double WITCH_CLUSTER_RADIUS_SQR = WITCH_CLUSTER_RADIUS * WITCH_CLUSTER_RADIUS;
	private static final int MAX_WITCH_BATCHES = 64;
	private static final double IGNORED_ENTITY_RADIUS = 3.0;
	private static final double IGNORED_ENTITY_RADIUS_SQR = IGNORED_ENTITY_RADIUS * IGNORED_ENTITY_RADIUS;
	private static final double IGNORED_ENTITY_VERTICAL = 4.0;
	private static final int MAX_MARKERS = 64;

	private static final int COLOR_RED = 0xFFFF3B30;
	private static final int COLOR_GREEN = 0xFF35E06A;

	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-or]");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");

	private static final Object LOCK = new Object();
	private static final Map<Integer, TrackedAttack> attackedMobs = new ConcurrentHashMap<>();
	private static final List<Marker> activeMarkers = new CopyOnWriteArrayList<>();
	private static final List<Long> witherSounds = new ArrayList<>();
	private static final List<WitchBatch> witchBatches = new ArrayList<>();

	private static volatile LastKill lastKill;
	private static volatile long bossWindowUntilMs = 0L;
	private static volatile boolean spiritWaypointPlaced = false;
	private static volatile long pendingWitherUntilMs = 0L;
	private static volatile long redSpawnCooldownUntilMs = 0L;

	private TestBossHighlight() {}

	/** Snapshot of the last mob killed by the local player. */
	record LastKill(Vec3 pos, String name, ResourceKey<Level> dimension, long killedAtMs) {}

	private record Marker(Vec3 pos, ResourceKey<Level> dimension, int color, long expiresAtMs) {}

	private record TrackedAttack(ClientLevel level, long attackedAtMs) {}

	private record WitchBatch(double x, double y, double z, int count, long atMs) {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			try {
				if (overlay || message == null) return;
				onChatMessage(message.getString());
			} catch (Throwable ignored) {
			}
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			try {
				onAttack(player, level, entity);
			} catch (Throwable ignored) {
			}
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> {
			try {
				onEntityUnload(entity, level);
			} catch (Throwable ignored) {
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			try {
				onClientTick(client);
			} catch (Throwable ignored) {
			}
		});
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			try {
				clearAll();
			} catch (Throwable ignored) {
			}
		});
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			try {
				if (client != null && client.getSoundManager() != null) {
					client.getSoundManager().addListener((sound, soundEvent, volume) -> {
						try {
							onSound(sound, soundEvent, volume);
						} catch (Throwable ignored) {
						}
					});
				}
			} catch (Throwable ignored) {
			}
		});
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> {
			try {
				renderMarkers();
			} catch (Throwable ignored) {
			}
		});
	}

	private static void onAttack(net.minecraft.world.entity.player.Player player,
			Level level, Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || player == null || player != mc.player) return;
		if (!(level instanceof ClientLevel clientLevel)) return;
		if (!(entity instanceof Mob mob)) return;
		if (!mob.isAlive() || mob.isDeadOrDying()) return;
		String name = cleanName(mob);
		if (isIgnoredName(name)) return;
		attackedMobs.put(mob.getId(), new TrackedAttack(clientLevel, System.currentTimeMillis()));
	}

	private static void onEntityUnload(Entity entity, ClientLevel level) {
		if (!(entity instanceof Mob mob)) return;
		TrackedAttack tracked = attackedMobs.remove(entity.getId());
		if (tracked == null || tracked.level() != level) return;
		if (mob.isDeadOrDying()) {
			recordKill(mob, level, System.currentTimeMillis());
		}
	}

	/**
	 * Called from the particle packet mixin on the client main thread. Counts
	 * nearby {@code minecraft:witch} particle batches and places the red
	 * boss-spawn waypoint on the ground under a large burst.
	 */
	public static void onParticlePacket(ClientboundLevelParticlesPacket packet) {
		try {
			if (packet == null || !Config.testWaypointsEnabled) return;
			Minecraft mc = Minecraft.getInstance();
			ClientLevel level = mc == null ? null : mc.level;
			if (level == null || mc.player == null) return;
			if (!isWitchParticle(packet.getParticle())) return;
			double x = packet.getX();
			double y = packet.getY();
			double z = packet.getZ();
			if (!isFinite(x) || !isFinite(y) || !isFinite(z)) return;
			int count = Math.max(1, packet.getCount());
			long now = System.currentTimeMillis();
			synchronized (LOCK) {
				if (now < redSpawnCooldownUntilMs) return;
				pruneWitchBatches(now);
				witchBatches.add(new WitchBatch(x, y, z, count, now));
				while (witchBatches.size() > MAX_WITCH_BATCHES) {
					witchBatches.remove(0);
				}
				int total = 0;
				double sumX = 0.0;
				double sumY = 0.0;
				double sumZ = 0.0;
				for (WitchBatch batch : witchBatches) {
					double dx = batch.x() - x;
					double dy = batch.y() - y;
					double dz = batch.z() - z;
					if (dx * dx + dy * dy + dz * dz > WITCH_CLUSTER_RADIUS_SQR) continue;
					total += batch.count();
					sumX += batch.x() * batch.count();
					sumY += batch.y() * batch.count();
					sumZ += batch.z() * batch.count();
				}
				if (total >= WITCH_BURST_THRESHOLD) {
					Vec3 center = new Vec3(sumX / total, sumY / total, sumZ / total);
					witchBatches.clear();
					if (hasIgnoredEntityNear(level, center)) return;
					tryAddRedSpawnMarker(level, center, now);
				}
			}
		} catch (Throwable ignored) {
		}
	}

	private static void onSound(SoundInstance sound, WeighedSoundEvents soundEvent, float volume) {
		if (sound == null || !Config.testWaypointsEnabled) return;
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc == null ? null : mc.level;
		if (level == null || mc.player == null) return;
		if (!isWitherSpawnSound(sound, soundEvent)) return;
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			if (now < redSpawnCooldownUntilMs) {
				witherSounds.clear();
				return;
			}
			pruneOld(witherSounds, now, WITHER_SOUND_WINDOW_MS);
			witherSounds.add(now);
			if (witherSounds.size() >= WITHER_SOUND_COUNT) {
				long seqStart = witherSounds.get(0);
				witherSounds.clear();
				handleWitherSequence(level, seqStart, now);
			}
		}
	}

	private static void pruneOld(List<Long> times, long now, long windowMs) {
		Iterator<Long> it = times.iterator();
		while (it.hasNext()) {
			long t = it.next();
			long elapsed = now - t;
			if (elapsed >= 0L && elapsed > windowMs) it.remove();
		}
	}

	private static void pruneWitchBatches(long now) {
		Iterator<WitchBatch> it = witchBatches.iterator();
		while (it.hasNext()) {
			long elapsed = now - it.next().atMs();
			if (elapsed < 0L || elapsed > WITCH_BURST_WINDOW_MS) it.remove();
		}
	}

	private static void handleWitherSequence(ClientLevel level, long seqStart, long now) {
		// Caller holds LOCK.
		LastKill killed = lastKill;
		if (killed != null && !isIgnoredName(killed.name()) && killed.killedAtMs() >= seqStart - 250L) {
			pendingWitherUntilMs = 0L;
			tryAddRedSpawnMarker(level, killed.pos(), now);
			return;
		}
		pendingWitherUntilMs = now + WITHER_PENDING_MS;
	}

	private static void onClientTick(Minecraft client) {
		if (client == null) return;
		long now = System.currentTimeMillis();
		ClientLevel level = client.level;
		if (level == null || client.player == null) {
			clearAll();
			return;
		}
		if (!Config.testWaypointsEnabled) {
			attackedMobs.clear();
			synchronized (LOCK) {
				clearTransient();
			}
			return;
		}
		if (!attackedMobs.isEmpty()) {
			Iterator<Map.Entry<Integer, TrackedAttack>> it = attackedMobs.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<Integer, TrackedAttack> entry = it.next();
				TrackedAttack tracked = entry.getValue();
				if (tracked == null || tracked.level() != level
						|| now - tracked.attackedAtMs() > ATTACK_TRACK_TTL_MS) {
					it.remove();
					continue;
				}
				Entity entity = level.getEntity(entry.getKey());
				if (entity == null) {
					it.remove();
					continue;
				}
				if (entity instanceof Mob mob && mob.isDeadOrDying()) {
					it.remove();
					recordKill(mob, level, now);
				} else if (entity.isRemoved() || !entity.isAlive()) {
					it.remove();
				}
			}
		}
		scanSpiritBlaze(client, level, now);
		expirePending(now);
		removeExpiredMarkers(now);
	}

	/**
	 * While the boss window is active, looks for a live blaze named with SPIRIT
	 * (and not ASHEN). When found, marks the ground directly under the entity's
	 * center in green.
	 */
	private static void scanSpiritBlaze(Minecraft client, ClientLevel level, long now) {
		long bossUntil = bossWindowUntilMs;
		if (bossUntil <= 0L || now > bossUntil || spiritWaypointPlaced) return;
		Vec3 ground = findSpiritBlazeGround(level, client.player);
		if (ground == null) return;
		synchronized (LOCK) {
			if (spiritWaypointPlaced || now > bossWindowUntilMs || !Config.testWaypointsEnabled) return;
			spiritWaypointPlaced = true;
			addMarker(ground, level.dimension(), COLOR_GREEN, Config.testGreenDurationSeconds, now);
		}
	}

	private static void expirePending(long now) {
		synchronized (LOCK) {
			if (pendingWitherUntilMs > 0L && now > pendingWitherUntilMs) pendingWitherUntilMs = 0L;
			if (redSpawnCooldownUntilMs > 0L && now >= redSpawnCooldownUntilMs) redSpawnCooldownUntilMs = 0L;
			if (bossWindowUntilMs > 0L && now > bossWindowUntilMs) {
				bossWindowUntilMs = 0L;
				spiritWaypointPlaced = false;
			}
		}
	}

	private static void recordKill(Mob mob, ClientLevel level, long now) {
		Vec3 pos = mob.position();
		String name = cleanName(mob);
		if (isIgnoredName(name)) return;
		lastKill = new LastKill(pos, name, level.dimension(), now);
		if (!Config.testWaypointsEnabled) return;

		synchronized (LOCK) {
			long pending = pendingWitherUntilMs;
			if (pending > 0L && now <= pending) {
				pendingWitherUntilMs = 0L;
				tryAddRedSpawnMarker(level, pos, now);
			}
		}
	}

	static void onChatMessage(String raw) {
		if (!Config.testWaypointsEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		if (plain.isEmpty()) return;
		boolean spawnAnnouncement = plain.contains("slayer boss")
				&& plain.contains("inferno demonlord")
				&& plain.contains("spawn");
		boolean ownerAnnouncement = plain.contains("'s slayer boss")
				|| plain.contains("\u2019s slayer boss")
				|| plain.contains("`s slayer boss")
				|| plain.contains("\u00B4s slayer boss");
		if (!spawnAnnouncement && !ownerAnnouncement) return;
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			bossWindowUntilMs = now + BOSS_WINDOW_MS;
			spiritWaypointPlaced = false;
		}
	}

	/**
	 * Adds a red boss-spawn waypoint snapped to the ground under {@code rawPos}.
	 * Enforces the 20-second red-spawn cooldown. Caller may hold LOCK (reentrant).
	 */
	private static boolean tryAddRedSpawnMarker(ClientLevel level, Vec3 rawPos, long now) {
		synchronized (LOCK) {
			if (level == null || rawPos == null) return false;
			if (now < redSpawnCooldownUntilMs) return false;
			Vec3 ground = groundBelow(level, rawPos.x, rawPos.y, rawPos.z);
			if (ground == null) return false;
			redSpawnCooldownUntilMs = now + RED_SPAWN_COOLDOWN_MS;
			addMarker(ground, level.dimension(), COLOR_RED, Config.testHighlightDurationSeconds, now);
			return true;
		}
	}

	private static void addMarker(Vec3 pos, ResourceKey<Level> dimension, int color,
			int durationSeconds, long now) {
		try {
			if (pos == null || dimension == null) return;
			if (!isFinite(pos.x) || !isFinite(pos.y) || !isFinite(pos.z)) return;
			long durationMs = Math.max(1, Math.min(5, durationSeconds)) * 1000L;
			activeMarkers.add(new Marker(pos, dimension, color, now + durationMs));
			while (activeMarkers.size() > MAX_MARKERS) {
				activeMarkers.remove(0);
			}
		} catch (Throwable ignored) {
		}
	}

	/** Manual "Probar" button: show a red waypoint at the last killed mob. */
	public static boolean triggerManual() {
		try {
			LastKill killed = lastKill;
			if (killed == null || isIgnoredName(killed.name())) return false;
			Minecraft mc = Minecraft.getInstance();
			ClientLevel level = mc == null ? null : mc.level;
			if (level == null || !level.dimension().equals(killed.dimension())) return false;
			Vec3 ground = groundBelow(level, killed.pos().x, killed.pos().y, killed.pos().z);
			if (ground == null) return false;
			addMarker(ground, level.dimension(), COLOR_RED,
					Config.testHighlightDurationSeconds, System.currentTimeMillis());
			return true;
		} catch (Throwable ignored) {
			return false;
		}
	}

	/** Clears active waypoints and pending detections, keeping the last mob. */
	public static void clearHighlight() {
		synchronized (LOCK) {
			clearTransient();
		}
	}

	/** Clears active waypoints, detected kills and the last killed mob. */
	public static void clearAll() {
		synchronized (LOCK) {
			clearTransient();
		}
		attackedMobs.clear();
		lastKill = null;
	}

	private static void clearTransient() {
		activeMarkers.clear();
		witherSounds.clear();
		witchBatches.clear();
		pendingWitherUntilMs = 0L;
		redSpawnCooldownUntilMs = 0L;
		bossWindowUntilMs = 0L;
		spiritWaypointPlaced = false;
	}

	static LastKill lastKilled() {
		return lastKill;
	}

	static long highlightRemainingMs() {
		try {
			long now = System.currentTimeMillis();
			removeExpiredMarkers(now);
			long max = 0L;
			for (Marker marker : activeMarkers) {
				if (marker == null) continue;
				long remaining = marker.expiresAtMs() - now;
				if (remaining > max) max = remaining;
			}
			return max;
		} catch (Throwable ignored) {
			return 0L;
		}
	}

	private static void removeExpiredMarkers(long now) {
		// CopyOnWriteArrayList iterators do not support Iterator.remove(), so use
		// removeIf (this was the source of the previous random crash).
		activeMarkers.removeIf(marker -> marker == null || now >= marker.expiresAtMs());
	}

	private static Vec3 findSpiritBlazeGround(ClientLevel level, Entity player) {
		if (player == null) return null;
		double bestDist = SPIRIT_SEARCH_RANGE * SPIRIT_SEARCH_RANGE;
		Blaze best = null;
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof Blaze blaze)) continue;
			if (!blaze.isAlive() || blaze.isDeadOrDying()) continue;
			String name = cleanName(blaze);
			if (isIgnoredName(name)) continue;
			String lower = name.toLowerCase(Locale.ROOT);
			if (lower.isEmpty() || !lower.contains("spirit") || lower.contains("ashen")) continue;
			double dist = blaze.distanceToSqr(player);
			if (dist <= bestDist) {
				bestDist = dist;
				best = blaze;
			}
		}
		if (best == null) return null;
		// Use the exact entity center X/Z (not the ground block center) so the
		// waypoint sits as close as possible to the center of the flying blaze.
		return groundBelow(level, best.getX(), best.getY(), best.getZ());
	}

	/**
	 * Finds the top surface of the first solid ground block at or below the
	 * column at {@code (x, y, z)} and returns the exact X/Z center on that
	 * ground surface. Returns null if no ground is found in range.
	 */
	private static Vec3 groundBelow(ClientLevel level, double x, double y, double z) {
		try {
			if (level == null || !isFinite(x) || !isFinite(y) || !isFinite(z)) return null;
			BlockPos base = BlockPos.containing(x, y, z);
			for (int dy = 0; dy <= GROUND_SCAN_DEPTH; dy++) {
				BlockPos ground = base.below(dy);
				if (isSolidGround(level, ground)) {
					return new Vec3(x, ground.getY() + 1.0, z);
				}
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static boolean isSolidGround(ClientLevel level, BlockPos pos) {
		try {
			var state = level.getBlockState(pos);
			return state != null && !state.isAir() && (state.isSolid() || state.isSolidRender());
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static boolean hasIgnoredEntityNear(ClientLevel level, Vec3 point) {
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (entity == null) continue;
				String name = cleanName(entity);
				if (!isIgnoredName(name)) continue;
				double dx = entity.getX() - point.x;
				double dy = entity.getY() - point.y;
				double dz = entity.getZ() - point.z;
				if (dx * dx + dz * dz <= IGNORED_ENTITY_RADIUS_SQR && Math.abs(dy) <= IGNORED_ENTITY_VERTICAL) {
					return true;
				}
			}
		} catch (Throwable ignored) {
		}
		return false;
	}

	/** Called from {@code LevelRenderEvents.BEFORE_GIZMOS} while the gizmo collector is active. */
	private static void renderMarkers() {
		if (!Config.testWaypointsEnabled || activeMarkers.isEmpty()) return;
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc == null ? null : mc.level;
		if (level == null) return;
		long now = System.currentTimeMillis();
		int sizePercent = Math.max(10, Math.min(50, Config.testHighlightSizePercent));
		double scale = sizePercent / 100.0;
		double radius = 3.0 * scale;
		double pillarHeight = 6.0 * scale;
		ResourceKey<Level> dimension = level.dimension();
		for (Marker marker : activeMarkers) {
			if (marker == null || now >= marker.expiresAtMs()) continue;
			if (marker.dimension() == null || !dimension.equals(marker.dimension())) continue;
			Vec3 base = marker.pos();
			if (base == null || !isFinite(base.x) || !isFinite(base.y) || !isFinite(base.z)) continue;
			int color = marker.color();
			Vec3 surface = new Vec3(base.x, base.y + 0.04, base.z);
			Gizmos.circle(surface, (float) radius, GizmoStyle.stroke(color, 3.5f)).setAlwaysOnTop();
			Gizmos.line(surface, surface.add(0.0, pillarHeight, 0.0), color, 3.0f).setAlwaysOnTop();
		}
	}

	private static boolean isIgnoredName(String name) {
		if (name == null || name.isEmpty()) return false;
		String lower = stripFormatting(name).toLowerCase(Locale.ROOT);
		return lower.contains("corrupted") || lower.contains("totem of corruption");
	}

	private static boolean isWitchParticle(ParticleOptions options) {
		try {
			if (options == null) return false;
			ParticleType<?> type = options.getType();
			if (type == null) return false;
			if (type == ParticleTypes.WITCH) return true;
			Identifier key = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
			return key != null && "minecraft".equals(key.getNamespace()) && "witch".equals(key.getPath());
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static String cleanName(Entity entity) {
		try {
			if (entity == null || entity.getName() == null) return "";
			String name = stripFormatting(entity.getName().getString()).trim();
			return name.length() > 64 ? name.substring(0, 63) + "..." : name;
		} catch (Throwable ignored) {
			return "";
		}
	}

	private static boolean isWitherSpawnSound(SoundInstance sound, WeighedSoundEvents soundEvent) {
		for (String value : soundStrings(sound, soundEvent)) {
			String n = normalizeSound(value);
			if (n.contains("entity.wither.spawn") || n.endsWith("wither.spawn")) return true;
		}
		return false;
	}

	private static List<String> soundStrings(SoundInstance sound, WeighedSoundEvents soundEvent) {
		List<String> out = new ArrayList<>();
		try {
			if (sound.getIdentifier() != null) out.add(sound.getIdentifier().toString());
		} catch (Throwable ignored) {
		}
		try {
			Sound resolved = sound.getSound();
			if (resolved != null) {
				if (resolved.getLocation() != null) out.add(resolved.getLocation().toString());
				if (resolved.getPath() != null) out.add(resolved.getPath().toString());
			}
		} catch (Throwable ignored) {
		}
		try {
			if (soundEvent != null) {
				Sound resolved = soundEvent.getSound(SoundInstance.createUnseededRandom());
				if (resolved != null) {
					if (resolved.getLocation() != null) out.add(resolved.getLocation().toString());
					if (resolved.getPath() != null) out.add(resolved.getPath().toString());
				}
			}
		} catch (Throwable ignored) {
		}
		return out;
	}

	private static String normalizeSound(String value) {
		if (value == null) return "";
		return value.toLowerCase(Locale.ROOT)
				.replace(':', '.')
				.replace('/', '.')
				.replace('\\', '.')
				.replace(' ', '.');
	}

	private static boolean isFinite(double value) {
		return Double.isFinite(value);
	}

	private static String stripFormatting(String value) {
		if (value == null) return "";
		String noCodes = FORMATTING_CODE.matcher(value).replaceAll("").replace('\u00A0', ' ');
		return WHITESPACE.matcher(noCodes).replaceAll(" ").trim();
	}
}
