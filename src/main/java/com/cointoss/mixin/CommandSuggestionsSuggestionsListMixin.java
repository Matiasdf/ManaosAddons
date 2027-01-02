package com.cointoss.mixin;

import com.cointoss.EmojiSuggestion;
import com.mojang.brigadier.suggestion.Suggestion;
import net.minecraft.client.gui.components.CommandSuggestions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * {@link EmojiSuggestion} shows an emoji preview in front of the shortcode
 * ({@code 😋 :yum:}), so its display text is longer than the shortcode that
 * Tab completion actually inserts. Vanilla computes the new cursor position
 * from {@code suggestion.getText().length()}, which would leave the cursor a
 * couple of characters too far right when completing in the middle of a
 * message. Use the plain shortcode length for emoji suggestions instead.
 */
@Mixin(CommandSuggestions.SuggestionsList.class)
public abstract class CommandSuggestionsSuggestionsListMixin {
	@Redirect(
			method = "useSuggestion",
			at = @At(
					value = "INVOKE",
					target = "Lcom/mojang/brigadier/suggestion/Suggestion;getText()Ljava/lang/String;"
			)
	)
	private String cointoss$completionTextLength(Suggestion suggestion) {
		if (suggestion instanceof EmojiSuggestion emoji) {
			return emoji.getShortcode();
		}
		return suggestion.getText();
	}
}
