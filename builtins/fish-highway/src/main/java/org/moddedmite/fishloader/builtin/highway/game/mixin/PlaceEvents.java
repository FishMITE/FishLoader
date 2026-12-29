package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import java.util.List;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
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
    @Unique private static final ScopedValue<BlockPos> fish$partner = ScopedValue.newInstance();

    @Unique private BlockPos fish$partnerPos(int x, int y, int z, int meta) {
        Block block = (Block)(Object)this;
        if (block instanceof BlockDoor && BlockDoor.isBottomHalf(meta)
                || block instanceof BlockBed && !BlockBed.isBlockHeadOfBed(meta))
            return new BlockPos(block.getPartnerX(x,meta), block.getPartnerY(y,meta), block.getPartnerZ(z,meta));
        return null;
    }

    // The native placement callback recursively places the second half.
    @WrapOperation(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE", ordinal=1,
                    target="Lnet/minecraft/Block;onBlockPlacedMITE(Lnet/minecraft/World;IIIILnet/minecraft/Entity;Z)Z"))
    private boolean fish$second(Block block, World world, int x, int y, int z, int meta, Entity entity,
                                boolean test, Operation<Boolean> original) {
        var partner = fish$partnerPos(x,y,z,meta);
        if (partner == null) return original.call(block,world,x,y,z,meta,entity,test);
        return ScopedValue.where(fish$partner, partner).call(() -> original.call(block,world,x,y,z,meta,entity,test));
    }

    @Inject(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z", at=@At("RETURN"))
    private void fish$notify(World world, int x, int y, int z, EnumFace face, int meta, Entity entity, boolean a, boolean replace, boolean test, CallbackInfoReturnable<Boolean> ci) {
        if (!test && !world.isRemote && ci.getReturnValueZ())
            net.minecraft.world.level.gameevent.GameEvent.BLOCK_PLACE.emit(world, new BlockPos(x,y,z), entity, Highway.getBlockState(world,x,y,z));
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(
            method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE",target="Lnet/minecraft/server/MinecraftServer;getBuildLimit()I"))
    private int highway$limit(int original,World world) {
        var layout = org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk.layout(world);
        // R196 subtracts one before the exclusive comparison.
        return layout==null ? original : layout.physical().endY()+1;
    }

    // R196 branches out before getBuildLimit for client prediction and test-only placement.
    @Inject(method="tryPlaceBlock(Lnet/minecraft/World;IIILnet/minecraft/EnumFace;ILnet/minecraft/Entity;ZZZ)Z",
            at=@At(value="INVOKE", target="Lnet/minecraft/server/MinecraftServer;getBuildLimit()I"), cancellable=true)
    private void fish$place(World world, int x, int y, int z, EnumFace face, int meta, Entity entity,
                            boolean a, boolean replace, boolean test, CallbackInfoReturnable<Boolean> ci) {
        if (entity == null || test || world.isRemote || !world.isWithinBlockBounds(x,y,z)) return;
        var pos = new BlockPos(x,y,z);
        if (fish$partner.isBound() && pos.equals(fish$partner.get())) return;
        var partner = fish$partnerPos(x,y,z,meta);
        var snapshot = BlockSnapshot.create(world, pos);
        var placed = BlockState.of((Block)(Object)this,meta);
        var opposite = face == null ? null : face.getOpposite();
        var against = opposite == null ? snapshot.getState() : Highway.getBlockState(world,
                opposite.getNeighborX(x), opposite.getNeighborY(y), opposite.getNeighborZ(z));
        BlockEvent.EntityPlaceEvent event = partner == null
                ? new BlockEvent.EntityPlaceEvent(snapshot, placed, against, entity)
                : new BlockEvent.EntityMultiPlaceEvent(List.of(snapshot, BlockSnapshot.create(world, partner)),
                        placed, against, entity);
        if (!EVENT_BUS.post(event).isCanceled()) return;
        if (entity instanceof ServerPlayer player && player.playerNetServerHandler != null) {
            StateChanges.correct(player,world,x,y,z);
            if (partner != null) StateChanges.correct(player,world,partner.getX(),partner.getY(),partner.getZ());
            player.sendContainerToPlayer(player.inventoryContainer);
        }
        ci.setReturnValue(false);
    }
}
