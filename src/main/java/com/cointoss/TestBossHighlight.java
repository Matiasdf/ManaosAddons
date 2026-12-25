package com.cointoss;

import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * TEST tab helper. Remembers the last mob the local player killed and draws a
 * world-space highlight (box + circle + hologram text) at that spot whenever
 * the server sends an "Autopet equipped your ..." chat message. It can also be
 * triggered manually from the TEST tab. Rendering uses the 26.2 gizmo system
 * through {@code LevelRenderEvents.BEFORE_GIZMOS}.
 */
public final class TestBossHighlight {
	private static final String AUTOPET_MARKER = "autopet equipped your";
	/** Time window after the chat line to catch a kill reported a tick later. */
	private static final long AUTOPET_KILL_WINDOW_MS = 2000L;
	/** Stop tracking a mob that was hit but never died (e.g. despawned). */
	private static final long ATTACK_TRACK_TTL_MS = 60_000L;

	private static final Map<Integer, TrackedAttack> attackedMobs = new ConcurrentHashMap<>();
	private static volatile LastKill lastKill;
	private static volatile Marker activeHighlight;
	private static volatile long pendingAutopetUntilMs = 0L;

	private TestBossHighlight() {}

	/** Snapshot of the last mob killed by the local player. */
	record LastKill(Vec3 pos, String name, ResourceKey<Level> dimension, long killedAtMs) {}

	private record Marker(Vec3 pos, String name, ResourceKey<Level> dimension, long expiresAtMs) {}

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
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> renderHighlight());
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

	private static void onClientTick(Minecraft client) {
		if (client == null) return;
		long now = System.currentTimeMillis();
		ClientLevel level = client.level;
		if (level == null || client.player == null) {
			attackedMobs.clear();
			lastKill = null;
			activeHighlight = null;
			pendingAutopetUntilMs = 0L;
			return;
		}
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
		Marker marker = activeHighlight;
		if (marker != null && now >= marker.expiresAtMs()) {
			activeHighlight = null;
		}
	}

	private static void recordKill(Mob mob, ResourceKey<Level> dimension, long now) {
		Vec3 pos = mob.position();
		String name = mob.getName() == null ? "" : mob.getName().getString().trim();
		if (name.length() > 48) name = name.substring(0, 47) + "...";
		LastKill killed = new LastKill(pos, name, dimension, now);
		lastKill = killed;
		long pendingUntil = pendingAutopetUntilMs;
		if (pendingUntil > 0L && now <= pendingUntil) {
			pendingAutopetUntilMs = 0L;
			if (Config.testAutopetEnabled) {
				showHighlight(killed, now);
			}
		}
	}

	static void onChatMessage(String raw) {
		if (!Config.testAutopetEnabled || raw == null || raw.isEmpty()) return;
		String plain = stripFormatting(raw).toLowerCase(Locale.ROOT);
		if (!plain.contains(AUTOPET_MARKER)) return;
		long now = System.currentTimeMillis();
		pendingAutopetUntilMs = now + AUTOPET_KILL_WINDOW_MS;
		LastKill killed = lastKill;
		if (killed != null) {
			showHighlight(killed, now);
		}
	}

	private static void showHighlight(LastKill killed, long now) {
		long durationMs = Math.max(1, Config.testHighlightDurationSeconds) * 1000L;
		activeHighlight = new Marker(killed.pos(), killed.name(), killed.dimension(), now + durationMs);
	}

	/** Manual "Probar" button: show the highlight at the last killed mob. */
	public static boolean triggerManual() {
		LastKill killed = lastKill;
		if (killed == null) return false;
		showHighlight(killed, System.currentTimeMillis());
		return true;
	}

	/** Clears the active highlight without forgetting the last killed mob. */
	public static void clearHighlight() {
		activeHighlight = null;
		pendingAutopetUntilMs = 0L;
	}

	/** Clears the active highlight, tracked attacks and the last killed mob. */
	public static void clearAll() {
		attackedMobs.clear();
		lastKill = null;
		activeHighlight = null;
		pendingAutopetUntilMs = 0L;
	}

	static LastKill lastKilled() {
		return lastKill;
	}

	static long highlightRemainingMs() {
		Marker marker = activeHighlight;
		if (marker == null) return 0L;
		long remaining = marker.expiresAtMs() - System.currentTimeMillis();
		if (remaining <= 0L) {
			activeHighlight = null;
			return 0L;
		}
		return remaining;
	}

	/** Called from {@code LevelRenderEvents.BEFORE_GIZMOS} while the gizmo collector is active. */
	private static void renderHighlight() {
		Marker marker = activeHighlight;
		if (marker == null) return;
		long now = System.currentTimeMillis();
		if (now >= marker.expiresAtMs()) {
			activeHighlight = null;
			return;
		}
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc == null ? null : mc.level;
		if (level == null || !marker.dimension().equals(level.dimension())) return;

		float size = Math.max(0.5f, Math.min(3.0f, Config.testHighlightSizePercent / 100f));
		double halfWidth = 1.5 * size;
		double height = 3.0 * size;
		Vec3 base = marker.pos();

		int stroke = 0xFFFFC857;
		int fill = 0x33FFC857;
		AABB box = new AABB(
				base.x - halfWidth, base.y, base.z - halfWidth,
				base.x + halfWidth, base.y + height, base.z + halfWidth
		);
		Gizmos.cuboid(box, GizmoStyle.strokeAndFill(stroke, 3.0f, fill)).setAlwaysOnTop();
		Gizmos.circle(new Vec3(base.x, base.y + 0.04, base.z), (float) halfWidth,
				GizmoStyle.stroke(stroke, 3.5f)).setAlwaysOnTop();
		Gizmos.line(base.add(0.0, height, 0.0), base.add(0.0, height + 3.0, 0.0),
				stroke).setAlwaysOnTop();

		float textScale = Math.max(0.6f, Math.min(2.5f, size));
		Gizmos.billboardText(I18n.testHologramTitle(), base.add(0.0, height + 1.0, 0.0),
				TextGizmo.Style.forColorAndCentered(0xFFFFF0B0).withScale(1.15f * textScale)).setAlwaysOnTop();
		if (!marker.name().isEmpty()) {
			Gizmos.billboardText(marker.name(), base.add(0.0, height + 0.62, 0.0),
					TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(0.9f * textScale)).setAlwaysOnTop();
		}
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
