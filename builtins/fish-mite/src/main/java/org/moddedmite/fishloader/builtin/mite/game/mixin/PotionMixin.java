package org.moddedmite.fishloader.builtin.mite.game.mixin;

import net.minecraft.Potion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(Potion.class)
public abstract class PotionMixin {
    // Packet41EntityEffect carries an unsigned byte. Old mods may use the entire range.
    @ModifyConstant(method = "<clinit>", constant = @Constant(intValue = 32), allow = 1)
    private static int mite$potionCapacity(int original) {
        return 1 << Byte.SIZE;
    }
}
