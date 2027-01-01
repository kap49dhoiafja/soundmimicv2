package com.soundmimic;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.soundmimic.audio.AudioClip;
import com.soundmimic.audio.AudioCodec;
import com.soundmimic.storage.SoundKey;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.WorldSavePath;

/** Common side: registers payloads, stores recordings in the world folder and relays them. */
public class SoundMimicMod implements ModInitializer {
    public static final String MOD_ID = "soundmimic";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static SoundStorageManager storage;
    private static final Map<String, byte[]> CLIPS = new HashMap<>();

    @Override
    public void onInitialize() {
        NetworkPackets.register();
        registerCommands();

        ServerLifecycleEvents.SERVER_STARTED.register(SoundMimicMod::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            storage = null;
            CLIPS.clear();
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.player;
            if (storage == null || !ServerPlayNetworking.canSend(player, NetworkPackets.ClipSync.ID)) return;
            CLIPS.forEach((key, data) -> ServerPlayNetworking.send(player, new NetworkPackets.ClipSync(key, data)));
        });

        ServerPlayNetworking.registerGlobalReceiver(NetworkPackets.ClipUpload.ID, (payload, context) ->
            receive(context.server(), context.player(), payload));
    }

    /** /mimic reset [all]. Anyone in a singleplayer or LAN world; operators on a dedicated server. */
    private static void registerCommands() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            Predicate<ServerCommandSource> gamemaster =
                CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK);
            dispatcher.register(CommandManager.literal("mimic")
                .requires(source -> !source.getServer().isDedicated() || gamemaster.test(source))
                .then(CommandManager.literal("reset")
                    .executes(context -> reset(context.getSource(), false))
                    .then(CommandManager.literal("all")
                        .executes(context -> reset(context.getSource(), true)))));
        });
    }

    private static int reset(ServerCommandSource source, boolean all) {
        if (storage == null) return 0;
        try {
            storage.reset(all);
        } catch (IOException e) {
            LOGGER.error("Could not reset recordings", e);
            source.sendFeedback(() -> Text.literal("Sound Mimic reset failed, see the server log"), false);
            return 0;
        }
        CLIPS.keySet().removeIf(key -> all || SoundKey.isBlock(key));
        NetworkPackets.Reset packet = new NetworkPackets.Reset(all);
        for (ServerPlayerEntity player : PlayerLookup.all(source.getServer())) {
            if (ServerPlayNetworking.canSend(player, NetworkPackets.Reset.ID)) {
                ServerPlayNetworking.send(player, packet);
            }
        }
        String what = all ? "All Sound Mimic sounds" : "Sound Mimic block sounds";
        source.sendFeedback(() -> Text.literal(what + " reset for this world"), true);
        return 1;
    }

    private static void load(MinecraftServer server) {
        storage = new SoundStorageManager(server.getSavePath(WorldSavePath.ROOT).resolve(MOD_ID));
        CLIPS.clear();
        storage.loadClips().forEach((key, clip) -> {
            try {
                CLIPS.put(key, AudioCodec.compress(clip));
            } catch (IOException e) {
                LOGGER.warn("Could not compress {}", key, e);
            }
        });
    }

    private static void receive(MinecraftServer server, ServerPlayerEntity player, NetworkPackets.ClipUpload payload) {
        if (storage == null) return;
        byte[] data = payload.data();
        try {
            AudioClip clip = data.length == 0 ? null : AudioCodec.decompress(data);
            for (String key : payload.keys()) {
                if (!SoundKey.isValid(key)) continue;
                if (clip == null) {
                    storage.delete(key);
                    CLIPS.remove(key);
                } else {
                    storage.saveClip(key, clip);
                    CLIPS.put(key, data);
                }
                NetworkPackets.ClipSync sync = new NetworkPackets.ClipSync(key, data);
                for (ServerPlayerEntity other : PlayerLookup.all(server)) {
                    if (other != player && ServerPlayNetworking.canSend(other, NetworkPackets.ClipSync.ID)) {
                        ServerPlayNetworking.send(other, sync);
                    }
                }
            }
        } catch (IOException e) {
            LOGGER.warn("Rejected a recording from {}", player.getUuid(), e);
        }
    }
}
