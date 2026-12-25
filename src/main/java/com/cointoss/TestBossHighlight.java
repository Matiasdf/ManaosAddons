package com.cointoss;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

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
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * TEST tab helper. Draws world-space circle + pillar waypoints (no box, no
 * text) using the 26.2 gizmo system through
 * {@code LevelRenderEvents.BEFORE_GIZMOS}.
 *
 * <ul>
 * <li>Orange: four rapid {@code entity.wither.spawn} sounds mark the mob killed
 * at that moment.</li>
 * <li>Red: three rapid {@code random.explode1} sounds mark the death spot of a
 * named blaze (Smoldering Blaze, Millenia-Aged Blaze, Flare Demon, Kindleheart
 * Demon, Burningsoul Demon).</li>
 * <li>Red: after the {@code SLAYER BOSS! The Inferno Demonlord ... spawned!}
 * chat line, a pigman dying within the next 10 seconds is marked.</li>
 * <li>Green: three rapid {@code random.explode1} sounds while the
 * {@code Inferno Demonlord} blaze hovers above solid ground mark the ground
 * below it (with its own 1..5s duration).</li>
 * </ul>
 */
public final class TestBossHighlight {
	private static final long PIGMAN_WINDOW_MS = 10_000L;
	/** Rolling window for the 4 wither spawn sounds. */
	private static final long WITHER_SOUND_WINDOW_MS = 3000L;
	private static final int WITHER_SOUND_COUNT = 4;
	/** After the 4th sound, wait this long for the mob death to be reported. */
	private static final long WITHER_PENDING_MS = 2000L;
	/** Rolling window for the 3 explode1 sounds. */
	private static final long EXPLODE_SOUND_WINDOW_MS = 3000L;
	private static final int EXPLODE_SOUND_COUNT = 3;
	/** After the 3rd explosion, wait this long for a named blaze death. */
	private static final long BLAZE_PENDING_MS = 2000L;
	/** Small delay before deciding an explosion sequence belongs to the boss. */
	private static final long GREEN_EVAL_DELAY_MS = 250L;
	/** Stop tracking a mob that was hit but never died (e.g. despawned). */
	private static final long ATTACK_TRACK_TTL_MS = 300_000L;
	private static final double INFERNO_SEARCH_RANGE = 24.0;
	private static final int GROUND_SCAN_DEPTH = 8;

	private static final int COLOR_ORANGE = 0xFFFF9A1F;
	private static final int COLOR_RED = 0xFFFF3B30;
	private static final int COLOR_GREEN = 0xFF35E06A;

	private static final Set<String> NAMED_BLAZES = Set.of(
			"smoldering blaze",
			"millenia-aged blaze",
			"flare demon",
			"kindleheart demon",
			"burningsoul demon"
	);

	private static final Object LOCK = new Object();
	private static final Map<Integer, TrackedAttack> attackedMobs = new ConcurrentHashMap<>();
	private static final List<Marker> activeMarkers = new CopyOnWriteArrayList<>();
	private static final List<Long> witherSounds = new ArrayList<>();
	private static final List<Long> explodeSounds = new ArrayList<>();

	private static volatile LastKill lastKill;
	private static volatile LastKill lastNamedBlazeDeath;
	private static volatile long pigmanWindowUntilMs = 0L;
	private static volatile long pendingWitherUntilMs = 0L;
	private static volatile long pendingBlazeDeathUntilMs = 0L;
	private static volatile long pendingGreenEvalAtMs = 0L;

	private TestBossHighlight() {}

	/** Snapshot of the last mob killed by the local player. */
	record LastKill(Vec3 pos, String name, ResourceKey<Level> dimension, long killedAtMs) {}

	private record Marker(Vec3 pos, ResourceKey<Level> dimension, int color, long expiresAtMs) {}

	private record TrackedAttack(ClientLevel level, long attackedAtMs) {}

