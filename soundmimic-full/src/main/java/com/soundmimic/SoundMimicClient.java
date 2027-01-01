package com.soundmimic;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import org.lwjgl.glfw.GLFW;

import com.soundmimic.audio.AudioClip;
import com.soundmimic.audio.AudioCodec;
import com.soundmimic.client.ClipBank;
import com.soundmimic.client.SoundCatalog;
import com.soundmimic.client.SoundListScreen;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.entity.Entity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;

public class SoundMimicClient implements ClientModInitializer {
    /** Only set on servers without the mod; otherwise the server saves everything. */
    private static SoundStorageManager localStorage;

    @Override
    public void onInitializeClient() {
        KeyBinding open = KeyBindingHelper.registerKeyBinding(new KeyBinding(
            "key.soundmimic.open", GLFW.GLFW_KEY_M,
            KeyBinding.Category.create(Identifier.of(SoundMimicMod.MOD_ID, "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean pressed = false;
            while (open.wasPressed()) pressed = true;
            if (pressed && client.currentScreen == null) openForTarget(client);
        });

        ClientPlayNetworking.registerGlobalReceiver(NetworkPackets.ClipSync.ID, (payload, context) -> {
            if (payload.data().length == 0) {
                ClipBank.remove(payload.key());
                return;
            }
            try {
                ClipBank.put(payload.key(), AudioCodec.decompress(payload.data()));
            } catch (IOException e) {
                SoundMimicMod.LOGGER.warn("Bad recording from server for {}", payload.key(), e);
            }
        });
        ClientPlayNetworking.registerGlobalReceiver(NetworkPackets.Reset.ID, (payload, context) ->
            ClipBank.reset(payload.all()));

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            if (ClientPlayNetworking.canSend(NetworkPackets.ClipUpload.ID)) return;
            String server = handler.getServerInfo() == null ? "unknown"
                : handler.getServerInfo().address.replaceAll("[^A-Za-z0-9._-]", "_");
            Path root = client.runDirectory.toPath().resolve(SoundMimicMod.MOD_ID).resolve(server);
            localStorage = new SoundStorageManager(root);
            localStorage.loadClips().forEach(ClipBank::put);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            ClipBank.clear();
            localStorage = null;
        }));
    }

    /** Opens the list for the creature or block under the crosshair, else for the held item. */
    private static void openForTarget(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        HitResult hit = client.crosshairTarget;
        List<SoundCatalog.Entry> entries = List.of();
        Text name = Text.literal("Sound Mimic");
        if (hit instanceof EntityHitResult entityHit) {
            Entity entity = entityHit.getEntity();
            name = entity.getType().getName();
            entries = SoundCatalog.forEntity(entity.getType());
        } else if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            var block = client.world.getBlockState(blockHit.getBlockPos()).getBlock();
            name = block.getName();
            entries = SoundCatalog.forBlock(block);
        } else {
            var stack = client.player.getMainHandStack();
            if (!stack.isEmpty()) {
                name = stack.getName();
                entries = SoundCatalog.forItem(stack.getItem());
            }
        }
        if (entries.isEmpty()) {
            client.player.sendMessage(Text.literal("Sound Mimic: look at a block or creature, then press the key"), true);
            return;
        }
        client.setScreen(new SoundListScreen(name, entries));
    }

    /** Saves a recording for the given files, or restores the originals when clip is null. */
    public static void apply(List<String> keys, AudioClip clip) {
        List<String> limited = keys.size() > NetworkPackets.MAX_KEYS
            ? keys.subList(0, NetworkPackets.MAX_KEYS) : keys;
        for (String key : limited) {
            if (clip == null) ClipBank.remove(key);
            else ClipBank.put(key, clip);
        }
        try {
            if (ClientPlayNetworking.canSend(NetworkPackets.ClipUpload.ID)) {
                byte[] data = clip == null ? new byte[0] : AudioCodec.compress(clip);
                ClientPlayNetworking.send(new NetworkPackets.ClipUpload(List.copyOf(limited), data));
            } else if (localStorage != null) {
                for (String key : limited) {
                    if (clip == null) localStorage.delete(key);
                    else localStorage.saveClip(key, clip);
                }
            }
        } catch (IOException e) {
            SoundMimicMod.LOGGER.error("Could not save the recording", e);
        }
    }
}
