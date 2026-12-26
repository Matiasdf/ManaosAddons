package com.cointoss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cointoss.TestBossHighlight;

import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

/**
 * Observes incoming level particle packets on the client main thread so the
 * TEST tab can detect a large {@code minecraft:witch} particle burst (boss
 * spawn) and place the red boss-spawn waypoint there.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
	@Inject(
			method = "handleParticleEvent(Lnet/minecraft/network/protocol/game/ClientboundLevelParticlesPacket;)V",
			at = @At("TAIL")
	)
	private void cointoss$onParticleEvent(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
		try {
			TestBossHighlight.onParticlePacket(packet);
		} catch (Throwable ignored) {
		}
	}
}
