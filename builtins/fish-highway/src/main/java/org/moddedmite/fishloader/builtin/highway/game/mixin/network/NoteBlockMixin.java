package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.Packet54PlayNoteBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Packet54PlayNoteBlock.class)
public abstract class NoteBlockMixin {
    @ModifyConstant(method = {"readPacketData", "writePacketData"}, constant = @Constant(intValue = 4095), require = 2)
    private int highway$wideField(int original) {
        return org.moddedmite.fishloader.builtin.highway.game.registry.RuntimeSlots.BLOCK_MASK;
    }
}
