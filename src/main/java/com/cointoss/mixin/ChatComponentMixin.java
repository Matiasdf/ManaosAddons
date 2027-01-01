package com.cointoss.mixin;

import com.cointoss.EmojiRegistry;

import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Turns {@code :shortcode:} text into emoji glyphs for every message that enters
 * the chat component (player chat, system messages and locally replayed lines).
 */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@ModifyVariable(
			method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V",
			at = @At("HEAD"),
			argsOnly = true
	)
	private Component cointoss$emojifyChatMessage(Component message) {
		return EmojiRegistry.transformComponent(message);
	}
}
