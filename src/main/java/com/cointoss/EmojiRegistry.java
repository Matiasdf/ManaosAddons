package com.cointoss;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side chat emoji registry.
 *
 * <p>Every unique Twemoji image shipped with the mod is mapped to one Private Use
 * Area codepoint (U+E000..U+EB68). The font overlay in
 * {@code assets/minecraft/font/default.json} draws those codepoints with the
 * {@code assets/cointoss/textures/font/emoji.png} sprite sheet, so flags, ZWJ
 * sequences, skin tones and all other emojis become a single color glyph inside
 * Minecraft's chat.
 *
 * <p>The table in {@code assets/cointoss/emoji/shortcodes.tsv} maps every
 * {@code :shortcode:} name to its PUA glyph. Several names can share one glyph
 * (for example {@code :zero:} and {@code :digit_zero:}).
 */
public final class EmojiRegistry {
	private static final Logger LOGGER = LoggerFactory.getLogger(CoinTossClient.MOD_ID);
	private static final String SHORTCODES_RESOURCE = "/assets/cointoss/emoji/shortcodes.tsv";
	private static final int PUA_START = 0xE000;
	private static final int PUA_END = 0xF8FF;
	private static final int MAX_NAME_LENGTH = 40;

	private static volatile boolean initialized;
	private static Map<String, Character> nameToGlyph = Map.of();
	private static List<String> sortedNames = List.of();

	private EmojiRegistry() {
	}

