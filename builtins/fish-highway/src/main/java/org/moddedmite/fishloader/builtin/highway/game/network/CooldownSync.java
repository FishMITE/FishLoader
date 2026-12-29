package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.ServerPlayer;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemCooldowns;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public record CooldownSync(Identifier group, int remaining) implements CustomPacketPayload {
    private static final Type<CooldownSync> ID = new Type<>(Identifier.parse("fish:cooldown"));
    @Override public Type<CooldownSync> type() { return ID; }
    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, CooldownSync> codec = StreamCodec.ofIO((out, value) -> {
            out.writeUTF(value.group == null ? "" : value.group.toString());
            out.writeInt(value.remaining);
        }, in -> {
            String key = in.readUTF();
            return new CooldownSync(key.isEmpty() ? null : Identifier.parse(key), in.readInt());
        });
        registrar.playToClient(ID, codec, (msg, ctx) -> {
            var tracker = ItemCooldowns.of(ctx.player());
            if (msg.group == null) tracker.reset();
            else tracker.addCooldown(msg.group, msg.remaining);
        });
    }
    public static void send(ServerPlayer player, Identifier group, int ticks) {
        if (player.playerNetServerHandler != null)
            PacketDistributor.sendToPlayer(player, new CooldownSync(group, Math.max(0, ticks)));
    }
}
