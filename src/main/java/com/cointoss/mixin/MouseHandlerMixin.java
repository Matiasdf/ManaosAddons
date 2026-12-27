package com.cointoss.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.cointoss.TooltipScroll;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Redirect(
			method = "onScroll",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;mouseScrolled(DDDD)Z")
	)
	private boolean cointoss$scrollTooltip(Screen screen, double mouseX, double mouseY,
			double horizontalAmount, double verticalAmount) {
		if (TooltipScroll.handleMouseWheel(verticalAmount)) return true;
		return screen.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
	}
}
