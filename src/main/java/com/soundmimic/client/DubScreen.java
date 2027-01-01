package com.soundmimic.client;

import java.io.IOException;
import java.util.List;

import javax.sound.sampled.LineUnavailableException;

import com.soundmimic.AudioRecorder;
import com.soundmimic.SoundMimicClient;
import com.soundmimic.SoundMimicMod;
import com.soundmimic.WaveformRenderer;
import com.soundmimic.audio.AudioClip;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Listen to one original file, record a replacement and save it. */
public class DubScreen extends Screen {
    private final Screen parent;
    private final SoundCatalog.Entry entry;
    /** Keys of every file under the same sound event. */
    private final List<String> groupKeys;
    private final AudioRecorder recorder = new AudioRecorder();

    private AudioClip original;
    private AudioClip take;
    private String status = "Press Record and say it your way (5 s maximum).";
    private boolean wasRecording;
    private RecordedSound preview;

    private ButtonWidget recordButton;
    private ButtonWidget takeButton;
    private ButtonWidget saveButton;
    private ButtonWidget saveAllButton;

    public DubScreen(Screen parent, SoundCatalog.Entry entry, List<SoundCatalog.Entry> all) {
        super(Text.literal(entry.label()));
        this.parent = parent;
        this.entry = entry;
        this.groupKeys = all.stream().filter(e -> e.group().equals(entry.group()))
            .map(SoundCatalog.Entry::key).toList();
        this.take = ClipBank.dubbed(entry.file());
        try {
            original = SoundCatalog.decode(entry.file());
        } catch (IOException | RuntimeException e) {
            SoundMimicMod.LOGGER.error("Could not read {}", entry.file(), e);
            status = "Could not read the original file, see the log.";
        }
    }

    @Override
    public boolean shouldPause() {
        return true;
    }

    private int panelWidth() {
        return Math.min(320, width - 20);
    }

    private int top() {
        return Math.max(4, (height - 224) / 2);
    }

    @Override
    protected void init() {
        int w = panelWidth();
        int x = (width - w) / 2;
        int y = top();
        int half = (w - 4) / 2;
        int third = (w - 8) / 3;
        addDrawableChild(ButtonWidget.builder(Text.literal("Replay original"), b -> play(original))
            .dimensions(x, y + 68, w, 20).build());
        recordButton = addDrawableChild(ButtonWidget.builder(Text.literal("Record"), b -> toggle())
            .dimensions(x, y + 144, half, 20).build());
        takeButton = addDrawableChild(ButtonWidget.builder(Text.literal("My Take"), b -> play(take))
            .dimensions(x + half + 4, y + 144, half, 20).build());
        saveButton = addDrawableChild(ButtonWidget.builder(Text.literal("Save"), b -> save(List.of(entry.key())))
            .dimensions(x, y + 168, half, 20).build());
        saveAllButton = addDrawableChild(ButtonWidget.builder(
                Text.literal("Save to all " + groupKeys.size()), b -> save(groupKeys))
            .dimensions(x + half + 4, y + 168, half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset this"), b -> reset(List.of(entry.key())))
            .dimensions(x, y + 192, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset all " + groupKeys.size()), b -> reset(groupKeys))
            .dimensions(x + third + 4, y + 192, third, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Back"), b -> close())
            .dimensions(x + 2 * (third + 4), y + 192, third, 20).build());
        updateButtons();
    }

    private void updateButtons() {
        boolean ready = take != null && !recorder.isRecording();
        recordButton.setMessage(Text.literal(recorder.isRecording() ? "Stop" : "Record"));
        takeButton.active = ready;
        saveButton.active = ready;
        saveAllButton.active = ready;
    }

    private void toggle() {
        if (wasRecording) {
            finish();
            return;
        }
        stopPreview();
        try {
            recorder.start();
            wasRecording = true;
            status = "Recording... press Stop when done.";
        } catch (LineUnavailableException e) {
            SoundMimicMod.LOGGER.warn("Microphone unavailable", e);
            status = "No microphone available. Check Windows microphone permissions.";
        }
        updateButtons();
    }

    private void finish() {
        wasRecording = false;
        AudioClip trimmed = recorder.stop().trimSilence();
        if (trimmed.isEmpty()) {
            status = "Heard only silence. Check your microphone.";
        } else {
            take = trimmed.normalize();
            status = "Listen with My Take, then Save.";
        }
        updateButtons();
    }

    private void save(List<String> keys) {
        if (take == null) return;
        SoundMimicClient.apply(keys, take);
        status = "Saved to " + keys.size() + " sound file(s).";
    }

    private void reset(List<String> keys) {
        SoundMimicClient.apply(keys, null);
        take = null;
        status = "Original sound restored.";
        updateButtons();
    }

    private void play(AudioClip clip) {
        if (clip == null) return;
        stopPreview();
        preview = RecordedSound.preview(ClipBank.temporary(clip));
        client.getSoundManager().play(preview);
    }

    private void stopPreview() {
        if (preview != null) client.getSoundManager().stop(preview);
        preview = null;
    }

    @Override
    public void tick() {
        if (wasRecording && !recorder.isRecording()) finish();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int w = panelWidth();
        int x = (width - w) / 2;
        int y = top();
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, y, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, "Original", x, y + 12, WaveformRenderer.BLUE);
        WaveformRenderer.draw(context, original, x, y + 22, w, 42, WaveformRenderer.BLUE);
        context.drawTextWithShadow(textRenderer, "Your voice", x, y + 92, WaveformRenderer.ORANGE);
        AudioClip shown = recorder.isRecording() ? recorder.snapshot() : take;
        WaveformRenderer.draw(context, shown, x, y + 102, w, 38, WaveformRenderer.ORANGE);
        context.drawCenteredTextWithShadow(textRenderer, Text.literal(status), width / 2, y + 216, 0xFFCCCCCC);
    }

    @Override
    public void removed() {
        wasRecording = false;
        recorder.stop();
        stopPreview();
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
