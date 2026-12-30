package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

/** The native item_in_use signal updates observers only. Correct the owner's prediction separately. */
public record UseProgress(int slot, Identifier item, int remaining) implements CustomPacketPayload {
    public interface Receiver { void highway$progress(int remaining); }
    private static final Type<UseProgress> ID = new Type<>(Identifier.parse("fish:use_progress"));
    @Override public Type<UseProgress> type() { return ID; }

    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, UseProgress> codec = StreamCodec.of((io, value) -> {
            io.output().writeByte(value.slot);
            Identifier.STREAM_CODEC.encode(io, value.item);
            io.output().writeInt(value.remaining);
        }, io -> new UseProgress(io.input().readUnsignedByte(), Identifier.STREAM_CODEC.decode(io), io.input().readInt()));
        registrar.playToClient(ID, codec, (msg, ctx) -> {
            var player = ctx.player();
            var stack = player.getHeldItemStack();
            if (player.inventory.currentItem == msg.slot && stack != null && msg.remaining >= 0
                    && stack.getItem() == BuiltInRegistries.ITEM.getValue(msg.item))
                ((Receiver)(Object)player).highway$progress(msg.remaining);
        });
    }

    public static void send(EntityPlayer player, ItemStack stack, int slot, int remaining) {
        if (player instanceof ServerPlayer server && server.playerNetServerHandler != null
                && server.playerNetServerHandler.getNetManager() instanceof PayloadSession.Access access
                && access.highway$payloads().hasChannel(ID.id()))
            PacketDistributor.sendToPlayer(server, new UseProgress(slot,
                    BuiltInRegistries.ITEM.getResourceKeyOrThrow(stack.getItem()).identifier(), remaining));
    }
}
