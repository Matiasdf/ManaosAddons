package com.cointoss;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * TEST tab helper. Draws world-space circle + pillar waypoints (no box, no
 * text) through {@code LevelRenderEvents.BEFORE_GIZMOS}.
 *
 * <ul>
 * <li>Red (boss spawn): a burst of many {@code minecraft:witch} particles
 * together with several rapid {@code entity.wither.spawn} sounds marks the
 * ground under the spawn point. After adding a red boss-spawn waypoint, no new
 * red boss-spawn waypoint is detected for 20 s.</li>
 * <li>Green (boss health): the health hologram is parsed from lines such as
 * {@code [Lv825] INF Inferno Demonlord IV 144.9M/150M❤}. The green waypoint is
 * placed on the ground under the boss center as soon as its current health is
 * below 100M, and a second one when it is below 50M.</li>
 * <li>Mobs/entities named Corrupted or Totem of Corruption never produce a
 * waypoint.</li>
 * </ul>
 */
public final class TestBossHighlight {
	/** Window in which the boss health is tracked after a spawn cue. */
	private static final long BOSS_WINDOW_MS = 900_000L;
	/** After adding a red spawn waypoint, ignore any new red spawn for 20 s. */
	private static final long RED_SPAWN_COOLDOWN_MS = 20_000L;
	/** Shared rolling window for the wither sounds and witch particle burst. */
	private static final long RED_SIGNAL_WINDOW_MS = 5000L;
	private static final int WITHER_SOUND_COUNT = 4;
	private static final long GREEN_HEALTH_100M = 100_000_000L;
	private static final long GREEN_HEALTH_50M = 50_000_000L;
	/** Delay between searches when no live boss is currently tracked. */
	private static final long BOSS_SEARCH_INTERVAL_MS = 500L;
	/** Stop tracking a mob that was hit but never died (e.g. despawned). */
	private static final long ATTACK_TRACK_TTL_MS = 300_000L;
	private static final double BOSS_SEARCH_RANGE = 64.0;
	private static final double BOSS_SEARCH_RANGE_SQR = BOSS_SEARCH_RANGE * BOSS_SEARCH_RANGE;
	private static final double BOSS_VERTICAL_RANGE = 128.0;
	private static final double LABEL_HORIZONTAL_RADIUS = 10.0;
	private static final double LABEL_HORIZONTAL_SQR = LABEL_HORIZONTAL_RADIUS * LABEL_HORIZONTAL_RADIUS;
	private static final double LABEL_MIN_DY = -3.0;
	private static final double LABEL_MAX_DY = 16.0;
	private static final long LAST_BOSS_CENTER_MAX_AGE_MS = 5000L;
	private static final int GROUND_SCAN_DEPTH = 64;

