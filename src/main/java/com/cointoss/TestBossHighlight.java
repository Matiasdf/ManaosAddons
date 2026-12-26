package com.cointoss;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
 * <li>Red (boss spawn): a big burst of {@code minecraft:witch} particles or
 * four rapid {@code entity.wither.spawn} sounds mark the ground under the
 * spawn point. After a red boss-spawn waypoint is detected, no new red
 * boss-spawn waypoint is detected for 20 s; reading the boss spawn chat also
 * blocks red boss-spawn waypoints for 15 s.</li>
 * <li>Red (miniboss): after {@code SLAYER QUEST STARTED!} is read in chat, a
 * burst of three explosion sounds ({@code random.explode1..4}) marks the
 * miniboss ground location.</li>
 * <li>Green (flying boss): 1 s after the boss health drops below 100M and
 * again 1 s after it drops below 50M, or 1 s after all of its name-tag
 * holograms disappear, the green waypoint is placed at the boss center.</li>
 * <li>Mobs/entities named Corrupted or Totem of Corruption never produce a
 * waypoint.</li>
 * </ul>
 */
public final class TestBossHighlight {
	/** Window in which the boss and its flying phase are tracked. */
	private static final long BOSS_WINDOW_MS = 300_000L;
	/** After adding a red spawn waypoint, ignore any new red spawn for 20 s. */
	private static final long RED_SPAWN_COOLDOWN_MS = 20_000L;
	/** Reading the boss spawn chat blocks red spawn waypoints for 15 s. */
	private static final long BOSS_SPAWN_RED_BLOCK_MS = 15_000L;
	/** Rolling window for the 4 wither spawn sounds. */
	private static final long WITHER_SOUND_WINDOW_MS = 3000L;
	private static final int WITHER_SOUND_COUNT = 4;
	/** After the 4th sound, wait this long for the mob death to be reported. */
	private static final long WITHER_PENDING_MS = 2000L;
	/** Rolling window for the 3 explosion sounds (any explode1..4 variant). */
	private static final long EXPLODE_SOUND_WINDOW_MS = 3000L;
	private static final int EXPLODE_SOUND_COUNT = 3;
	/** After the 3rd explosion, wait this long for a named blaze death. */
	private static final long BLAZE_PENDING_MS = 2000L;
	/** Miniboss detection stays enabled after SLAYER QUEST STARTED!. */
	private static final long MINIBOSS_DETECTION_MS = 3_600_000L;
	/** Delay between a green trigger and placing the waypoint. */
	private static final long GREEN_TRIGGER_DELAY_MS = 1000L;
	private static final long GREEN_HEALTH_100M = 100_000_000L;
	private static final long GREEN_HEALTH_50M = 50_000_000L;
	/** Stop tracking a mob that was hit but never died (e.g. despawned). */
	private static final long ATTACK_TRACK_TTL_MS = 300_000L;
	private static final double BOSS_SEARCH_RANGE = 64.0;
	private static final double BOSS_SEARCH_RANGE_SQR = BOSS_SEARCH_RANGE * BOSS_SEARCH_RANGE;
	private static final double LABEL_HORIZONTAL_RADIUS = 10.0;
	private static final double LABEL_HORIZONTAL_SQR = LABEL_HORIZONTAL_RADIUS * LABEL_HORIZONTAL_RADIUS;
	private static final double LABEL_MIN_DY = -3.0;
	private static final double LABEL_MAX_DY = 16.0;
	private static final long LAST_BOSS_CENTER_MAX_AGE_MS = 5000L;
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

	private static final Set<String> NAMED_BLAZES = Set.of(
			"smoldering blaze",
			"millenia-aged blaze",
			"flare demon",
			"kindleheart demon",
			"burningsoul demon"
	);

	private static final Pattern FORMATTING_CODE = Pattern.compile("(?i)(?:\u00A7|&)[0-9a-fk-orx]");
	private static final Pattern WHITESPACE = Pattern.compile("\\s+");
	private static final Pattern NUMBER_UNIT = Pattern.compile("([0-9][0-9.,]*)\\s*([kKmMbB])?");

	private static final Object LOCK = new Object();
	private static final Map<Integer, TrackedAttack> attackedMobs = new ConcurrentHashMap<>();
	private static final List<Marker> activeMarkers = new CopyOnWriteArrayList<>();
	private static final List<Long> witherSounds = new ArrayList<>();
	private static final List<ExplosionSound> explodeSounds = new ArrayList<>();
	private static final List<WitchBatch> witchBatches = new ArrayList<>();

