package com.soundmimic.client;

import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundManager;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.floatprovider.ConstantFloatProvider;
import net.minecraft.util.math.random.Random;

/** A sound instance backed by a {@link ClipBank} entry instead of sounds.json. */
public final class RecordedSound extends AbstractSoundInstance {

    private RecordedSound(Identifier clip, SoundCategory category) {
        super(clip, category, Random.create());
    }

    /** Positioned in the world. */
    public static RecordedSound at(Identifier clip, SoundCategory category, double x, double y, double z,
                                   float volume, float pitch) {
        RecordedSound s = new RecordedSound(clip, category);
        s.x = x;
        s.y = y;
        s.z = z;
        s.volume = volume;
        s.pitch = pitch;
        return s;
    }

    /** Played straight into the listener's ears, for the GUI. */
    public static RecordedSound preview(Identifier clip) {
        RecordedSound s = new RecordedSound(clip, SoundCategory.MASTER);
        s.volume = 1f;
        s.pitch = 1f;
        s.relative = true;
        s.attenuationType = AttenuationType.NONE;
        return s;
    }

    @Override
    public WeightedSoundSet getSoundSet(SoundManager manager) {
        this.sound = new Sound(this.id, ConstantFloatProvider.create(1f), ConstantFloatProvider.create(1f),
            1, Sound.RegistrationType.FILE, false, false, 16);
        WeightedSoundSet set = new WeightedSoundSet(this.id, null);
        set.add(this.sound);
        return set;
    }
}
