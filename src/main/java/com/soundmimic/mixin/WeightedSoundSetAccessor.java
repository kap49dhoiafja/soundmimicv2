package com.soundmimic.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundContainer;
import net.minecraft.client.sound.WeightedSoundSet;

/** Gives access to every .ogg variant behind a sound event. */
@Mixin(WeightedSoundSet.class)
public interface WeightedSoundSetAccessor {
    @Accessor("sounds")
    List<SoundContainer<Sound>> soundmimic$sounds();
}