	private static volatile LastKill lastKill;
	private static volatile LastKill lastNamedBlazeDeath;
	private static volatile long pendingWitherUntilMs = 0L;
	private static volatile long pendingBlazeDeathUntilMs = 0L;
	private static volatile long redSpawnCooldownUntilMs = 0L;
	private static volatile long minibossDetectionUntilMs = 0L;

	// Boss / green flying-phase state.
	private static volatile long bossWindowUntilMs = 0L;
	private static volatile int bossEntityId = -1;
	private static volatile Vec3 lastBossCenter;
	private static volatile long lastBossCenterAtMs = 0L;
	private static volatile boolean hadSeparateLabels = false;
	private static volatile boolean hadOwnNameLabel = false;
	private static volatile boolean green100Triggered = false;
	private static volatile boolean green50Triggered = false;
	private static volatile long pendingGreen100AtMs = 0L;
	private static volatile long pendingGreen50AtMs = 0L;
	private static volatile long pendingGreenHologramAtMs = 0L;

	private TestBossHighlight() {}

	/** Snapshot of the last mob killed by the local player. */
	record LastKill(Vec3 pos, String name, ResourceKey<Level> dimension, long killedAtMs) {}

	private record Marker(Vec3 pos, ResourceKey<Level> dimension, int color, long expiresAtMs) {}

	private record TrackedAttack(ClientLevel level, long attackedAtMs) {}

	private record WitchBatch(double x, double y, double z, int count, long atMs) {}

	private record ExplosionSound(long atMs, Vec3 pos) {}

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
		boolean witherSpawn = isWitherSpawnSound(sound, soundEvent);
		boolean explosion = isExplosionSound(sound, soundEvent);
		if (!witherSpawn && !explosion) return;
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			if (witherSpawn) {
				if (now < redSpawnCooldownUntilMs) {
					witherSounds.clear();
				} else {
					pruneOld(witherSounds, now, WITHER_SOUND_WINDOW_MS);
					witherSounds.add(now);
					if (witherSounds.size() >= WITHER_SOUND_COUNT) {
						long seqStart = witherSounds.get(0);
						witherSounds.clear();
						handleWitherSequence(level, seqStart, now);
					}
				}
			}
			if (explosion && now <= minibossDetectionUntilMs) {
				Vec3 soundPos = soundPosition(sound);
				pruneExplodeSounds(now);
				explodeSounds.add(new ExplosionSound(now, soundPos));
				while (explodeSounds.size() > 8) {
					explodeSounds.remove(0);
				}
				if (explodeSounds.size() >= EXPLODE_SOUND_COUNT) {
					long seqStart = explodeSounds.get(0).atMs();
					Vec3 burstPos = aggregateExplosionPosition();
					explodeSounds.clear();
					handleExplosionSequence(level, seqStart, burstPos, now);
				}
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

	private static void pruneExplodeSounds(long now) {
		Iterator<ExplosionSound> it = explodeSounds.iterator();
		while (it.hasNext()) {
			long elapsed = now - it.next().atMs();
			if (elapsed < 0L || elapsed > EXPLODE_SOUND_WINDOW_MS) it.remove();
		}
	}

	private static void pruneWitchBatches(long now) {
		Iterator<WitchBatch> it = witchBatches.iterator();
		while (it.hasNext()) {
			long elapsed = now - it.next().atMs();
			if (elapsed < 0L || elapsed > WITCH_BURST_WINDOW_MS) it.remove();
		}
	}

	/** Caller holds LOCK. */
	private static void handleWitherSequence(ClientLevel level, long seqStart, long now) {
		LastKill killed = lastKill;
		if (killed != null && !isIgnoredName(killed.name()) && killed.killedAtMs() >= seqStart - 250L) {
			pendingWitherUntilMs = 0L;
			tryAddRedSpawnMarker(level, killed.pos(), now);
			return;
		}
		pendingWitherUntilMs = now + WITHER_PENDING_MS;
	}

	/** Caller holds LOCK. */
	private static void handleExplosionSequence(ClientLevel level, long seqStart, Vec3 burstPos, long now) {
		LastKill blazeDeath = lastNamedBlazeDeath;
		Vec3 pos = null;
		if (blazeDeath != null && !isIgnoredName(blazeDeath.name())
				&& blazeDeath.killedAtMs() >= seqStart - 250L) {
			pos = blazeDeath.pos();
		} else if (burstPos != null) {
			pos = burstPos;
		}
		if (pos == null) {
			pendingBlazeDeathUntilMs = now + BLAZE_PENDING_MS;
			return;
		}
		pendingBlazeDeathUntilMs = 0L;
		addRedGroundMarker(level, pos, now, true);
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
		trackNearbyBlazes(level, now);
		expireState(now);
		processTrackedDeaths(level, now);
		scanBossAndGreen(client, level, now);
		processPendingGreen(level, client.player, now);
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
	 * Tracks nearby blazes during the slayer quest so named miniboss deaths are
	 * recorded even when they were not hit directly by the local player.
	 */
	private static void trackNearbyBlazes(ClientLevel level, long now) {
		if (now > minibossDetectionUntilMs) return;
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (!(entity instanceof Blaze blaze)) continue;
				if (!blaze.isAlive() || blaze.isDeadOrDying() || blaze.isRemoved()) continue;
				String name = cleanName(blaze);
				if (isIgnoredName(name)) continue;
				attackedMobs.putIfAbsent(blaze.getId(), new TrackedAttack(level, now));
			}
		} catch (Throwable ignored) {
		}
	}

