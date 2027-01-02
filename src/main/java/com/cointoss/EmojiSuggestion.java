package com.cointoss;

import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.Message;

/**
 * A chat emoji suggestion whose visible text starts with the emoji preview
 * (for example {@code 😋 :yum:}) while Tab completion still inserts only the
 * plain {@code :shortcode:} text into the chat input.
 */
public final class EmojiSuggestion extends Suggestion {
	private final String shortcode;

	public EmojiSuggestion(StringRange range, String shortcode, String preview, Message tooltip) {
		super(range, preview, tooltip);
		this.shortcode = shortcode;
	}

	public String getShortcode() {
		return shortcode;
	}

	@Override
	public String apply(String input) {
		StringRange range = getRange();
		return input.substring(0, range.getStart()) + shortcode + input.substring(range.getEnd());
	}
}
