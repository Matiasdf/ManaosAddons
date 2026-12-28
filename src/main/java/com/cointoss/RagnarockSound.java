package com.cointoss;

import java.util.Locale;

import net.minecraft.resources.Identifier;

/** Selectable Minecraft sounds for the Ragnarock cast, played locally. */
public enum RagnarockSound {
	AMETHYST_BREAK("block.amethyst.break1", "minecraft:sounds/block/amethyst/break1.ogg"),
	NOTE_BELL("sounds.note.bell", "minecraft:sounds/note/bell.ogg"),
	NOTE_BIT("sounds.note.bit", "minecraft:sounds/note/bit.ogg"),
	NOTE_HARP("sounds.note.harp", "minecraft:sounds/note/harp.ogg"),
	NOTE_IRON_XYLOPHONE("sounds.note.iron_xylophone", "minecraft:sounds/note/iron_xylophone.ogg"),
	WOLF_HURT("entity.wolf.hurt1", "minecraft:sounds/mob/wolf/classic/hurt1.ogg"),
	CAT_MEOW3("entity.cat.meow3", "minecraft:sounds/mob/cat/meow3.ogg"),
	CAT_MEOW4("entity.cat.meow4", "minecraft:sounds/mob/cat/meow4.ogg"),
	BELL_USE("block.bell.bell_use01", "minecraft:sounds/block/bell/bell_use01.ogg"),
	SUCCESSFUL_HIT("sounds.random.successful_hit", "minecraft:sounds/random/successful_hit.ogg"),
	ENDERMEN_HIT1("entity.endermen.hit1", "minecraft:sounds/mob/endermen/hit1.ogg"),
	ENDERDRAGON_HIT1("entity.enderdragon.hit1", "minecraft:sounds/mob/enderdragon/hit1.ogg"),
	TRIDENT_GROUND_IMPACT1("item.trident.ground_impact1", "minecraft:sounds/item/trident/ground_impact1.ogg"),
	TRIDENT_THUNDER1("item.trident.thunder1", "minecraft:sounds/item/trident/thunder1.ogg"),
	TRIDENT_RETURN1("item.trident.return1", "minecraft:sounds/item/trident/return1.ogg"),
	END_PORTAL_EYEPLACE1("block.end_portal.eyeplace1", "minecraft:sounds/block/end_portal/eyeplace1.ogg"),
	LAND_DEATH("land_death", "minecraft:sounds/mob/guardian/land_death.ogg");

	public static final String DEFAULT_KEY = AMETHYST_BREAK.key;
	private static final RagnarockSound[] VALUES = values();

	private final String key;
	private final Identifier file;

	RagnarockSound(String key, String file) {
		this.key = key;
		this.file = Identifier.fromNamespaceAndPath("minecraft", pathOf(file));
	}

	private static String pathOf(String file) {
		int colon = file.indexOf(':');
		return colon >= 0 ? file.substring(colon + 1) : file;
	}

	public String key() {
		return key;
	}

	public Identifier file() {
		return file;
	}

	/** Resolves a stored key, falling back to the default sound. */
	public static RagnarockSound byKey(String key) {
		if (key != null) {
			String k = key.trim().toLowerCase(Locale.ROOT);
			for (RagnarockSound s : VALUES) {
				if (s.key.equals(k)) return s;
			}
		}
		return AMETHYST_BREAK;
	}

	/** Cycles through the list by {@code delta} positions (wraps around). */
	public static RagnarockSound cycle(String key, int delta) {
		int idx = byKey(key).ordinal() + delta;
		idx %= VALUES.length;
		if (idx < 0) idx += VALUES.length;
		return VALUES[idx];
	}
}
