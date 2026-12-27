package com.cointoss.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.cointoss.TooltipScroll;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.resources.Identifier;

@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin {
	@Inject(
			method = "tooltip(Lnet/minecraft/client/gui/Font;Ljava/util/List;IILnet/minecraft/client/gui/screens/inventory/tooltip/ClientTooltipPositioner;Lnet/minecraft/resources/Identifier;)V",
			at = @At("HEAD"),
			cancellable = true
	)
	private void cointoss$scrollTooltip(Font font, List<ClientTooltipComponent> components,
			int mouseX, int mouseY, ClientTooltipPositioner positioner, Identifier id, CallbackInfo ci) {
		GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
		if (TooltipScroll.renderTooltip(self, font, components, mouseX, mouseY, positioner, id)) {
			ci.cancel();
		}
	}
}
