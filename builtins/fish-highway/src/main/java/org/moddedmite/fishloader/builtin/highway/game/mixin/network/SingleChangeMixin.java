package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Block;
import net.minecraft.Packet53BlockChange;
import net.minecraft.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldBlockStateAccess;
import net.minecraft.world.level.block.state.BlockState;
import org.moddedmite.fishloader.builtin.highway.game.block.state.RuntimeStates;
import org.moddedmite.fishloader.builtin.highway.game.network.StateChanges;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.io.DataInput;
import java.io.IOException;

@Mixin(Packet53BlockChange.class)
public abstract class SingleChangeMixin implements StateChanges.Single {
    @Shadow public int type;
    @Shadow public int metadata;
    @Unique private BlockState highway$value;

    @Override public BlockState highway$state() {
        if (type == 0) return BlockState.AIR;
        if (highway$value != null && !highway$value.isAir() && highway$value.getBlock().blockID == type
                && highway$value.getMetadata() == metadata) return highway$value;
        return BlockState.of(Block.blocksList[type], metadata);
    }

    @Override public void highway$state(BlockState state) {
        highway$value = state;
        type = state.isAir() ? 0 : state.getBlock().blockID;
        metadata = state.getMetadata();
    }

    @Inject(method = "<init>(IIILnet/minecraft/World;)V", at = @At("RETURN"))
    private void highway$capture(int x, int y, int z, World world, CallbackInfo ci) {
        highway$state(((WorldBlockStateAccess) world).getBlockState(new BlockPos(x, y, z)));
    }

    @Redirect(method = "writePacketData", at = @At(value = "FIELD", target = "Lnet/minecraft/Packet53BlockChange;type:I"))
    private int highway$encode(Packet53BlockChange packet) {
        return RuntimeStates.get().encode(highway$state());
    }

    @Inject(method = "readPacketData", at = @At("RETURN"))
    private void highway$decode(DataInput input, CallbackInfo ci) throws IOException {
        try {
            var state = RuntimeStates.get().decode(type);
            if (state.getMetadata() != metadata) throw new IOException("Inconsistent block metadata");
            highway$state(state);
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid state in block change", invalid);
        }
    }
}
