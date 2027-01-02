package com.cointoss.mixin;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import com.cointoss.EmojiRegistry;
import com.cointoss.EmojiSuggestion;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Adds {@code :shortcode:} suggestions to the chat input. Typing {@code :plea}
 * shows the matching emoji names and Tab completes/cycles them using vanilla's
 * suggestion list.
 */
@Mixin(CommandSuggestions.class)
public abstract class CommandSuggestionsMixin {
	@Shadow
	@Final
	private Screen screen;

	@Shadow
	@Final
	private EditBox input;

	@Shadow
	private boolean allowSuggestions;

	@Shadow
	@Nullable
	private CompletableFuture<Suggestions> pendingSuggestions;

	@Shadow
	public abstract void showSuggestions(boolean immediateNarration);

	@Inject(method = "updateCommandInfo", at = @At("TAIL"))
	private void cointoss$suggestEmojiShortcodes(CallbackInfo ci) {
		if (!(this.screen instanceof ChatScreen)) return;
		String value = this.input.getValue();
		// Slash commands keep their normal command suggestions.
		if (value.startsWith("/")) return;

		int cursor = this.input.getCursorPosition();
		EmojiRegistry.Token token = EmojiRegistry.findCompletionToken(value, cursor);
		if (token == null) return;

		List<String> names = EmojiRegistry.suggestNames(token.prefix());
		if (names.isEmpty()) return;

		StringRange range = StringRange.between(token.start(), cursor);
		List<Suggestion> suggestions = new ArrayList<>(names.size());
		for (String name : names) {
			String shortcode = ":" + name + ":";
			Character glyph = EmojiRegistry.glyphForName(name);
			String preview = glyph != null ? String.valueOf(glyph.charValue()) + " " + shortcode : shortcode;
			suggestions.add(new EmojiSuggestion(range, shortcode, preview, Component.literal(shortcode)));
		}

		this.pendingSuggestions = CompletableFuture.completedFuture(new Suggestions(range, suggestions));
		if (this.allowSuggestions && Minecraft.getInstance().options.autoSuggestions().get()) {
			this.showSuggestions(false);
		}
	}
}
