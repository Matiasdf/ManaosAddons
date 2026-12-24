package com.cointoss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.cointoss.Config;

import net.minecraft.client.CameraType;
import net.minecraft.client.renderer.GameRenderer;

/**
 * Hud option: keep rendering the vanilla first-person hand/item while the
 * camera is in third person (F5), so it stays attached to the screen as if
 * the player were in first person. Vanilla only has to answer "first person?"
 * with true; the rest of the render path (sleeping, HUD hidden, spectator,
 * bobbing, item usage animations...) is reused untouched.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Redirect(
			method = "renderItemInHand",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/CameraType;isFirstPerson()Z")
	)
	private boolean cointoss$showFirstPersonHandsInThirdPerson(CameraType cameraType) {
		return cameraType.isFirstPerson() || Config.hudShowHeldItemThirdPerson;
	}
}
