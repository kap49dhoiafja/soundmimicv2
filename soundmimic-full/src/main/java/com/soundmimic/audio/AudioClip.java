package com.soundmimic.audio;

/** Mono 16-bit PCM audio. */
public record AudioClip(short[] samples, int sampleRate) {

    public double seconds() {
        return sampleRate == 0 ? 0 : samples.length / (double) sampleRate;
    }

    public boolean isEmpty() {
        return samples.length == 0;
    }

    public AudioClip truncate(double maxSeconds) {
        int max = (int) (maxSeconds * sampleRate);
        if (samples.length <= max) return this;
        short[] out = new short[max];
        System.arraycopy(samples, 0, out, 0, max);
        return new AudioClip(out, sampleRate);
    }

    /** Cuts leading and trailing silence, keeping a few milliseconds of padding. */
    public AudioClip trimSilence() {
        int peak = peak();
        if (peak < 300) return new AudioClip(new short[0], sampleRate);
        int threshold = Math.max(200, peak / 25);
        int start = 0;
        int end = samples.length - 1;
        while (start < samples.length && Math.abs(samples[start]) < threshold) start++;
        while (end > start && Math.abs(samples[end]) < threshold) end--;
        int pad = sampleRate / 100;
        start = Math.max(0, start - pad);
        end = Math.min(samples.length - 1, end + pad);
        short[] out = new short[Math.max(0, end - start + 1)];
        System.arraycopy(samples, start, out, 0, out.length);
        return new AudioClip(out, sampleRate);
    }

    /** Scales the clip so its loudest sample sits near full scale (gain capped at 8x). */
    public AudioClip normalize() {
        int peak = peak();
        if (peak == 0) return this;
        double gain = Math.min(8.0, 29000.0 / peak);
        short[] out = new short[samples.length];
        for (int i = 0; i < samples.length; i++) {
            out[i] = (short) Math.max(-32768, Math.min(32767, Math.round(samples[i] * gain)));
        }
        return new AudioClip(out, sampleRate);
    }

    public int peak() {
        int peak = 0;
        for (short s : samples) peak = Math.max(peak, Math.abs((int) s));
        return peak;
    }

    public static AudioClip fromLittleEndian(byte[] pcm, int length, int sampleRate) {
        short[] out = new short[length / 2];
        for (int i = 0; i < out.length; i++) {
            out[i] = (short) ((pcm[i * 2] & 0xFF) | (pcm[i * 2 + 1] << 8));
        }
        return new AudioClip(out, sampleRate);
    }

    public byte[] toLittleEndian() {
        byte[] out = new byte[samples.length * 2];
        for (int i = 0; i < samples.length; i++) {
            out[i * 2] = (byte) samples[i];
            out[i * 2 + 1] = (byte) (samples[i] >> 8);
        }
        return out;
    }
}
