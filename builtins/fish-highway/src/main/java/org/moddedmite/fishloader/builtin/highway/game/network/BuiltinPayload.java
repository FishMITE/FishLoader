package org.moddedmite.fishloader.builtin.highway.game.network;

import java.io.IOException;
import java.util.Map;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender;

/** Fixed bindings only. The peer cannot choose a legacy channel inside the body. */
public record BuiltinPayload(Type<BuiltinPayload> type, byte[] bytes) implements CustomPacketPayload {
    private static final String REQUEST = "fish:cmd_sug_req";
    private static final Map<String, Integer> LIMITS = Map.of(
            "fish:advancements", 32000, "fish:attachments", 1048400,
            "fish:reload", 28064, "fish:reload_ack", 56, "fish:progress", 32056,
            REQUEST, 29000, "fish:cmd_sug_res", 32766, BuiltinPayloadSender.TREE, 1048400);

    public static void register(PayloadRegistrar registrar) {
        ConfigSync.register(registrar);
        WorldgenSync.register(registrar.versioned("2").optional());
        CraftingSession.register(registrar);
        MenuSync.register(registrar);
        TabNames.register(registrar);
        ComponentPick.register(registrar);
        BookEdit.register(registrar);
        CooldownSync.register(registrar);
        EnvironmentSync.register(registrar);
        UseProgress.register(registrar);
        net.minecraft.core.particles.Particles.register(registrar);
        LIMITS.forEach((channel, limit) -> {
            var type = new Type<BuiltinPayload>(Identifier.parse(channel));
            StreamCodec<StreamCodec.IO, BuiltinPayload> codec = StreamCodec.ofIO((out, payload) -> {
                if (payload.bytes.length > limit) throw new IOException("Oversized " + channel);
                out.writeInt(payload.bytes.length);
                out.write(payload.bytes);
            }, in -> {
                int size = in.readInt();
                if (size < 0 || size > limit) throw new IOException("Invalid size for " + channel);
                byte[] bytes = new byte[size];
                in.readFully(bytes);
                return new BuiltinPayload(type, bytes);
            });
            var binding = channel.startsWith("fish:reload") || channel.equals("fish:progress")
                    ? registrar.versioned("2") : registrar.optional();
            if (REQUEST.equals(channel) || channel.equals("fish:reload_ack")) binding.playToServer(type, codec, BuiltinPayload::deliver);
            else binding.largeClientbound().playToClient(type, codec, BuiltinPayload::deliver);
        });
    }

    private static void deliver(BuiltinPayload payload, net.neoforged.neoforge.network.handling.IPayloadContext context) {
        // Local adapter only. Oversized compressed trees never pass through the legacy wire writer.
        var packet = new Packet250CustomPayload();
        packet.channel = payload.type.id().toString();
        packet.length = payload.bytes.length;
        packet.data = payload.bytes;
        context.listener().handleCustomPayload(packet);
    }

    public static boolean send(PayloadSession session, String channel, byte[] bytes) {
        var limit = LIMITS.get(channel);
        if (limit == null || bytes.length > limit) return false;
        var id = Identifier.parse(channel);
        if (!session.hasChannel(id)) return false;
        session.send((REQUEST.equals(channel) || channel.equals("fish:reload_ack")) ? PacketFlow.SERVERBOUND : PacketFlow.CLIENTBOUND,
                new BuiltinPayload(new Type<>(id), bytes));
        return true;
    }
}
