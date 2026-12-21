package com.cointoss;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

public final class DirectUiSoundInstance extends AbstractSoundInstance {
	public DirectUiSoundInstance(SoundEvent event, float pitch, float volume) {
		super(event, SoundSource.MASTER, RandomSource.create());
		this.pitch = pitch;
		this.volume = volume;
		this.x = 0.0;
		this.y = 0.0;
		this.z = 0.0;
		this.looping = false;
		this.delay = 0;
		this.attenuation = Attenuation.NONE;
		this.relative = true;
	}
}