	/** Loads the shortcode table once; safe to call from any client-side hook. */
	public static void init() {
		if (initialized) return;
		synchronized (EmojiRegistry.class) {
			if (initialized) return;
			Map<String, Character> loaded = new HashMap<>();
			try (InputStream in = EmojiRegistry.class.getResourceAsStream(SHORTCODES_RESOURCE)) {
				if (in == null) {
					LOGGER.warn("Emoji shortcode table not found at {}", SHORTCODES_RESOURCE);
				} else {
					try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
						String line;
						int lineNumber = 0;
						while ((line = reader.readLine()) != null) {
							lineNumber++;
							if (line.isBlank()) continue;
							String[] parts = line.split("\t");
							if (parts.length < 2) {
								LOGGER.warn("Ignoring malformed emoji shortcode line {}: {}", lineNumber, line);
								continue;
							}
							String name = parts[0].trim().toLowerCase(Locale.ROOT);
							try {
								int cp = Integer.parseInt(parts[1].trim(), 16);
								if (cp < PUA_START || cp > PUA_END) {
									LOGGER.warn("Ignoring emoji shortcode with out-of-range glyph on line {}: {}", lineNumber, line);
									continue;
								}
								loaded.put(name, (char) cp);
							} catch (NumberFormatException ex) {
								LOGGER.warn("Ignoring emoji shortcode with invalid glyph on line {}: {}", lineNumber, line);
							}
						}
					}
				}
			} catch (Exception ex) {
				LOGGER.warn("Failed to load emoji shortcode table", ex);
			}

			List<String> names = new ArrayList<>(loaded.keySet());
			Collections.sort(names);
			nameToGlyph = Collections.unmodifiableMap(loaded);
			sortedNames = Collections.unmodifiableList(names);
			initialized = true;
			LOGGER.info("Loaded {} emoji shortcode names ({} unique glyphs)", loaded.size(), uniqueGlyphCount());
		}
	}

	private static int uniqueGlyphCount() {
		return (int) nameToGlyph.values().stream().distinct().count();
	}

	private static void ensureInitialized() {
		if (!initialized) init();
	}

	/** Returns the PUA glyph assigned to a shortcode name (without colons), or null. */
	public static Character glyphForName(String name) {
		ensureInitialized();
		if (name == null) return null;
		return nameToGlyph.get(name.toLowerCase(Locale.ROOT));
	}

	/** Names beginning with {@code prefix}, in alphabetical order. */
	public static List<String> suggestNames(String prefix) {
		ensureInitialized();
		if (prefix == null || prefix.isEmpty()) return List.of();
		String lower = prefix.toLowerCase(Locale.ROOT);
		List<String> matches = new ArrayList<>();
		for (String name : sortedNames) {
			if (name.startsWith(lower)) matches.add(name);
		}
		return matches;
	}

	static int nameCount() {
		ensureInitialized();
		return nameToGlyph.size();
	}

	static boolean isNameChar(char c) {
		return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
	}

	/**
	 * Finds a partially typed shortcode immediately before the cursor.
	 * {@code "hello :plea"} with the cursor at the end returns start=6, prefix="plea".
	 */
	public static Token findCompletionToken(String text, int cursor) {
		ensureInitialized();
		if (text == null || cursor <= 0 || cursor > text.length()) return null;
		int i = cursor;
		while (i > 0 && isNameChar(text.charAt(i - 1))) i--;
		if (i == 0 || text.charAt(i - 1) != ':') return null;
		if (cursor - i <= 0 || cursor - i > MAX_NAME_LENGTH) return null;
		int start = i - 1;
		return new Token(start, text.substring(i, cursor).toLowerCase(Locale.ROOT));
	}

	/** Replaces every valid {@code :shortcode:} in plain text with its PUA glyph. */
	public static String replaceShortcodes(String text) {
		if (text == null || text.length() < 3) return text;
		ensureInitialized();
		if (nameToGlyph.isEmpty()) return text;

		StringBuilder out = null;
		int len = text.length();
		int i = 0;
		while (i < len) {
			char c = text.charAt(i);
			if (c == ':') {
				int j = i + 1;
				int maxEnd = Math.min(len, i + 1 + MAX_NAME_LENGTH);
				while (j < maxEnd && isNameChar(text.charAt(j))) j++;
				if (j > i + 1 && j < len && text.charAt(j) == ':') {
					String candidate = text.substring(i + 1, j).toLowerCase(Locale.ROOT);
					Character glyph = nameToGlyph.get(candidate);
					if (glyph != null) {
						if (out == null) {
							out = new StringBuilder(len);
							out.append(text, 0, i);
						}
						out.append(glyph.charValue());
						i = j + 1;
						continue;
					}
				}
			}
			if (out != null) out.append(c);
			i++;
		}
		return out == null ? text : out.toString();
	}

	/**
	 * Rewrites the text parts of a chat {@link Component} into emoji glyphs while
	 * preserving its styles, click/hover events, siblings and translation args.
	 */
	public static Component transformComponent(Component component) {
		if (component == null) return null;
		ensureInitialized();
		if (nameToGlyph.isEmpty()) return component;
		return transform(component);
	}

	private static Component transform(Component component) {
		boolean changed = false;
		ComponentContents contents = component.getContents();
		ComponentContents newContents = contents;

		if (contents instanceof PlainTextContents plain) {
			String original = plain.text();
			String replaced = original.indexOf(':') < 0 ? original : replaceShortcodes(original);
			if (replaced != original) {
				newContents = PlainTextContents.create(replaced);
				changed = true;
			}
		} else if (contents instanceof TranslatableContents translatable) {
			Object[] args = translatable.getArgs();
			Object[] newArgs = null;
			for (int i = 0; i < args.length; i++) {
				Object arg = args[i];
				Object replacement = arg;
				if (arg instanceof Component child) {
					Component transformed = transform(child);
					if (transformed != child) replacement = transformed;
				} else if (arg instanceof String s) {
					String replaced = replaceShortcodes(s);
					if (replaced != s) replacement = replaced;
				}
				if (replacement != arg) {
					if (newArgs == null) newArgs = args.clone();
					newArgs[i] = replacement;
				}
			}
			if (newArgs != null) {
				newContents = new TranslatableContents(translatable.getKey(), translatable.getFallback(), newArgs);
				changed = true;
			}
		}

		List<Component> siblings = component.getSiblings();
		List<Component> newSiblings = null;
		for (int i = 0; i < siblings.size(); i++) {
			Component sibling = siblings.get(i);
			Component transformed = transform(sibling);
			if (transformed != sibling) {
				if (newSiblings == null) {
					newSiblings = new ArrayList<>(siblings.size());
					newSiblings.addAll(siblings.subList(0, i));
				}
				newSiblings.add(transformed);
			} else if (newSiblings != null) {
				newSiblings.add(sibling);
			}
		}

		if (!changed && newSiblings == null) return component;

		MutableComponent result = MutableComponent.create(newContents).setStyle(component.getStyle());
		List<Component> outputSiblings = newSiblings != null ? newSiblings : siblings;
		for (Component sibling : outputSiblings) {
			result.append(sibling);
		}
		return result;
	}

	/** A partially typed shortcode token before the cursor. */
	public record Token(int start, String prefix) {
	}
}
