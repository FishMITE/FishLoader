package org.moddedmite.fishloader.builtin.highway.game.commands.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;

/** Encodes command protocol messages onto MITE's Packet250CustomPayload (<= 32767 bytes/packet). */
public final class CommandPayloadCodec {
    public static final String CHANNEL_COMMANDS = "fish:cmd_tree";
    public static final String CHANNEL_SUGGEST_REQ = "fish:cmd_sug_req";
    public static final String CHANNEL_SUGGEST_RES = "fish:cmd_sug_res";

    private static final int HEADER_BYTES = 12;
    private static final int MAX_CHUNK_PAYLOAD = 28000;
    private static final int MAX_TOTAL_CHUNKS = 256;
    private static final AtomicInteger GENERATION = new AtomicInteger();

    private CommandPayloadCodec() {}

    public static List<Packet250CustomPayload> encodeCommandTree(ClientboundCommandsPacket packet) throws IOException {
        byte[] compressed = gzipEncode(packet, ClientboundCommandsPacket.STREAM_CODEC);
        int totalChunks = Math.max(1, (compressed.length + MAX_CHUNK_PAYLOAD - 1) / MAX_CHUNK_PAYLOAD);
        int generation = GENERATION.incrementAndGet();
        List<Packet250CustomPayload> frames = new ArrayList<>(totalChunks);
        for (int index = 0; index < totalChunks; index++) {
            int offset = index * MAX_CHUNK_PAYLOAD;
            int len = Math.min(MAX_CHUNK_PAYLOAD, compressed.length - offset);
            ByteArrayOutputStream frameBytes = new ByteArrayOutputStream(HEADER_BYTES + len);
            try (DataOutputStream out = new DataOutputStream(frameBytes)) {
                out.writeInt(generation);
                out.writeInt(index);
                out.writeInt(totalChunks);
                out.write(compressed, offset, len);
            }
            frames.add(new Packet250CustomPayload(CHANNEL_COMMANDS, frameBytes.toByteArray()));
        }
        return frames;
    }

    public static Packet250CustomPayload encodeSuggestionRequest(ServerboundCommandSuggestionPacket packet) throws IOException {
        return new Packet250CustomPayload(CHANNEL_SUGGEST_REQ, encodeRaw(packet, ServerboundCommandSuggestionPacket.STREAM_CODEC));
    }

    public static ServerboundCommandSuggestionPacket decodeSuggestionRequest(Packet250CustomPayload payload) throws IOException {
        if (payload.data == null) throw new IOException("Empty suggestion request payload");
        return decodeRaw(payload.data, ServerboundCommandSuggestionPacket.STREAM_CODEC);
    }

    public static Packet250CustomPayload encodeSuggestionResponse(ClientboundCommandSuggestionsPacket packet) throws IOException {
        return new Packet250CustomPayload(CHANNEL_SUGGEST_RES, gzipEncode(packet, ClientboundCommandSuggestionsPacket.STREAM_CODEC));
    }

    public static ClientboundCommandSuggestionsPacket decodeSuggestionResponse(Packet250CustomPayload payload) throws IOException {
        if (payload.data == null) throw new IOException("Empty suggestion response payload");
        return gzipDecode(payload.data, ClientboundCommandSuggestionsPacket.STREAM_CODEC);
    }

    private static <T> byte[] encodeRaw(T value, StreamCodec<StreamCodec.IO, T> codec) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            codec.encode(StreamCodec.IO.writing(out), value);
        }
        return bytes.toByteArray();
    }

    private static <T> T decodeRaw(byte[] bytes, StreamCodec<StreamCodec.IO, T> codec) throws IOException {
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            return codec.decode(StreamCodec.IO.reading(in));
        }
    }

    static <T> byte[] gzipEncode(T value, StreamCodec<StreamCodec.IO, T> codec) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (GZIPOutputStream gzip = new GZIPOutputStream(bytes);
             DataOutputStream out = new DataOutputStream(gzip)) {
            codec.encode(StreamCodec.IO.writing(out), value);
        }
        return bytes.toByteArray();
    }

    static <T> T gzipDecode(byte[] bytes, StreamCodec<StreamCodec.IO, T> codec) throws IOException {
        int limit = 16 * 1024 * 1024;
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            byte[] plain = gzip.readNBytes(limit + 1);
            if (plain.length > limit) throw new IOException("Command payload exceeds 16 MiB");
            var in = new DataInputStream(new ByteArrayInputStream(plain));
            T value = codec.decode(StreamCodec.IO.reading(in));
            if (in.available() != 0) throw new IOException("Trailing command data");
            return value;
        }
    }

    public static final class TreeAssembler {
        private int currentGeneration = Integer.MIN_VALUE;
        private int expectedChunks;
        private int receivedChunks;
        private byte[][] chunks;

        public synchronized Optional<ClientboundCommandsPacket> accept(Packet250CustomPayload payload) throws IOException {
            if (payload.data == null || payload.data.length < HEADER_BYTES) {
                throw new IOException("Truncated command tree frame");
            }
            int generation;
            int chunkIndex;
            int totalChunks;
            byte[] chunkData;
            try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(payload.data))) {
                generation = in.readInt();
                chunkIndex = in.readInt();
                totalChunks = in.readInt();
                chunkData = in.readAllBytes();
            }
            if (totalChunks < 1 || totalChunks > MAX_TOTAL_CHUNKS || chunkIndex < 0 || chunkIndex >= totalChunks) {
                throw new IOException("Invalid command tree chunk header: " + chunkIndex + "/" + totalChunks);
            }
            if (generation != this.currentGeneration || this.expectedChunks != totalChunks || this.chunks == null) {
                this.currentGeneration = generation;
                this.expectedChunks = totalChunks;
                this.receivedChunks = 0;
                this.chunks = new byte[totalChunks][];
            }
            if (this.chunks[chunkIndex] == null) {
                this.receivedChunks++;
            }
            this.chunks[chunkIndex] = chunkData;
            if (this.receivedChunks < this.expectedChunks) {
                return Optional.empty();
            }
            ByteArrayOutputStream merged = new ByteArrayOutputStream();
            for (byte[] part : this.chunks) {
                merged.write(part);
            }
            this.chunks = null;
            this.receivedChunks = 0;
            return Optional.of(gzipDecode(merged.toByteArray(), ClientboundCommandsPacket.STREAM_CODEC));
        }
    }
}