	/** A "lot" of witch particles clustered around the boss spawn point. */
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

	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-orx]");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");
	private static final Pattern NUMBER_UNIT = Pattern.compile("([0-9][0-9.,]*)\\s*([kKmMbB])?");
	private static final Pattern HEALTH_FRACTION = Pattern.compile(
			"([0-9][0-9.,]*)\\s*([kKmMbB])?\\s*/\\s*([0-9][0-9.,]*)\\s*([kKmMbB])?");

	private static final Object LOCK = new Object();
	private static final Map<Integer, TrackedAttack> attackedMobs = new ConcurrentHashMap<>();
	private static final List<Marker> activeMarkers = new CopyOnWriteArrayList<>();
	private static final List<WitherSound> witherSounds = new ArrayList<>();
	private static final List<WitchBatch> witchBatches = new ArrayList<>();

	private static volatile LastKill lastKill;
	private static volatile long redSpawnCooldownUntilMs = 0L;

	// Boss / green health-phase state.
	private static volatile long bossWindowUntilMs = 0L;
	private static volatile long lastBossSearchAtMs = 0L;
	private static volatile UUID bossUuid;
	private static volatile int bossEntityId = -1;
	private static volatile Vec3 lastBossCenter;
	private static volatile long lastBossCenterAtMs = 0L;
	private static volatile boolean green100Triggered = false;
	private static volatile boolean green50Triggered = false;

	private TestBossHighlight() {}

	/** Snapshot of the last mob killed by the local player. */
	record LastKill(Vec3 pos, String name, ResourceKey<Level> dimension, long killedAtMs) {}

	private record Marker(Vec3 pos, ResourceKey<Level> dimension, int color, long expiresAtMs) {}

	private record TrackedAttack(ClientLevel level, long attackedAtMs) {}

	private record WitchBatch(double x, double y, double z, int count, long atMs) {}

	private record WitherSound(long atMs, Vec3 pos) {}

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

	private static void onAttack(Player player, Level level, Entity entity) {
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
	 * Called from the particle packet mixin on the client main thread. Records
	 * nearby {@code minecraft:witch} particle batches and places the red
	 * boss-spawn waypoint when a large burst coincides with several wither
	 * spawn sounds inside the shared signal window.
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
				tryTriggerRedSpawn(level, now);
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
		Vec3 pos = soundPosition(sound);
		synchronized (LOCK) {
			if (now < redSpawnCooldownUntilMs) {
				witherSounds.clear();
				return;
			}
			pruneWitherSounds(now);
			witherSounds.add(new WitherSound(now, pos));
			while (witherSounds.size() > 16) {
				witherSounds.remove(0);
			}
			tryTriggerRedSpawn(level, now);
		}
	}

	private static void pruneWitherSounds(long now) {
		Iterator<WitherSound> it = witherSounds.iterator();
		while (it.hasNext()) {
			long elapsed = now - it.next().atMs();
			if (elapsed < 0L || elapsed > RED_SIGNAL_WINDOW_MS) it.remove();
		}
	}

	private static void pruneWitchBatches(long now) {
		Iterator<WitchBatch> it = witchBatches.iterator();
		while (it.hasNext()) {
			long elapsed = now - it.next().atMs();
			if (elapsed < 0L || elapsed > RED_SIGNAL_WINDOW_MS) it.remove();
		}
	}

	/**
	 * Requires both cues of the boss spawn inside {@link #RED_SIGNAL_WINDOW_MS}:
	 * several wither spawn sounds and a cluster of at least
	 * {@link #WITCH_BURST_THRESHOLD} witch particles. Caller holds LOCK.
	 */
	private static void tryTriggerRedSpawn(ClientLevel level, long now) {
		if (level == null || now < redSpawnCooldownUntilMs) return;
		pruneWitherSounds(now);
		pruneWitchBatches(now);
		if (witherSounds.size() < WITHER_SOUND_COUNT) return;
		Vec3 center = findWitchBurstCenter();
		if (center == null) return;
		witherSounds.clear();
		witchBatches.clear();
		tryAddRedSpawnMarker(level, center, now);
	}

	/**
	 * Finds the densest cluster of recent witch particles within
	 * {@link #WITCH_CLUSTER_RADIUS}, weighted by packet count. Caller holds LOCK.
	 */
	private static Vec3 findWitchBurstCenter() {
		Vec3 best = null;
		int bestTotal = 0;
		for (WitchBatch seed : witchBatches) {
			if (seed == null) continue;
			int total = 0;
			double sumX = 0.0;
			double sumY = 0.0;
			double sumZ = 0.0;
			for (WitchBatch batch : witchBatches) {
				if (batch == null || batch.count() <= 0) continue;
				double dx = batch.x() - seed.x();
				double dy = batch.y() - seed.y();
				double dz = batch.z() - seed.z();
				if (dx * dx + dy * dy + dz * dz > WITCH_CLUSTER_RADIUS_SQR) continue;
				int count = Math.max(1, batch.count());
				total += count;
				sumX += batch.x() * count;
				sumY += batch.y() * count;
				sumZ += batch.z() * count;
			}
			if (total >= WITCH_BURST_THRESHOLD && total > bestTotal) {
				bestTotal = total;
				best = new Vec3(sumX / total, sumY / total, sumZ / total);
			}
		}
		return best;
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
		expireState(now);
		processTrackedDeaths(level, now);
		scanBossAndGreen(client, level, now);
		removeExpiredMarkers(now);
	}

	private static void processTrackedDeaths(ClientLevel level, long now) {
		if (attackedMobs.isEmpty()) return;
		List<Integer> toRemove = new ArrayList<>();
		for (Map.Entry<Integer, TrackedAttack> entry : attackedMobs.entrySet()) {
			TrackedAttack tracked = entry.getValue();
			if (tracked == null || tracked.level() != level
					|| now - tracked.attackedAtMs() > ATTACK_TRACK_TTL_MS) {
				toRemove.add(entry.getKey());
				continue;
			}
			Entity entity = level.getEntity(entry.getKey());
			if (entity == null) {
				toRemove.add(entry.getKey());
				continue;
			}
			if (entity instanceof Mob mob && mob.isDeadOrDying()) {
				toRemove.add(entry.getKey());
				recordKill(mob, level, now);
			} else if (entity.isRemoved() || !entity.isAlive()) {
				toRemove.add(entry.getKey());
			}
		}
		for (Integer id : toRemove) {
			attackedMobs.remove(id);
		}
	}

	/**
	 * Tracks the Inferno Demonlord (identified by UUID) and reads its health
	 * hologram. Places a green waypoint immediately when health drops below
	 * 100M and a second one when it drops below 50M, snapped to the ground
	 * directly below the boss center.
	 */
	private static void scanBossAndGreen(Minecraft client, ClientLevel level, long now) {
		long windowUntil = bossWindowUntilMs;
		if (windowUntil <= 0L || now > windowUntil) return;
		Entity player = client.player;
		if (player == null) return;
		Mob boss = findBossEntity(level, player, now);
		if (boss == null) return;
		if (!isWithinBossRange(boss, player)) {
			synchronized (LOCK) {
				UUID tracked = bossUuid;
				if (tracked != null && tracked.equals(entityUuid(boss))) resetBossTracking();
			}
			return;
		}

		String ownText = entityText(boss);
		List<String> labelTexts = new ArrayList<>();
		double bx = boss.getX();
		double by = boss.getY();
		double bz = boss.getZ();
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (!isLabelEntity(entity, boss, player)) continue;
				double dx = entity.getX() - bx;
				double dz = entity.getZ() - bz;
				double dy = entity.getY() - by;
				if (dx * dx + dz * dz > LABEL_HORIZONTAL_SQR) continue;
				if (dy < LABEL_MIN_DY || dy > LABEL_MAX_DY) continue;
				String text = labelText(entity);
				if (text == null || text.isEmpty()) continue;
				if (!isBossLabelText(text)) continue;
				labelTexts.add(text);
			}
		} catch (Throwable ignored) {
		}
		Long health = findBossHealth(boss, ownText, labelTexts);
		Vec3 center = entityCenter(boss);
		boolean fire100 = false;
		boolean fire50 = false;
		synchronized (LOCK) {
			if (now > bossWindowUntilMs) return;
			UUID uuid = entityUuid(boss);
			if (uuid == null) return;
			if (bossUuid != null && !bossUuid.equals(uuid)) {
				resetBossTracking();
			}
			bossUuid = uuid;
			bossEntityId = boss.getId();
			if (center != null) {
				lastBossCenter = center;
				lastBossCenterAtMs = now;
			}
			if (health != null) {
				if (!green100Triggered && health < GREEN_HEALTH_100M) {
					green100Triggered = true;
					fire100 = true;
				}
				if (!green50Triggered && health < GREEN_HEALTH_50M) {
					green50Triggered = true;
					fire50 = true;
				}
			}
		}
		if (!fire100 && !fire50) return;
		if (!Config.testWaypointsEnabled) return;
		if (center == null) center = entityCenter(boss);
		if (center == null) return;
		Vec3 ground = groundBelow(level, center.x, center.y, center.z);
		if (ground == null) return;
		int markers = (fire100 ? 1 : 0) + (fire50 ? 1 : 0);
		for (int i = 0; i < markers; i++) {
			addMarker(ground, level.dimension(), COLOR_GREEN, Config.testGreenDurationSeconds, now);
		}
	}

	/**
	 * Finds the tracked Blaze Slayer. Once its UUID is known, only that exact
	 * entity is followed. Otherwise it is acquired as a Blaze explicitly named
	 * as the boss/spirit, directly below its boss holograms, or closest to its
	 * last known center (never an ordinary unnamed Blaze).
	 */
	private static Mob findBossEntity(ClientLevel level, Entity player, long now) {
		UUID uuid = bossUuid;
		if (uuid != null) {
			Mob tracked = resolveTrackedBoss(level, uuid);
			if (tracked == null) {
				synchronized (LOCK) {
					if (uuid.equals(bossUuid)) resetBossTracking();
				}
				return null;
			}
			if (!tracked.isAlive() || tracked.isDeadOrDying() || tracked.isRemoved()
					|| isIgnoredName(cleanName(tracked))) {
				// The tracked boss died or vanished: reset instead of
				// reacquiring a nearby unrelated Blaze.
				synchronized (LOCK) {
					if (uuid.equals(bossUuid)) resetBossTracking();
				}
				return null;
			}
			bossEntityId = tracked.getId();
			return tracked;
		}
		long lastSearch = lastBossSearchAtMs;
		if (lastSearch > 0L && now - lastSearch >= 0L && now - lastSearch < BOSS_SEARCH_INTERVAL_MS) {
			return null;
		}
		lastBossSearchAtMs = now;
		List<Mob> candidates = new ArrayList<>();
		List<Vec3> markerPositions = new ArrayList<>();
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (entity == null) continue;
				if (entity instanceof Mob mob) {
					if (isUsableBossCandidate(mob, player)) candidates.add(mob);
				} else if (isLabelEntity(entity, null, player)) {
					if (!isWithinBossRange(entity, player)) continue;
					if (isStrongBossMarker(labelText(entity))) {
						markerPositions.add(new Vec3(entity.getX(), entity.getY(), entity.getZ()));
					}
				}
			}
		} catch (Throwable ignored) {
		}
		Mob namedBest = null;
		int bestPriority = 0;
		double bestDist = Double.MAX_VALUE;
		for (Mob mob : candidates) {
			int priority = bossPriority(cleanName(mob));
			if (priority <= 0) continue;
			double dist = distanceSqr(mob, player);
			if (priority > bestPriority || (priority == bestPriority && dist < bestDist)) {
				bestPriority = priority;
				bestDist = dist;
				namedBest = mob;
			}
		}
		if (namedBest != null) {
			rememberBoss(namedBest);
			return namedBest;
		}
		if (!markerPositions.isEmpty()) {
			Mob best = null;
			double bestScore = Double.MAX_VALUE;
			for (Mob mob : candidates) {
				for (Vec3 marker : markerPositions) {
					double dx = mob.getX() - marker.x;
					double dz = mob.getZ() - marker.z;
					double dy = marker.y - mob.getY();
					if (dx * dx + dz * dz > 64.0) continue;
					if (dy < LABEL_MIN_DY || dy > 18.0) continue;
					double score = dx * dx + dz * dz + dy * dy * 0.25;
					if (score < bestScore) {
						bestScore = score;
						best = mob;
					}
				}
			}
			if (best != null) {
				rememberBoss(best);
				return best;
			}
		}
		Vec3 last = lastBossCenter;
		long lastAt = lastBossCenterAtMs;
		if (last != null && now - lastAt <= LAST_BOSS_CENTER_MAX_AGE_MS) {
			Mob best = null;
			double bestScore = Double.MAX_VALUE;
			for (Mob mob : candidates) {
				double dx = mob.getX() - last.x;
				double dy = mob.getY() - last.y;
				double dz = mob.getZ() - last.z;
				if (dx * dx + dz * dz > 32.0 * 32.0) continue;
				if (dy < -8.0 || dy > 40.0) continue;
				double score = dx * dx + dz * dz + dy * dy;
				if (score < bestScore) {
					bestScore = score;
					best = mob;
				}
			}
			if (best != null) {
				rememberBoss(best);
				return best;
			}
		}
		return null;
	}

	private static void rememberBoss(Mob mob) {
		UUID uuid = entityUuid(mob);
		if (uuid == null) return;
		bossUuid = uuid;
		bossEntityId = mob.getId();
		lastBossSearchAtMs = System.currentTimeMillis();
	}

	private static Mob resolveTrackedBoss(ClientLevel level, UUID uuid) {
		if (level == null || uuid == null) return null;
		int id = bossEntityId;
		if (id >= 0) {
			Entity cached = level.getEntity(id);
			if (cached instanceof Mob mob && uuid.equals(entityUuid(mob))) return mob;
		}
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (entity instanceof Mob mob && uuid.equals(entityUuid(mob))) return mob;
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static UUID entityUuid(Entity entity) {
		try {
			return entity == null ? null : entity.getUUID();
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static boolean isUsableBossCandidate(Mob mob, Entity player) {
		if (!(mob instanceof Blaze)) return false;
		if (mob == player) return false;
		if (!mob.isAlive() || mob.isDeadOrDying() || mob.isRemoved()) return false;
		if (!isWithinBossRange(mob, player)) return false;
		return !isIgnoredName(cleanName(mob));
	}

	private static boolean isWithinBossRange(Entity entity, Entity player) {
		try {
			if (entity == null || player == null) return false;
			double dx = entity.getX() - player.getX();
			double dz = entity.getZ() - player.getZ();
			double dy = entity.getY() - player.getY();
			return dx * dx + dz * dz <= BOSS_SEARCH_RANGE_SQR
					&& Math.abs(dy) <= BOSS_VERTICAL_RANGE;
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static void expireState(long now) {
		synchronized (LOCK) {
			if (redSpawnCooldownUntilMs > 0L && now >= redSpawnCooldownUntilMs) redSpawnCooldownUntilMs = 0L;
			if (bossWindowUntilMs > 0L && now > bossWindowUntilMs) {
				resetBossState();
			}
		}
	}

	private static void resetBossState() {
		// Caller holds LOCK.
		bossWindowUntilMs = 0L;
		resetBossTracking();
	}

	/** Clears per-boss tracking while keeping the combat window open. */
	private static void resetBossTracking() {
		// Caller holds LOCK.
		bossUuid = null;
		bossEntityId = -1;
		lastBossCenter = null;
		lastBossCenterAtMs = 0L;
		lastBossSearchAtMs = 0L;
		green100Triggered = false;
		green50Triggered = false;
	}

	private static void beginBossWindow(long now) {
		// Caller holds LOCK.
		resetBossState();
		bossWindowUntilMs = now + BOSS_WINDOW_MS;
	}

	private static void recordKill(Mob mob, ClientLevel level, long now) {
		Vec3 pos = mob.position();
		String name = cleanName(mob);
		if (isIgnoredName(name)) return;
		lastKill = new LastKill(pos, name, level.dimension(), now);
	}

	static void onChatMessage(String raw) {
		if (!Config.testWaypointsEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		if (plain.isEmpty()) return;
		long now = System.currentTimeMillis();

		boolean spawnAnnouncement = plain.contains("slayer boss")
				&& plain.contains("inferno demonlord");
		boolean ownerAnnouncement = plain.contains("'s slayer boss")
				|| plain.contains("\u2019s slayer boss")
				|| plain.contains("`s slayer boss")
				|| plain.contains("\u00B4s slayer boss");
		if (!spawnAnnouncement && !ownerAnnouncement) return;
		synchronized (LOCK) {
			beginBossWindow(now);
		}
	}

	/**
	 * Adds a red boss-spawn waypoint snapped to the ground under {@code rawPos}
	 * and enforces the red-spawn cooldown. Caller may hold LOCK (reentrant).
	 */
	private static boolean tryAddRedSpawnMarker(ClientLevel level, Vec3 rawPos, long now) {
		synchronized (LOCK) {
			if (level == null || rawPos == null) return false;
			if (now < redSpawnCooldownUntilMs) return false;
			if (hasIgnoredEntityNear(level, rawPos)) return false;
			Vec3 ground = groundBelow(level, rawPos.x, rawPos.y, rawPos.z);
			if (ground == null) return false;
			redSpawnCooldownUntilMs = now + RED_SPAWN_COOLDOWN_MS;
			if (bossWindowUntilMs <= now) {
				resetBossState();
				bossWindowUntilMs = now + BOSS_WINDOW_MS;
			}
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
		// Caller holds LOCK.
		activeMarkers.clear();
		witherSounds.clear();
		witchBatches.clear();
		redSpawnCooldownUntilMs = 0L;
		resetBossState();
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

	private static String entityText(Entity entity) {
		try {
			if (entity == null) return "";
			if (entity instanceof Display.TextDisplay textDisplay) {
				Component text = textDisplay.getText();
				if (text != null) {
					String value = text.getString();
					if (value != null && !value.isEmpty()) return value;
				}
			}
			Component custom = entity.getCustomName();
			if (custom != null) {
				String value = custom.getString();
				if (value != null && !value.isEmpty()) return value;
			}
			Component name = entity.getName();
			return name == null ? "" : name.getString();
		} catch (Throwable ignored) {
			return "";
		}
	}

	private static String labelText(Entity entity) {
		try {
			if (entity == null) return "";
			if (entity instanceof Display.TextDisplay textDisplay) {
				Component text = textDisplay.getText();
				return text == null ? "" : text.getString();
			}
			Component custom = entity.getCustomName();
			if (custom != null) return custom.getString();
			if (entity instanceof ArmorStand || entity instanceof Display) return "";
			Component name = entity.getName();
			return name == null ? "" : name.getString();
		} catch (Throwable ignored) {
			return "";
		}
	}

	private static boolean isLabelEntity(Entity entity, Entity boss, Entity player) {
		try {
			if (entity == null || entity == boss || entity == player) return false;
			if (entity instanceof ArmorStand) return true;
			if (entity instanceof Display) return true;
			if (entity instanceof Mob || entity instanceof Player) return false;
			return entity.getCustomName() != null;
		} catch (Throwable ignored) {
			return false;
		}
	}

	private static boolean isStrongBossMarker(String text) {
		if (text == null || text.isEmpty()) return false;
		String plain = stripFormatting(text).toLowerCase(Locale.ROOT);
		return plain.contains("inferno demonlord") || plain.contains("demonlord")
				|| plain.contains("slayer boss");
	}

	private static int bossPriority(String name) {
		if (name == null || name.isEmpty()) return 0;
		String lower = stripFormatting(name).toLowerCase(Locale.ROOT);
		if (lower.contains("inferno demonlord") || lower.contains("demonlord")
				|| lower.contains("slayer boss")) return 2;
		if (lower.contains("spirit") && !lower.contains("ashen")) return 1;
		return 0;
	}

	private static Vec3 entityCenter(Entity entity) {
		try {
			if (entity == null) return null;
			var box = entity.getBoundingBox();
			if (box != null) {
				Vec3 center = box.getCenter();
				if (center != null) return center;
			}
			return entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static double distanceSqr(Entity a, Entity b) {
		try {
			if (a == null || b == null) return Double.MAX_VALUE;
			double dx = a.getX() - b.getX();
			double dy = a.getY() - b.getY();
			double dz = a.getZ() - b.getZ();
			return dx * dx + dy * dy + dz * dz;
		} catch (Throwable ignored) {
			return Double.MAX_VALUE;
		}
	}

	private static Long findBossHealth(Mob boss, String ownText, List<String> labelTexts) {
		Long generic = null;
		if (ownText != null && !ownText.isEmpty()) {
			Long value = parseHealthText(ownText);
			if (value != null) {
				if (looksLikeHealthLine(ownText)) return value;
				generic = value;
			}
		}
		if (labelTexts != null) {
			for (String text : labelTexts) {
				Long value = parseHealthText(text);
				if (value == null) continue;
				if (looksLikeHealthLine(text)) return value;
				if (generic == null) generic = value;
			}
		}
		if (generic != null) return generic;
		try {
			if (boss instanceof LivingEntity living && living.getMaxHealth() >= 1_000_000.0f) {
				return (long) living.getHealth();
			}
		} catch (Throwable ignored) {
		}
		return null;
	}

	private static boolean looksLikeHealthLine(String raw) {
		if (raw == null || raw.isEmpty()) return false;
		String lower = removeFormattingCodes(raw).toLowerCase(Locale.ROOT);
		return lower.contains("/") || lower.contains("❤") || lower.contains("♥")
				|| lower.contains("hp") || lower.contains("health");
	}

	private static boolean isBossLabelText(String text) {
		if (text == null || text.isEmpty()) return false;
		String plain = stripFormatting(text);
		if (plain.isEmpty()) return false;
		String lower = plain.toLowerCase(Locale.ROOT);
		if (lower.contains("inferno") || lower.contains("demonlord") || lower.contains("slayer boss")) {
			return true;
		}
		if (looksLikeHealthLine(text)) {
			Long health = parseHealthText(text);
			return health != null && health >= 1_000L;
		}
		Long health = parseHealthText(text);
		return health != null && health >= 100_000L;
	}

	/**
	 * Extracts the current health value from a boss name/health text. Supports
	 * formats like {@code 99M/100M❤}, {@code 99,999,999/100,000,000❤},
	 * {@code 99.9M/100M❤}, {@code 99M❤} or {@code Health: 99M}.
	 */
	private static Long parseHealthText(String raw) {
		if (raw == null) return null;
		String plain = removeFormattingCodes(raw);
		if (plain.isEmpty()) return null;
		Long fallback = null;
		for (String line : plain.split("\\r?\\n")) {
			if (line == null || line.isEmpty()) continue;
			Matcher fraction = HEALTH_FRACTION.matcher(line);
			if (fraction.find()) {
				String unit = fraction.group(2);
				Long current = parseHealthValue(fraction.group(1), unit);
				if (current != null && ((unit != null && !unit.isEmpty()) || current >= 1000L)) {
					return current;
				}
			}
			String lower = line.toLowerCase(Locale.ROOT);
			boolean marked = lower.contains("/") || lower.contains("❤") || lower.contains("♥")
					|| lower.contains("hp") || lower.contains("health");
			String part = line;
			int slash = line.indexOf('/');
			if (slash >= 0) part = line.substring(0, slash);
			Matcher matcher = NUMBER_UNIT.matcher(part);
			while (matcher.find()) {
				String digits = matcher.group(1);
				String unit = matcher.group(2);
				String before = part.substring(0, matcher.start()).toLowerCase(Locale.ROOT);
				if (before.matches("(?s).*(?:\\blv|\\blevel)\\s*[:.]?\\s*$")) continue;
				Long value = parseHealthValue(digits, unit);
				if (value == null || value < 1L) continue;
				if ((unit == null || unit.isEmpty()) && value < 1000L) continue;
				if (marked) return value;
				if (fallback == null) fallback = value;
			}
		}
		return fallback;
	}

	private static Long parseHealthValue(String digits, String unit) {
		try {
			if (digits == null || digits.isEmpty()) return null;
			String clean = digits.replace(",", "");
			if (unit == null || unit.isEmpty()) {
				if (clean.indexOf('.') >= 0) {
					return Math.round(Double.parseDouble(clean));
				}
				return Long.parseLong(clean);
			}
			double base = Double.parseDouble(clean);
			long multiplier = switch (Character.toUpperCase(unit.charAt(0))) {
				case 'K' -> 1_000L;
				case 'M' -> 1_000_000L;
				case 'B' -> 1_000_000_000L;
				default -> 1L;
			};
			return Math.round(base * multiplier);
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static Vec3 soundPosition(SoundInstance sound) {
		try {
			if (sound == null) return null;
			double x = sound.getX();
			double y = sound.getY();
			double z = sound.getZ();
			if (!isFinite(x) || !isFinite(y) || !isFinite(z)) return null;
			return new Vec3(x, y, z);
		} catch (Throwable ignored) {
			return null;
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

	private static String removeFormattingCodes(String value) {
		if (value == null) return "";
		return FORMATTING_CODE.matcher(value).replaceAll("").replace('\u00A0', ' ');
	}

	private static String stripFormatting(String value) {
		String noCodes = removeFormattingCodes(value);
		return WHITESPACE.matcher(noCodes).replaceAll(" ").trim();
	}
}
