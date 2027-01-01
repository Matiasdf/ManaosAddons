package com.cointoss.mixin;

import com.cointoss.BlockChanger;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Optional Sodium compatibility hook. Sodium builds chunk meshes from its own
 * {@code LevelSlice} snapshot instead of vanilla's {@code RenderSectionRegion},
 * so the vanilla mixin alone has no visual effect while Sodium is installed.
 * Every block/neighbor state lookup in Sodium's mesher goes through
 * {@code LevelSlice.getBlockState(int, int, int)}; replacing the returned state
 * there makes the chunk mesh use the configured visual block with no impact on
 * the real world, collisions, raycasts or packets.
 *
 * <p>Targeted by name (no compile-time Sodium dependency) and marked
 * {@code @Pseudo} + {@code require = 0} so the mod still loads when Sodium is
 * absent or the method changes in another Sodium version.
 */
@Pseudo
@Mixin(targets = "net.caffeinemc.mods.sodium.client.world.LevelSlice")
public abstract class SodiumLevelSliceMixin {
	@Inject(
			method = "getBlockState(III)Lnet/minecraft/world/level/block/state/BlockState;",
			at = @At("RETURN"),
			cancellable = true,
			require = 0,
			remap = false
	)
	private void cointoss$blockChangerState(int x, int y, int z, CallbackInfoReturnable<BlockState> cir) {
		try {
			BlockState original = cir.getReturnValue();
			if (original == null) return;
			BlockState replaced = BlockChanger.replacementFor(x, y, z, original);
			if (replaced != null && replaced != original) {
				cir.setReturnValue(replaced);
			}
		} catch (Throwable ignored) {
		}
	}
}
