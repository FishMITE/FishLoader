package net.minecraft.network.protocol.game;

import net.minecraft.network.codec.StreamCodec;

public record ServerboundCommandSuggestionPacket(int id, String command) {
    public static final StreamCodec<StreamCodec.IO, ServerboundCommandSuggestionPacket> STREAM_CODEC = StreamCodec.ofIO(
            (out, packet) -> {
                out.writeInt(packet.id);
                out.writeUTF(packet.command);
            },
            in -> new ServerboundCommandSuggestionPacket(in.readInt(), in.readUTF())
    );
}
