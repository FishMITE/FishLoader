package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import org.moddedmite.fishloader.builtin.highway.game.reload.ReloadSync;
import net.minecraft.*;
import net.minecraft.network.protocol.PacketFlow;
import org.moddedmite.fishloader.builtin.highway.game.network.PayloadSession;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(NetServerHandler.class)
public abstract class ServerPayloadMixin {
    @Inject(method="handleSimpleSignal",at=@At("HEAD"),cancellable=true)
    private void highway$crafting(Packet85SimpleSignal packet, CallbackInfo ci) {
        if (packet.signal_type == EnumSignal.crafting_completed) ci.cancel();
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void highway$local(CallbackInfo ci) {
        var network = ((NetServerHandler)(Object)this).netManager;
        if (network instanceof MemoryConnection) PayloadSession.of(network).activate();
    }

    @Inject(method = {"handleWindowClick", "handleBlockDestroy", "handleRightClick", "handleCreativeSetSlot"}, at = @At("HEAD"), cancellable = true, require = 1)
    private void highway$waitForData(CallbackInfo ci) {
        if (ReloadSync.waiting(((NetServerHandler)(Object)this).netManager)) ci.cancel();
    }

    @Inject(method={"handleDiggingPacket","handleBlockDestroy","handleRightClick","XXXhandlePlace"},
            at=@At("HEAD"),cancellable=true,require=4)
    private void highway$legacyCoordinates(CallbackInfo ci) {
        var player = ((NetServerHandler)(Object)this).playerEntity;
        if (player.worldObj.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider)
            ci.cancel();
    }

    @Inject(method="sendPacketToPlayer",at=@At("HEAD"),cancellable=true)
    private void highway$blockCorrection(Packet packet,CallbackInfo ci) {
        if (!(packet instanceof Packet53BlockChange || packet instanceof Packet130UpdateSign
                || packet instanceof Packet132TileEntityData)) return;
        var handler = (NetServerHandler)(Object)this;
        var world = handler.playerEntity.worldObj;
        if (world.provider instanceof org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions.Provider) {
            ci.cancel();
            var session = PayloadSession.of(handler.netManager);
            int dimension = world.getDimensionId();
            switch (packet) {
                case Packet53BlockChange change -> session.changedBlock(dimension,change.xPosition,change.yPosition,change.zPosition);
                case Packet130UpdateSign sign -> session.changedBlock(dimension,sign.xPosition,sign.yPosition,sign.zPosition);
                case Packet132TileEntityData tile -> session.changedBlock(dimension,tile.xPosition,tile.yPosition,tile.zPosition);
                default -> throw new AssertionError();
            }
        }
    }

    @Inject(method = "handleCustomPayload", at = @At("HEAD"), cancellable = true)
    private void highway$receive(Packet250CustomPayload packet, CallbackInfo ci) {
        if (ReloadSync.ACK.equals(packet.channel)) {
            ReloadSync.acknowledge(((NetServerHandler)(Object)this).netManager, packet.data);
            ci.cancel();
            return;
        }
        if (!PayloadSession.CHANNEL.equals(packet.channel)) return;
        ci.cancel();
        var handler = (NetServerHandler)(Object)this;
        PayloadSession.of(handler.netManager).receive(packet.data, PacketFlow.SERVERBOUND,
                handler.playerEntity, handler::kickPlayerFromServer, handler);
    }

    // The vanilla handler has already checked the held book and supplied the server-side author.
    // Preserve the server stack's other patches when switching its item prototype.
    @Redirect(method="handleCustomPayload", at=@At(value="FIELD",
            target="Lnet/minecraft/ItemStack;itemID:I", opcode=181))
    private void highway$sign(ItemStack stack, int id) {
        ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack)
                .changeItemPreservingComponents(Item.itemsList[id]);
    }
}
