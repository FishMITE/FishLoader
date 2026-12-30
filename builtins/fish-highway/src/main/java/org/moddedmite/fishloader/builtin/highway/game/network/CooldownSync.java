package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.ServerPlayer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record CooldownSync(Identifier group, int remaining, int duration) implements CustomPacketPayload {
    public CooldownSync {
        if (remaining < 0 || remaining > duration || group == null && duration != 0)
            throw new IllegalArgumentException("Invalid cooldown interval");
    }
    private static final Type<CooldownSync> ID = new Type<>(Identifier.parse("fish:cooldown"));
    @Override public Type<CooldownSync> type() { return ID; }
    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, CooldownSync> codec = StreamCodec.ofIO((out, value) -> {
            out.writeUTF(value.group == null ? "" : value.group.toString());
            out.writeInt(value.remaining);
            out.writeInt(value.duration);
        }, in -> {
            String key = in.readUTF();
            return new CooldownSync(key.isEmpty() ? null : Identifier.parse(key), in.readInt(), in.readInt());
        });
        registrar.playToClient(ID, codec, (msg, ctx) -> {
            ItemCooldowns.of(ctx.player()).receive(msg.group, msg.remaining, msg.duration);
        });
    }
    public static void send(ServerPlayer player, Identifier group, int remaining, int duration) {
        if (player.playerNetServerHandler != null
                && player.playerNetServerHandler.getNetManager() instanceof PayloadSession.Access access
                && access.highway$payloads().hasChannel(ID.id()))
            PacketDistributor.sendToPlayer(player, new CooldownSync(group, remaining, duration));
    }
}
