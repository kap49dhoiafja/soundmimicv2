package com.soundmimic.client;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.sound.sampled.AudioFormat;

import com.soundmimic.audio.AudioClip;
import com.soundmimic.mixin.WeightedSoundSetAccessor;

import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.sound.OggAudioStream;
import net.minecraft.client.sound.Sound;
import net.minecraft.client.sound.SoundContainer;
import net.minecraft.client.sound.WeightedSoundSet;
import net.minecraft.entity.EntityType;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.sound.BlockSoundGroup;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.random.Random;

/** Lists the .ogg files a block, creature or item uses. */
public final class SoundCatalog {
    /** One replaceable file; {@code group} is the sound event it was found under. */
    public record Entry(String key, Identifier file, Identifier group) {
        public String label() {
            String path = file.getPath();
            return path.substring("sounds/".length(), path.length() - ".ogg".length());
        }
    }

    private SoundCatalog() {}

    public static List<Entry> forBlock(Block block) {
        String name = Registries.BLOCK.getId(block).getPath();
        Set<Identifier> events = new LinkedHashSet<>();
        BlockSoundGroup group = block.getDefaultState().getSoundGroup();
        for (SoundEvent event : new SoundEvent[] {group.getStepSound(), group.getBreakSound(),
                group.getPlaceSound(), group.getHitSound(), group.getFallSound()}) {
            events.add(event.id());
        }
        addByPrefix(events, "block." + name + ".");
        if (name.endsWith("_door")) {
            String kind = name.contains("iron") ? "iron_door" : name.contains("copper") ? "copper_door"
                : name.startsWith("cherry") ? "cherry_wood_door" : name.startsWith("bamboo") ? "bamboo_wood_door"
                : name.startsWith("crimson") || name.startsWith("warped") ? "nether_wood_door" : "wooden_door";
            addByPrefix(events, "block." + kind + ".");
        } else if (name.endsWith("chest")) {
            addByPrefix(events, name.equals("ender_chest") ? "block.ender_chest."
                : name.contains("copper") ? "block.copper_chest." : "block.chest.");
        }
        return expand("block", events);
    }

    public static List<Entry> forEntity(EntityType<?> type) {
        String name = Registries.ENTITY_TYPE.getId(type).getPath();
        Set<Identifier> events = new LinkedHashSet<>();
        addByPrefix(events, "entity." + name + ".");
        // Wolves have one set of sounds per personality.
        if (name.equals("wolf")) addByPrefix(events, "entity.wolf_");
        return expand("entity", events);
    }

    /** Eating, drinking and throwing sounds of a held item. */
    public static List<Entry> forItem(Item item) {
        String name = Registries.ITEM.getId(item).getPath();
        Set<Identifier> events = new LinkedHashSet<>();
        addByPrefix(events, "entity." + (name.endsWith("_egg") ? "egg" : name) + ".throw");
        if (item.getDefaultStack().get(net.minecraft.component.DataComponentTypes.CONSUMABLE) != null) {
            boolean drink = name.contains("potion") || name.contains("bottle") || name.contains("milk");
            events.add(Identifier.ofVanilla(name.equals("honey_bottle") ? "item.honey_bottle.drink"
                : drink ? "entity.generic.drink" : "entity.generic.eat"));
        }
        return expand("item", events);
    }

    private static void addByPrefix(Set<Identifier> events, String prefix) {
        MinecraftClient.getInstance().getSoundManager().getKeys().stream()
            .filter(id -> id.getPath().startsWith(prefix))
            .sorted()
            .forEach(events::add);
    }

    private static List<Entry> expand(String category, Set<Identifier> events) {
        MinecraftClient client = MinecraftClient.getInstance();
        Map<Identifier, Entry> byFile = new LinkedHashMap<>();
        for (Identifier event : events) {
            WeightedSoundSet set = client.getSoundManager().get(event);
            if (set == null) continue;
            for (SoundContainer<Sound> container : ((WeightedSoundSetAccessor) set).soundmimic$sounds()) {
                if (container instanceof Sound sound) {
                    add(byFile, category, event, sound);
                } else {
                    // A reference to another event: sample it to discover its files.
                    Random random = Random.create(0);
                    for (int i = 0; i < 24; i++) add(byFile, category, event, container.getSound(random));
                }
            }
        }
        return new ArrayList<>(byFile.values());
    }

    private static void add(Map<Identifier, Entry> byFile, String category, Identifier event, Sound sound) {
        Identifier file = sound.getLocation();
        if (sound.isStreamed() || byFile.containsKey(file)
                || MinecraftClient.getInstance().getResourceManager().getResource(file).isEmpty()) {
            return;
        }
        byFile.put(file, new Entry(category + ":" + file, file, event));
    }

    /** Decodes the original (never the dubbed) file to mono PCM. */
    public static AudioClip decode(Identifier file) throws IOException {
        try (InputStream in = MinecraftClient.getInstance().getResourceManager().open(file);
             OggAudioStream ogg = new OggAudioStream(in)) {
            ByteBuffer data = ogg.readAll().order(ByteOrder.LITTLE_ENDIAN);
            AudioFormat format = ogg.getFormat();
            int channels = format.getChannels();
            short[] out = new short[data.remaining() / 2 / channels];
            int base = data.position();
            for (int i = 0; i < out.length; i++) {
                int sum = 0;
                for (int c = 0; c < channels; c++) sum += data.getShort(base + (i * channels + c) * 2);
                out[i] = (short) (sum / channels);
            }
            return new AudioClip(out, (int) format.getSampleRate()).truncate(5);
        }
    }
}
