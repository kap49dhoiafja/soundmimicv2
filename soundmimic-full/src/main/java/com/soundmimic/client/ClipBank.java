package com.soundmimic.client;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.sound.sampled.AudioFormat;

import com.soundmimic.SoundMimicMod;
import com.soundmimic.audio.AudioClip;
import com.soundmimic.storage.SoundKey;

import net.minecraft.client.sound.StaticSound;
import net.minecraft.util.Identifier;

/**
 * Recordings held in memory, addressed by the sound file they stand in for.
 * Freed buffers are kept for a while because a sound may still be playing them.
 */
public final class ClipBank {
    private static final int KEEP_RETIRED = 16;

    /** Keyed by resource path, e.g. minecraft:sounds/step/grass1.ogg. */
    private static final Map<Identifier, AudioClip> CLIPS = new HashMap<>();
    private static final Map<Identifier, StaticSound> BUFFERS = new HashMap<>();
    private static final Map<String, Identifier> DUBBED = new HashMap<>();
    private static final Deque<StaticSound> RETIRED = new ArrayDeque<>();
    private static int counter;

    private ClipBank() {}

    public static synchronized void put(String key, AudioClip clip) {
        if (!SoundKey.isValid(key)) return;
        Identifier file = Identifier.of(SoundKey.file(key));
        retire(file);
        CLIPS.put(file, clip);
        DUBBED.put(key, file);
    }

    public static synchronized void remove(String key) {
        Identifier file = DUBBED.remove(key);
        if (file == null || DUBBED.containsValue(file)) return;
        CLIPS.remove(file);
        retire(file);
    }

    public static synchronized AudioClip dubbed(Identifier file) {
        return CLIPS.get(file);
    }

    public static synchronized void reset(boolean all) {
        List<String> keys = DUBBED.keySet().stream().filter(k -> all || SoundKey.isBlock(k)).toList();
        keys.forEach(ClipBank::remove);
    }

    /** Registers a preview clip and returns its sound id (without sounds/ and .ogg). */
    public static synchronized Identifier temporary(AudioClip clip) {
        Identifier id = Identifier.of(SoundMimicMod.MOD_ID, "clip/" + (++counter));
        CLIPS.put(toFile(id), clip);
        if (counter > 4) {
            Identifier old = toFile(Identifier.of(SoundMimicMod.MOD_ID, "clip/" + (counter - 4)));
            CLIPS.remove(old);
            retire(old);
        }
        return id;
    }

    private static Identifier toFile(Identifier id) {
        return Identifier.of(id.getNamespace(), "sounds/" + id.getPath() + ".ogg");
    }

    public static synchronized StaticSound staticSound(Identifier file) {
        AudioClip clip = CLIPS.get(file);
        if (clip == null) return null;
        return BUFFERS.computeIfAbsent(file, f -> {
            byte[] pcm = clip.toLittleEndian();
            ByteBuffer data = ByteBuffer.allocateDirect(pcm.length).order(ByteOrder.nativeOrder());
            data.put(pcm).flip();
            return new StaticSound(data, new AudioFormat(clip.sampleRate(), 16, 1, true, false));
        });
    }

    private static void retire(Identifier file) {
        StaticSound buffer = BUFFERS.remove(file);
        if (buffer != null) RETIRED.add(buffer);
        while (RETIRED.size() > KEEP_RETIRED) RETIRED.poll().close();
    }

    public static synchronized void releaseBuffers() {
        BUFFERS.values().forEach(StaticSound::close);
        BUFFERS.clear();
        RETIRED.forEach(StaticSound::close);
        RETIRED.clear();
    }

    public static synchronized void clear() {
        reset(true);
    }
}