	public static void register() {
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (overlay || message == null) return;
			onChatMessage(message.getString());
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			onAttack(player, level, entity);
			return InteractionResult.PASS;
		});
		ClientEntityEvents.ENTITY_UNLOAD.register(TestBossHighlight::onEntityUnload);
		ClientTickEvents.END_CLIENT_TICK.register(TestBossHighlight::onClientTick);
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> clearAll());
		ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
			if (client != null && client.getSoundManager() != null) {
				client.getSoundManager().addListener(TestBossHighlight::onSound);
			}
		});
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> renderMarkers());
	}

	private static void onAttack(net.minecraft.world.entity.player.Player player,
			Level level, Entity entity) {
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || player == null || player != mc.player) return;
		if (!(level instanceof ClientLevel clientLevel)) return;
		if (!(entity instanceof Mob mob)) return;
		if (!mob.isAlive() || mob.isDeadOrDying()) return;
		attackedMobs.put(mob.getId(), new TrackedAttack(clientLevel, System.currentTimeMillis()));
	}

	private static void onEntityUnload(Entity entity, ClientLevel level) {
		if (!(entity instanceof Mob mob)) return;
		TrackedAttack tracked = attackedMobs.remove(entity.getId());
		if (tracked == null || tracked.level() != level) return;
		if (mob.isDeadOrDying()) {
			recordKill(mob, level.dimension(), System.currentTimeMillis());
		}
	}

	private static void onSound(SoundInstance sound, WeighedSoundEvents soundEvent, float volume) {
		if (sound == null || !Config.testWaypointsEnabled) return;
		Minecraft mc = Minecraft.getInstance();
		if (mc == null || mc.level == null || mc.player == null) return;
		boolean witherSpawn = isWitherSpawnSound(sound);
		boolean explode1 = isExplode1Sound(sound);
		if (!witherSpawn && !explode1) return;
		long now = System.currentTimeMillis();
		synchronized (LOCK) {
			if (witherSpawn) {
				pruneOld(witherSounds, now, WITHER_SOUND_WINDOW_MS);
				witherSounds.add(now);
				if (witherSounds.size() >= WITHER_SOUND_COUNT) {
					long seqStart = witherSounds.get(0);
					witherSounds.clear();
					handleWitherSequence(seqStart, now);
				}
			}
			if (explode1) {
				pruneOld(explodeSounds, now, EXPLODE_SOUND_WINDOW_MS);
				explodeSounds.add(now);
				if (explodeSounds.size() >= EXPLODE_SOUND_COUNT) {
					long seqStart = explodeSounds.get(0);
					explodeSounds.clear();
					handleExplosionSequence(seqStart, now);
				}
			}
		}
	}

	private static void pruneOld(List<Long> times, long now, long windowMs) {
		Iterator<Long> it = times.iterator();
		while (it.hasNext()) {
			if (now - it.next() > windowMs) it.remove();
		}
	}

	private static void handleWitherSequence(long seqStart, long now) {
		LastKill killed = lastKill;
		if (killed != null && killed.killedAtMs() >= seqStart - 250L) {
			pendingWitherUntilMs = 0L;
			addMarker(killed.pos(), killed.dimension(), COLOR_ORANGE,
					Config.testHighlightDurationSeconds, now);
		} else {
			pendingWitherUntilMs = now + WITHER_PENDING_MS;
		}
	}

	private static void handleExplosionSequence(long seqStart, long now) {
		LastKill blazeDeath = lastNamedBlazeDeath;
		if (blazeDeath != null && blazeDeath.killedAtMs() >= seqStart - 250L) {
			pendingBlazeDeathUntilMs = 0L;
			pendingGreenEvalAtMs = 0L;
			addMarker(blazeDeath.pos(), blazeDeath.dimension(), COLOR_RED,
					Config.testHighlightDurationSeconds, now);
			return;
		}
		pendingBlazeDeathUntilMs = now + BLAZE_PENDING_MS;
		pendingGreenEvalAtMs = now + GREEN_EVAL_DELAY_MS;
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
			clearTransient();
			return;
		}
		trackNearbyTargets(level, now);
		if (!attackedMobs.isEmpty()) {
			Iterator<Map.Entry<Integer, TrackedAttack>> it = attackedMobs.entrySet().iterator();
			while (it.hasNext()) {
				Map.Entry<Integer, TrackedAttack> entry = it.next();
				TrackedAttack tracked = entry.getValue();
				if (tracked.level() != level || now - tracked.attackedAtMs() > ATTACK_TRACK_TTL_MS) {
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
					recordKill(mob, level.dimension(), now);
				} else if (entity.isRemoved() || !entity.isAlive()) {
					it.remove();
				}
			}
		}
		finalizePendingGreen(client, now);
		if (pendingWitherUntilMs > 0L && now > pendingWitherUntilMs) pendingWitherUntilMs = 0L;
		if (pendingBlazeDeathUntilMs > 0L && now > pendingBlazeDeathUntilMs) pendingBlazeDeathUntilMs = 0L;
		if (pigmanWindowUntilMs > 0L && now > pigmanWindowUntilMs) pigmanWindowUntilMs = 0L;
		removeExpiredMarkers(now);
	}

	/**
	 * Also tracks nearby blazes and pigmen that weren't hit directly (abilities,
	 * other damage sources, etc.) so their death can still be detected.
	 */
	private static void trackNearbyTargets(ClientLevel level, long now) {
		boolean pigmanWindow = pigmanWindowUntilMs > 0L && now <= pigmanWindowUntilMs;
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof Mob mob)) continue;
			if (!mob.isAlive() || mob.isDeadOrDying()) continue;
			boolean relevant = mob instanceof Blaze || mob instanceof ZombifiedPiglin || mob instanceof Piglin;
			if (!relevant && pigmanWindow && mob.getName() != null
					&& mob.getName().getString().toLowerCase(Locale.ROOT).contains("pigman")) {
				relevant = true;
			}
			if (!relevant) continue;
			attackedMobs.putIfAbsent(mob.getId(), new TrackedAttack(level, now));
		}
	}

	private static void finalizePendingGreen(Minecraft client, long now) {
		long evalAt = pendingGreenEvalAtMs;
		if (evalAt <= 0L || now < evalAt) return;
		pendingGreenEvalAtMs = 0L;
		ClientLevel level = client.level;
		if (level == null || client.player == null) return;
		Vec3 ground = findInfernoDemonlordGround(level, client.player);
		if (ground != null) {
			pendingBlazeDeathUntilMs = 0L;
			addMarker(ground, level.dimension(), COLOR_GREEN, Config.testGreenDurationSeconds, now);
		}
	}

	private static void recordKill(Mob mob, ResourceKey<Level> dimension, long now) {
		Vec3 pos = mob.position();
		String name = cleanName(mob);
		LastKill killed = new LastKill(pos, name, dimension, now);
		lastKill = killed;
		if (!Config.testWaypointsEnabled) return;

		if (isPigman(mob, name)) {
			long until = pigmanWindowUntilMs;
			if (until > 0L && now <= until) {
				pigmanWindowUntilMs = 0L;
				addMarker(pos, dimension, COLOR_RED, Config.testHighlightDurationSeconds, now);
			}
		}

		synchronized (LOCK) {
			if (isNamedBlaze(mob, name)) {
				lastNamedBlazeDeath = killed;
				long pending = pendingBlazeDeathUntilMs;
				if (pending > 0L && now <= pending) {
					pendingBlazeDeathUntilMs = 0L;
					pendingGreenEvalAtMs = 0L;
					addMarker(pos, dimension, COLOR_RED, Config.testHighlightDurationSeconds, now);
				}
			}
			long pendingWither = pendingWitherUntilMs;
			if (pendingWither > 0L && now <= pendingWither) {
				pendingWitherUntilMs = 0L;
				addMarker(pos, dimension, COLOR_ORANGE, Config.testHighlightDurationSeconds, now);
			}
		}
	}

	static void onChatMessage(String raw) {
		if (!Config.testWaypointsEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		if (plain.contains("slayer boss!") && plain.contains("inferno demonlord")
				&& plain.contains("spawned")) {
			pigmanWindowUntilMs = System.currentTimeMillis() + PIGMAN_WINDOW_MS;
		}
	}

	private static void addMarker(Vec3 pos, ResourceKey<Level> dimension, int color,
			int durationSeconds, long now) {
		long durationMs = Math.max(1, Math.min(5, durationSeconds)) * 1000L;
		activeMarkers.add(new Marker(pos, dimension, color, now + durationMs));
	}

	/** Manual "Probar" button: show an orange waypoint at the last killed mob. */
	public static boolean triggerManual() {
		LastKill killed = lastKill;
		if (killed == null) return false;
		addMarker(killed.pos(), killed.dimension(), COLOR_ORANGE,
				Config.testHighlightDurationSeconds, System.currentTimeMillis());
		return true;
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
		explodeSounds.clear();
		lastNamedBlazeDeath = null;
		pigmanWindowUntilMs = 0L;
		pendingWitherUntilMs = 0L;
		pendingBlazeDeathUntilMs = 0L;
		pendingGreenEvalAtMs = 0L;
	}

	static LastKill lastKilled() {
		return lastKill;
	}

	static long highlightRemainingMs() {
		long now = System.currentTimeMillis();
		removeExpiredMarkers(now);
		long max = 0L;
		for (Marker marker : activeMarkers) {
			long remaining = marker.expiresAtMs() - now;
			if (remaining > max) max = remaining;
		}
		return max;
	}

	private static void removeExpiredMarkers(long now) {
		Iterator<Marker> it = activeMarkers.iterator();
		while (it.hasNext()) {
			if (now >= it.next().expiresAtMs()) it.remove();
		}
	}

	private static Vec3 findInfernoDemonlordGround(ClientLevel level, Entity player) {
		double bestDist = INFERNO_SEARCH_RANGE * INFERNO_SEARCH_RANGE;
		Blaze best = null;
		for (Entity entity : level.entitiesForRendering()) {
			if (!(entity instanceof Blaze blaze)) continue;
			if (!blaze.isAlive() || blaze.isDeadOrDying()) continue;
			String name = cleanName(blaze).toLowerCase(Locale.ROOT);
			if (!name.contains("inferno demonlord")) continue;
			double dist = blaze.distanceToSqr(player);
			if (dist <= bestDist) {
				bestDist = dist;
				best = blaze;
			}
		}
		if (best == null) return null;
		BlockPos base = best.blockPosition();
		for (int dy = 1; dy <= GROUND_SCAN_DEPTH; dy++) {
			BlockPos ground = base.below(dy);
			if (level.getBlockState(ground).isSolid()) {
				if (dy < 2) return null; // standing on the ground, not hovering
				return new Vec3(ground.getX() + 0.5, ground.getY() + 1.04, ground.getZ() + 0.5);
			}
		}
		return null;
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
			if (now >= marker.expiresAtMs()) {
				activeMarkers.remove(marker);
				continue;
			}
			if (!dimension.equals(marker.dimension())) continue;
			Vec3 base = marker.pos();
			int color = marker.color();
			Gizmos.circle(new Vec3(base.x, base.y + 0.04, base.z), (float) radius,
					GizmoStyle.stroke(color, 3.5f)).setAlwaysOnTop();
			Gizmos.line(base, base.add(0.0, pillarHeight, 0.0), color, 3.0f).setAlwaysOnTop();
		}
	}

	private static boolean isPigman(Mob mob, String name) {
		if (mob instanceof ZombifiedPiglin || mob instanceof Piglin) return true;
		return name.toLowerCase(Locale.ROOT).contains("pigman");
	}

	private static boolean isNamedBlaze(Mob mob, String name) {
		if (!(mob instanceof Blaze)) return false;
		String lower = name.toLowerCase(Locale.ROOT);
		for (String alias : NAMED_BLAZES) {
			if (lower.contains(alias)) return true;
		}
		return false;
	}

	private static String cleanName(Entity entity) {
		if (entity == null || entity.getName() == null) return "";
		String name = stripFormatting(entity.getName().getString()).trim();
		return name.length() > 64 ? name.substring(0, 63) + "..." : name;
	}

	private static boolean isWitherSpawnSound(SoundInstance sound) {
		for (String value : soundStrings(sound)) {
			String n = normalizeSound(value);
			if (n.contains("entity.wither.spawn")) return true;
		}
		return false;
	}

	private static boolean isExplode1Sound(SoundInstance sound) {
		for (String value : soundStrings(sound)) {
			String n = normalizeSound(value);
			if (n.contains("random.explode1")) return true;
		}
		return false;
	}

	private static List<String> soundStrings(SoundInstance sound) {
		List<String> out = new ArrayList<>();
		try {
			if (sound.getIdentifier() != null) out.add(sound.getIdentifier().toString());
			Sound resolved = sound.getSound();
			if (resolved != null) {
				if (resolved.getLocation() != null) out.add(resolved.getLocation().toString());
				if (resolved.getPath() != null) out.add(resolved.getPath().toString());
			}
		} catch (Exception ignored) {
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

	private static String stripFormatting(String value) {
		if (value == null) return "";
		return value
				.replaceAll("(?i)(?:\u00A7|&)[0-9a-fk-or]", "")
				.replace('\u00A0', ' ')
				.replaceAll("\\s+", " ")
				.trim();
	}
}
