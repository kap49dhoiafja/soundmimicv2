package com.soundmimic.audio;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

import javax.sound.sampled.AudioFileFormat;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

/** Network compression (IMA ADPCM + DEFLATE, about 4:1 or better) and WAV encoding. */
public final class AudioCodec {
    public static final int MAX_SECONDS = 5;
    public static final int MAX_SAMPLE_RATE = 48000;
    /** Upper bound of one compressed clip on the wire. */
    public static final int MAX_COMPRESSED_BYTES = 200_000;

    private static final int[] STEPS = {
        7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66,
        73, 80, 88, 97, 107, 118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408,
        449, 494, 544, 598, 658, 724, 796, 876, 963, 1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066,
        2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484, 7132, 7845, 8630,
        9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767
    };
    private static final int[] INDEX_SHIFT = {-1, -1, -1, -1, 2, 4, 6, 8};

    private AudioCodec() {}

    public static byte[] compress(AudioClip clip) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes))) {
            short[] s = clip.samples();
            out.writeInt(clip.sampleRate());
            out.writeInt(s.length);
            int predictor = 0;
            int index = 0;
            int pending = -1;
            for (short sample : s) {
                int step = STEPS[index];
                int diff = sample - predictor;
                int code = 0;
                if (diff < 0) {
                    code = 8;
                    diff = -diff;
                }
                code |= Math.min(7, diff * 4 / step);
                predictor = predict(predictor, step, code);
                index = Math.max(0, Math.min(88, index + INDEX_SHIFT[code & 7]));
                if (pending < 0) {
                    pending = code;
                } else {
                    out.writeByte(pending | (code << 4));
                    pending = -1;
                }
            }
            if (pending >= 0) out.writeByte(pending);
        }
        return bytes.toByteArray();
    }

    /** Decodes a clip, rejecting anything longer than the limits (data may come from another player). */
    public static AudioClip decompress(byte[] data) throws IOException {
        try (DataInputStream in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(data)))) {
            int rate = in.readInt();
            int count = in.readInt();
            if (rate < 8000 || rate > MAX_SAMPLE_RATE || count <= 0 || count > rate * MAX_SECONDS) {
                throw new IOException("Invalid clip header: rate=" + rate + " samples=" + count);
            }
            short[] out = new short[count];
            int predictor = 0;
            int index = 0;
            int current = 0;
            for (int i = 0; i < count; i++) {
                if ((i & 1) == 0) current = in.readUnsignedByte();
                int code = (i & 1) == 0 ? current & 0xF : current >> 4;
                predictor = predict(predictor, STEPS[index], code);
                index = Math.max(0, Math.min(88, index + INDEX_SHIFT[code & 7]));
                out[i] = (short) predictor;
            }
            return new AudioClip(out, rate);
        }
    }

    private static int predict(int predictor, int step, int code) {
        int delta = step >> 3;
        if ((code & 4) != 0) delta += step;
        if ((code & 2) != 0) delta += step >> 1;
        if ((code & 1) != 0) delta += step >> 2;
        int next = (code & 8) != 0 ? predictor - delta : predictor + delta;
        return Math.max(-32768, Math.min(32767, next));
    }

    public static byte[] toWav(AudioClip clip) throws IOException {
        AudioFormat format = new AudioFormat(clip.sampleRate(), 16, 1, true, false);
        byte[] pcm = clip.toLittleEndian();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (AudioInputStream stream = new AudioInputStream(new ByteArrayInputStream(pcm), format, clip.samples().length)) {
            AudioSystem.write(stream, AudioFileFormat.Type.WAVE, out);
        }
        return out.toByteArray();
    }

    /** Reads the 16-bit mono WAV files written by {@link #toWav}. */
    public static AudioClip fromWav(byte[] wav) throws IOException {
        try (AudioInputStream stream = AudioSystem.getAudioInputStream(new ByteArrayInputStream(wav))) {
            AudioFormat f = stream.getFormat();
            if (f.getChannels() != 1 || f.getSampleSizeInBits() != 16 || f.isBigEndian()) {
                throw new IOException("Unsupported WAV format: " + f);
            }
            byte[] pcm = stream.readNBytes(MAX_SAMPLE_RATE * 2 * MAX_SECONDS);
            return AudioClip.fromLittleEndian(pcm, pcm.length, (int) f.getSampleRate());
        } catch (UnsupportedAudioFileException e) {
            throw new IOException(e);
        }
    }
}