	/**
	 * During the boss window, tracks boss health/name-tag holograms and the
	 * flying phase: green triggers are scheduled 1 s after health goes below
	 * 100M, below 50M, or all boss name tags disappear.
	 */
	private static void scanBossAndGreen(Minecraft client, ClientLevel level, long now) {
		long windowUntil = bossWindowUntilMs;
		if (windowUntil <= 0L || now > windowUntil) return;
		Entity player = client.player;
		if (player == null) return;
		Mob boss = findBossEntity(level, player, now);
		if (boss == null) return;
		if (distanceSqr(boss, player) > 48.0 * 48.0) return;

		String ownText = entityText(boss);
		boolean ownLabel = isBossLabelText(ownText);
		boolean separateLabels = false;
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
				separateLabels = true;
				labelTexts.add(text);
			}
		} catch (Throwable ignored) {
		}
		Long health = findBossHealth(boss, ownText, labelTexts);
		Vec3 center = entityCenter(boss);
		synchronized (LOCK) {
			if (now > bossWindowUntilMs) return;
			bossEntityId = boss.getId();
			if (center != null) {
				lastBossCenter = center;
				lastBossCenterAtMs = now;
			}
			if (separateLabels) hadSeparateLabels = true;
			if (ownLabel) hadOwnNameLabel = true;
			boolean disappeared = false;
			if (hadSeparateLabels && !separateLabels) {
				hadSeparateLabels = false;
				disappeared = true;
			}
			if (hadOwnNameLabel && !ownLabel) {
				hadOwnNameLabel = false;
				disappeared = true;
			}
			if (disappeared && pendingGreenHologramAtMs == 0L) {
				pendingGreenHologramAtMs = now + GREEN_TRIGGER_DELAY_MS;
			}
			if (health != null) {
				if (!green100Triggered && health < GREEN_HEALTH_100M) {
					green100Triggered = true;
					pendingGreen100AtMs = now + GREEN_TRIGGER_DELAY_MS;
				}
				if (!green50Triggered && health < GREEN_HEALTH_50M) {
					green50Triggered = true;
					pendingGreen50AtMs = now + GREEN_TRIGGER_DELAY_MS;
				}
			}
		}
	}

	/**
	 * Finds the boss mob. Tries the tracked entity id, then an explicitly named
	 * boss/spirit mob, then the living mob closest below the boss name-tag
	 * holograms, and finally the closest blaze to the last known boss center
	 * (used while it flies after the holograms disappear).
	 */
	private static Mob findBossEntity(ClientLevel level, Entity player, long now) {
		int trackedId = bossEntityId;
		if (trackedId >= 0) {
			Entity tracked = level.getEntity(trackedId);
			if (tracked instanceof Mob mob) {
				if (isUsableBossCandidate(mob, player)) {
					return mob;
				}
				if (!mob.isAlive() || mob.isDeadOrDying()) {
					// The tracked boss died: stop its flying-phase detection
					// instead of reacquiring a nearby unrelated mob.
					synchronized (LOCK) {
						resetBossState();
					}
					return null;
				}
			}
			bossEntityId = -1;
		}
		List<Mob> candidates = new ArrayList<>();
		List<Vec3> markerPositions = new ArrayList<>();
		try {
			for (Entity entity : level.entitiesForRendering()) {
				if (entity == null) continue;
				if (entity instanceof Mob mob) {
					if (isUsableBossCandidate(mob, player)) candidates.add(mob);
				} else if (isLabelEntity(entity, null, player)) {
					if (distanceSqr(entity, player) > BOSS_SEARCH_RANGE_SQR) continue;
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
			bossEntityId = namedBest.getId();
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
					if (mob instanceof Blaze) score -= 4.0;
					if (score < bestScore) {
						bestScore = score;
						best = mob;
					}
				}
			}
			if (best != null) {
				bossEntityId = best.getId();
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
				if (mob instanceof Blaze) score -= 9.0;
				if (score < bestScore) {
					bestScore = score;
					best = mob;
				}
			}
			if (best != null) {
				bossEntityId = best.getId();
				return best;
			}
		}
		return null;
	}

	private static boolean isUsableBossCandidate(Mob mob, Entity player) {
		if (mob == null || mob == player) return false;
		if (!mob.isAlive() || mob.isDeadOrDying() || mob.isRemoved()) return false;
		if (distanceSqr(mob, player) > BOSS_SEARCH_RANGE_SQR) return false;
		return !isIgnoredName(cleanName(mob));
	}

	private static void processPendingGreen(ClientLevel level, Entity player, long now) {
		boolean fire100 = false;
		boolean fire50 = false;
		boolean fireHologram = false;
		synchronized (LOCK) {
			if (pendingGreen100AtMs > 0L && now >= pendingGreen100AtMs) {
				pendingGreen100AtMs = 0L;
				fire100 = true;
			}
			if (pendingGreen50AtMs > 0L && now >= pendingGreen50AtMs) {
				pendingGreen50AtMs = 0L;
				fire50 = true;
			}
			if (pendingGreenHologramAtMs > 0L && now >= pendingGreenHologramAtMs) {
				pendingGreenHologramAtMs = 0L;
				fireHologram = true;
			}
		}
		if (!fire100 && !fire50 && !fireHologram) return;
		Vec3 center = null;
		int id = bossEntityId;
		Entity tracked = id >= 0 ? level.getEntity(id) : null;
		if (tracked instanceof Mob mob) {
			if (!mob.isAlive() || mob.isDeadOrDying() || mob.isRemoved()) return;
			center = entityCenter(mob);
		} else {
			Mob boss = findBossEntity(level, player, now);
			if (boss != null) {
				center = entityCenter(boss);
			} else {
				Vec3 last = lastBossCenter;
				long lastAt = lastBossCenterAtMs;
				if (last != null && now - lastAt <= 3000L) center = last;
			}
		}
		if (center == null) return;
		synchronized (LOCK) {
			if (!Config.testWaypointsEnabled) return;
			addMarker(center, level.dimension(), COLOR_GREEN, Config.testGreenDurationSeconds, now);
		}
	}

	private static void expireState(long now) {
		synchronized (LOCK) {
			if (pendingWitherUntilMs > 0L && now > pendingWitherUntilMs) pendingWitherUntilMs = 0L;
			if (pendingBlazeDeathUntilMs > 0L && now > pendingBlazeDeathUntilMs) pendingBlazeDeathUntilMs = 0L;
			if (redSpawnCooldownUntilMs > 0L && now >= redSpawnCooldownUntilMs) redSpawnCooldownUntilMs = 0L;
			if (minibossDetectionUntilMs > 0L && now > minibossDetectionUntilMs) {
				minibossDetectionUntilMs = 0L;
				explodeSounds.clear();
				lastNamedBlazeDeath = null;
				pendingBlazeDeathUntilMs = 0L;
			}
			if (bossWindowUntilMs > 0L && now > bossWindowUntilMs) {
				resetBossState();
			}
		}
	}

	private static void resetBossState() {
		// Caller holds LOCK.
		bossWindowUntilMs = 0L;
		bossEntityId = -1;
		lastBossCenter = null;
		lastBossCenterAtMs = 0L;
		hadSeparateLabels = false;
		hadOwnNameLabel = false;
		green100Triggered = false;
		green50Triggered = false;
		pendingGreen100AtMs = 0L;
		pendingGreen50AtMs = 0L;
		pendingGreenHologramAtMs = 0L;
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
		LastKill killed = new LastKill(pos, name, level.dimension(), now);
		lastKill = killed;
		if (!Config.testWaypointsEnabled) return;

		synchronized (LOCK) {
			if (isNamedBlaze(mob, name) && now <= minibossDetectionUntilMs) {
				lastNamedBlazeDeath = killed;
				long pending = pendingBlazeDeathUntilMs;
				if (pending > 0L && now <= pending) {
					pendingBlazeDeathUntilMs = 0L;
					addRedGroundMarker(level, pos, now, true);
				}
			}
			long pendingWither = pendingWitherUntilMs;
			if (pendingWither > 0L && now <= pendingWither) {
				pendingWitherUntilMs = 0L;
				tryAddRedSpawnMarker(level, pos, now);
			}
		}
	}

	static void onChatMessage(String raw) {
		if (!Config.testWaypointsEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		if (plain.isEmpty()) return;
		long now = System.currentTimeMillis();

		if (plain.contains("slayer quest started")) {
			synchronized (LOCK) {
				minibossDetectionUntilMs = now + MINIBOSS_DETECTION_MS;
				explodeSounds.clear();
				lastNamedBlazeDeath = null;
				pendingBlazeDeathUntilMs = 0L;
			}
		}

		boolean spawnAnnouncement = plain.contains("slayer boss")
				&& plain.contains("inferno demonlord");
		boolean ownerAnnouncement = plain.contains("'s slayer boss")
				|| plain.contains("\u2019s slayer boss")
				|| plain.contains("`s slayer boss")
				|| plain.contains("\u00B4s slayer boss");
		if (!spawnAnnouncement && !ownerAnnouncement) return;
		synchronized (LOCK) {
			beginBossWindow(now);
			if (spawnAnnouncement) {
				redSpawnCooldownUntilMs = Math.max(redSpawnCooldownUntilMs,
						now + BOSS_SPAWN_RED_BLOCK_MS);
			}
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
			addMarker(ground, level.dimension(), COLOR_RED, Config.testHighlightDurationSeconds, now);
			return true;
		}
	}

	private static boolean addRedGroundMarker(ClientLevel level, Vec3 rawPos, long now,
			boolean checkIgnoredNear) {
		try {
			if (level == null || rawPos == null) return false;
			if (checkIgnoredNear && hasIgnoredEntityNear(level, rawPos)) return false;
			Vec3 ground = groundBelow(level, rawPos.x, rawPos.y, rawPos.z);
			if (ground == null) return false;
			addMarker(ground, level.dimension(), COLOR_RED, Config.testHighlightDurationSeconds, now);
			return true;
		} catch (Throwable ignored) {
			return false;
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
		explodeSounds.clear();
		witchBatches.clear();
		pendingWitherUntilMs = 0L;
		pendingBlazeDeathUntilMs = 0L;
		redSpawnCooldownUntilMs = 0L;
		minibossDetectionUntilMs = 0L;
		lastNamedBlazeDeath = null;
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

	private static boolean isNamedBlaze(Mob mob, String name) {
		if (!(mob instanceof Blaze)) return false;
		String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
		for (String alias : NAMED_BLAZES) {
			if (lower.contains(alias)) return true;
		}
		return false;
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

	private static boolean isWitherSpawnSound(SoundInstance sound, WeighedSoundEvents soundEvent) {
		for (String value : soundStrings(sound, soundEvent)) {
			String n = normalizeSound(value);
			if (n.contains("entity.wither.spawn") || n.endsWith("wither.spawn")) return true;
		}
		return false;
	}

	private static boolean isExplosionSound(SoundInstance sound, WeighedSoundEvents soundEvent) {
		for (String value : soundStrings(sound, soundEvent)) {
			String n = normalizeSound(value);
			if (n.contains("random.explode") || n.contains("generic.explode")) return true;
		}
		return false;
	}

	private static Vec3 soundPosition(SoundInstance sound) {
		try {
			if (sound == null || sound.isRelative()) return null;
			double x = sound.getX();
			double y = sound.getY();
			double z = sound.getZ();
			if (!isFinite(x) || !isFinite(y) || !isFinite(z)) return null;
			return new Vec3(x, y, z);
		} catch (Throwable ignored) {
			return null;
		}
	}

	private static Vec3 aggregateExplosionPosition() {
		double sumX = 0.0;
		double sumY = 0.0;
		double sumZ = 0.0;
		int count = 0;
		for (ExplosionSound entry : explodeSounds) {
			Vec3 pos = entry.pos();
			if (pos == null || !isFinite(pos.x) || !isFinite(pos.y) || !isFinite(pos.z)) continue;
			sumX += pos.x;
			sumY += pos.y;
			sumZ += pos.z;
			count++;
		}
		return count > 0 ? new Vec3(sumX / count, sumY / count, sumZ / count) : null;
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
