package com.cointoss.mixin;

import com.cointoss.BlockChanger;
import net.minecraft.client.renderer.chunk.RenderSectionRegion;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Client-only visual hook used while chunk section meshes are compiled: returns
 * the Block Changer replacement state (if any) instead of the real block state.
 * It never modifies the world or sends anything to the server.
 */
@Mixin(RenderSectionRegion.class)
public abstract class RenderSectionRegionMixin {
	@Inject(method = "getBlockState", at = @At("RETURN"), cancellable = true)
	private void cointoss$blockChangerState(BlockPos pos, CallbackInfoReturnable<BlockState> cir) {
		try {
			BlockState original = cir.getReturnValue();
			if (original == null) return;
			BlockState replaced = BlockChanger.replacementFor(pos, original);
			if (replaced != null && replaced != original) {
				cir.setReturnValue(replaced);
			}
		} catch (Throwable ignored) {
		}
	}
}
