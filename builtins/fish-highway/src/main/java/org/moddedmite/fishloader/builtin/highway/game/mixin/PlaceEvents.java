package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Block.class)
public abstract class PlaceEvents {
    @Inject(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z", at=@At("RETURN"))
    private void fish$notify(World world, int x, int y, int z, EnumFace face, int meta, Entity entity, boolean a, boolean replace, boolean test, CallbackInfoReturnable<Boolean> ci) {
        if (!test && !world.isRemote && ci.getReturnValueZ())
            net.minecraft.world.level.gameevent.GameEvent.BLOCK_PLACE.emit(world, new BlockPos(x,y,z), entity, Highway.getBlockState(world,x,y,z));
    }

    // R196 branches out before getBuildLimit for client prediction and test-only placement.
    @Inject(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/server/MinecraftServer;getBuildLimit()I"), cancellable=true)
    private void fish$place(World world, int x, int y, int z, EnumFace face, int meta, Entity entity,
                            boolean a, boolean replace, boolean test, CallbackInfoReturnable<Boolean> ci) {
        if (entity == null || test || world.isRemote || y < 0 || y > 255) return;
        var event = EVENT_BUS.post(new BlockEvent.EntityPlaceEvent(world, new BlockPos(x,y,z),
                BlockState.of((Block)(Object)this,meta), entity, Highway.getBlockState(world,x,y,z)));
        if (!event.isCanceled()) return;
        if (entity instanceof ServerPlayer player && player.playerNetServerHandler != null) {
            player.sendPacket(new Packet53BlockChange(x,y,z,world));
            player.sendContainerToPlayer(player.inventoryContainer);
        }
        ci.setReturnValue(false);
    }
}
