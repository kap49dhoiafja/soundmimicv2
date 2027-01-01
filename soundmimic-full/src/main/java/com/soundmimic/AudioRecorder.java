package com.soundmimic;

import java.io.ByteArrayOutputStream;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.TargetDataLine;

import com.soundmimic.audio.AudioClip;
import com.soundmimic.audio.AudioCodec;

/** Records 16-bit mono 44.1 kHz audio from the default microphone on a background thread. */
public final class AudioRecorder {
    public static final int SAMPLE_RATE = 44100;
    private static final int MAX_BYTES = SAMPLE_RATE * 2 * AudioCodec.MAX_SECONDS;

    private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    private volatile boolean recording;
    private TargetDataLine line;
    private Thread thread;

    public void start() throws LineUnavailableException {
        if (recording) return;
        AudioFormat format = new AudioFormat(SAMPLE_RATE, 16, 1, true, false);
        try {
            line = AudioSystem.getTargetDataLine(format);
            line.open(format);
        } catch (IllegalArgumentException | SecurityException e) {
            throw new LineUnavailableException(e.getMessage());
        }
        synchronized (buffer) {
            buffer.reset();
        }
        line.start();
        recording = true;
        TargetDataLine active = line;
        thread = new Thread(() -> {
            byte[] chunk = new byte[2048];
            while (recording) {
                int read = active.read(chunk, 0, chunk.length);
                synchronized (buffer) {
                    buffer.write(chunk, 0, Math.min(read, MAX_BYTES - buffer.size()));
                    if (buffer.size() >= MAX_BYTES) recording = false;
                }
            }
        }, "SoundMimic-Recorder");
        thread.setDaemon(true);
        thread.start();
    }

    /** Stops capture and releases the microphone. Safe to call more than once. */
    public AudioClip stop() {
        recording = false;
        if (line != null) {
            line.stop();
            try {
                if (thread != null) thread.join(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            line.close();
            line = null;
            thread = null;
        }
        return snapshot();
    }

    /** False once stopped, including when the time limit was reached. */
    public boolean isRecording() {
        return recording;
    }

    public AudioClip snapshot() {
        synchronized (buffer) {
            byte[] bytes = buffer.toByteArray();
            return AudioClip.fromLittleEndian(bytes, bytes.length, SAMPLE_RATE);
        }
    }
}
