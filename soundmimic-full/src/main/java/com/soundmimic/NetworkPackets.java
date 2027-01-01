package com.soundmimic;

import java.util.ArrayList;
import java.util.List;

import com.soundmimic.audio.AudioCodec;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

/** All custom payloads. An empty data array means "restore the original sound". */
public final class NetworkPackets {
    public static final int MAX_KEYS = 64;
    private static final int LIMIT = AudioCodec.MAX_COMPRESSED_BYTES + MAX_KEYS * 204;

    private NetworkPackets() {}

    private static <T extends CustomPayload> CustomPayload.Id<T> id(String path) {
        return new CustomPayload.Id<>(Identifier.of(SoundMimicMod.MOD_ID, path));
    }

    /** Client to server: one recording applied to one or more sound files. */
    public record ClipUpload(List<String> keys, byte[] data) implements CustomPayload {
        public static final CustomPayload.Id<ClipUpload> ID = id("clip_upload");
        public static final PacketCodec<RegistryByteBuf, ClipUpload> CODEC = PacketCodec.ofStatic(
            (buf, p) -> {
                int count = Math.min(p.keys.size(), MAX_KEYS);
                buf.writeVarInt(count);
                for (int i = 0; i < count; i++) buf.writeString(p.keys.get(i), 200);
                buf.writeByteArray(p.data);
            },
            buf -> {
                int count = Math.min(buf.readVarInt(), MAX_KEYS);
                List<String> keys = new ArrayList<>();
                for (int i = 0; i < count; i++) keys.add(buf.readString(200));
                return new ClipUpload(keys, buf.readByteArray(AudioCodec.MAX_COMPRESSED_BYTES));
            });

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Server to client: the current recording for a sound file. */
    public record ClipSync(String key, byte[] data) implements CustomPayload {
        public static final CustomPayload.Id<ClipSync> ID = id("clip_sync");
        public static final PacketCodec<RegistryByteBuf, ClipSync> CODEC = PacketCodec.ofStatic(
            (buf, p) -> {
                buf.writeString(p.key, 200);
                buf.writeByteArray(p.data);
            },
            buf -> new ClipSync(buf.readString(200), buf.readByteArray(AudioCodec.MAX_COMPRESSED_BYTES)));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    /** Server to client: recordings were cleared (block sounds only unless all). */
    public record Reset(boolean all) implements CustomPayload {
        public static final CustomPayload.Id<Reset> ID = id("reset");
        public static final PacketCodec<RegistryByteBuf, Reset> CODEC = PacketCodec.ofStatic(
            (buf, p) -> buf.writeBoolean(p.all),
            buf -> new Reset(buf.readBoolean()));

        @Override
        public Id<? extends CustomPayload> getId() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.playC2S().registerLarge(ClipUpload.ID, ClipUpload.CODEC, LIMIT);
        PayloadTypeRegistry.playS2C().registerLarge(ClipSync.ID, ClipSync.CODEC, LIMIT);
        PayloadTypeRegistry.playS2C().register(Reset.ID, Reset.CODEC);
    }
}
