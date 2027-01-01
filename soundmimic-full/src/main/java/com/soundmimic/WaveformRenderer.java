package com.soundmimic;

import com.soundmimic.audio.AudioClip;

import net.minecraft.client.gui.DrawContext;

/** Draws peak amplitude per pixel column, scaled to the clip's own loudest sample. */
public final class WaveformRenderer {
    public static final int BLUE = 0xFF3D9BFF;
    public static final int ORANGE = 0xFFFF9A2E;

    private WaveformRenderer() {}

    public static void draw(DrawContext context, AudioClip clip, int x, int y, int width, int height, int color) {
        context.fill(x, y, x + width, y + height, 0xC0101018);
        int middle = y + height / 2;
        context.fill(x, middle, x + width, middle + 1, 0x40FFFFFF);
        if (clip == null || clip.isEmpty()) return;
        short[] samples = clip.samples();
        double scale = (height / 2.0 - 1) / Math.max(1000, clip.peak());
        for (int column = 0; column < width; column++) {
            int from = (int) ((long) column * samples.length / width);
            int to = Math.min(samples.length, Math.max(from + 1, (int) ((long) (column + 1) * samples.length / width)));
            int peak = 0;
            for (int i = from; i < to; i++) peak = Math.max(peak, Math.abs((int) samples[i]));
            int half = (int) Math.round(peak * scale);
            if (half > 0) context.fill(x + column, middle - half, x + column + 1, middle + half + 1, color);
        }
    }
}
