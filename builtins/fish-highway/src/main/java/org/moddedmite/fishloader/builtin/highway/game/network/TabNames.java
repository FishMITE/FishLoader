package org.moddedmite.fishloader.builtin.highway.game.network;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import net.minecraft.ServerPlayer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

/** Display text travels separately. Packet201 names remain stable keys for scores and disconnects. */
public final class TabNames {
    public interface Connection {
        TabNames highway$tabNames();
    }

    private record Update(String name, String display) implements CustomPacketPayload {
        static final Type<Update> ID = new Type<>(Identifier.parse("fish:tab_name"));
        @Override public Type<Update> type() { return ID; }
    }

    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, Update> codec = StreamCodec.ofIO((out, msg) -> {
            out.writeUTF(msg.name);
            out.writeBoolean(msg.display != null);
            if (msg.display != null) out.writeUTF(msg.display);
        }, in -> new Update(in.readUTF(), in.readBoolean() ? in.readUTF() : null));
        registrar.optional().playToClient(Update.ID, codec, (msg, ctx) -> {
            var connection = (Connection)ctx.listener();
            connection.highway$tabNames().set(msg.name, msg.display);
        });
    }

    private final Map<String, String> names = new HashMap<>();

    public void set(String name, String display) {
        if (display == null) names.remove(name);
        else names.put(name, display);
    }

    public String format(String name, String fallback) { return names.getOrDefault(name, fallback); }

    public void login(ServerPlayer player) {
        if (!names.isEmpty() && player.playerNetServerHandler != null) {
            var session = PayloadSession.of(player.playerNetServerHandler.getNetManager());
            if (session.hasChannel(Update.ID.id()))
                names.forEach((key, value) -> session.send(PacketFlow.CLIENTBOUND, new Update(key, value)));
        }
        refresh(player);
    }

    public void refresh(ServerPlayer player) {
        String name = player.getCommandSenderName();
        String display = EVENT_BUS.post(new PlayerEvent.TabListNameFormat(player)).getDisplayName();
        if (Objects.equals(names.get(name), display)) return;
        set(name, display);
        PacketDistributor.sendToAllPlayers(new Update(name, display));
    }
}
