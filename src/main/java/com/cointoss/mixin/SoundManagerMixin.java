package com.cointoss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.cointoss.RagnarockHud;

import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundManager;

/**
 * Intercepts sound playback so the optional Ragnarock setting can mute the
 * default wolf howl ({@code wolf.howl1}/{@code wolf.howl2}) for the next few
 * seconds after the {@code CASTING IN 1s} action bar. The muted howl still
 * counts as the Ragnarock cast so the mod's own sound and HUD keep working.
 */
@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
	@Inject(
			method = "play(Lnet/minecraft/client/resources/sounds/SoundInstance;)Lnet/minecraft/client/sounds/SoundEngine$PlayResult;",
			at = @At("HEAD"),
			cancellable = true
	)
	private void cointoss$muteDefaultWolfHowl(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
		long now = System.currentTimeMillis();
		if (RagnarockHud.shouldMuteDefaultWolfHowl(sound, now)) {
			RagnarockHud.onDefaultWolfHowlMuted(now);
			cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
		}
	}

	@Inject(method = "playDelayed", at = @At("HEAD"), cancellable = true)
	private void cointoss$muteDelayedDefaultWolfHowl(SoundInstance sound, int delay, CallbackInfo ci) {
		long now = System.currentTimeMillis();
		if (RagnarockHud.shouldMuteDefaultWolfHowl(sound, now)) {
			RagnarockHud.onDefaultWolfHowlMuted(now);
			ci.cancel();
		}
	}
}
