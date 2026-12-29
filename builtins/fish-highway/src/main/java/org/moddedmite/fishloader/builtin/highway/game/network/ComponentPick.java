package org.moddedmite.fishloader.builtin.highway.game.network;

import net.minecraft.ServerPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** A creative client requests a position, never a tile tag or an arbitrary stack. */
public record ComponentPick(int x, int y, int z) implements CustomPacketPayload {
    private static final Type<ComponentPick> ID = new Type<>(Identifier.parse("fish:component_pick"));
    @Override public Type<ComponentPick> type() { return ID; }

    static void register(PayloadRegistrar registrar) {
        StreamCodec<StreamCodec.IO, ComponentPick> codec = StreamCodec.ofIO((out, msg) -> {
            out.writeInt(msg.x);
            out.writeInt(msg.y);
            out.writeInt(msg.z);
        }, in -> new ComponentPick(in.readInt(), in.readInt(), in.readInt()));
        registrar.playToServer(ID, codec, (msg, ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) msg.pick(player);
        });
    }

    private void pick(ServerPlayer player) {
        var level = player.worldObj;
        if (!player.inCreativeMode() || player.getDistanceSq(x + .5, y + .5, z + .5) > 36
                || !level.blockExists(x, y, z)) return;
        var state = Highway.getBlockState(level, x, y, z);
        if (state.isAir()) return;
        var stack = state.getCloneItemStack(new BlockPos(x, y, z), level, true, player);
        if (stack == null || stack.stackSize <= 0) return;
        var held = player.getHeldItemStack();
        if (held != null && ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)held)
                .isNotReplaceableByPickAction(player)) return;
        player.setHeldItemStack(stack);
        player.sendContainerToPlayer(player.inventoryContainer);
    }
}
