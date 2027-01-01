package com.soundmimic;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;

import com.soundmimic.audio.AudioClip;
import com.soundmimic.audio.AudioCodec;
import com.soundmimic.storage.SoundKey;

/** One {@code .wav} per dubbed sound file, in a single directory. */
public final class SoundStorageManager {
    private final Path root;

    public SoundStorageManager(Path root) {
        this.root = root;
    }

    public void saveClip(String key, AudioClip clip) throws IOException {
        if (!SoundKey.isValid(key)) throw new IOException("Bad sound key: " + key);
        Files.createDirectories(root);
        Path target = path(key);
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.write(temp, AudioCodec.toWav(clip));
        Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    public void delete(String key) throws IOException {
        if (SoundKey.isValid(key)) Files.deleteIfExists(path(key));
    }

    public Map<String, AudioClip> loadClips() {
        Map<String, AudioClip> clips = new HashMap<>();
        if (!Files.isDirectory(root)) return clips;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(root, "*.wav")) {
            for (Path file : files) {
                String name = file.getFileName().toString();
                String key = SoundKey.fromFileName(name.substring(0, name.length() - 4));
                if (!SoundKey.isValid(key)) continue;
                try {
                    clips.put(key, AudioCodec.fromWav(Files.readAllBytes(file)));
                } catch (IOException e) {
                    SoundMimicMod.LOGGER.warn("Skipping unreadable recording {}", file, e);
                }
            }
        } catch (IOException e) {
            SoundMimicMod.LOGGER.warn("Could not list recordings in {}", root, e);
        }
        return clips;
    }

    /** Deletes block recordings, or every recording. */
    public void reset(boolean all) throws IOException {
        for (String key : loadClips().keySet()) {
            if (all || SoundKey.isBlock(key)) delete(key);
        }
    }

    private Path path(String key) {
        return root.resolve(SoundKey.toFileName(key) + ".wav");
    }
}
