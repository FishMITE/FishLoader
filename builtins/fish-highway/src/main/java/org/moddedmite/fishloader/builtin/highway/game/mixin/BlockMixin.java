package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.Block;
import net.minecraft.EnumDirection;
import org.moddedmite.fishloader.builtin.highway.game.BlockInitialization;
import org.moddedmite.fishloader.builtin.highway.game.RuntimeSlots;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Block.class)
public abstract class BlockMixin implements BlockInitialization {
    // R196 already allocates the other block tables for all 12 bits.
    @ModifyConstant(method = {"<clinit>", "getBlock(Ljava/lang/String;)Lnet/minecraft/Block;"},
            constant = @Constant(intValue = 256), require = 5, allow = 5)
    private static int highway$blockCount(int original) {
        return RuntimeSlots.BLOCK_COUNT;
    }

    @Shadow @Final private boolean[] use_neighbor_brightness;
    @Shadow protected abstract void initializeBlock();
    @Shadow private boolean useNeighborBrightness(boolean[] cache, int metadata, EnumDirection direction) {
        throw new AssertionError();
    }

    @Override
    public void highway$initializeBlock() {
        initializeBlock();
    }

    @Override
    public void highway$initializeBrightness() {
        int id = ((Block) (Object) this).blockID;
        for (EnumDirection direction : EnumDirection.values()) {
            for (int metadata = 0; metadata < 16; metadata++) {
                boolean value = useNeighborBrightness(use_neighbor_brightness, metadata, direction);
                use_neighbor_brightness[direction.ordinal() * 16 + metadata] = value;
                if (value) Block.useNeighborBrightness[id] = true;
            }
        }
    }
}
