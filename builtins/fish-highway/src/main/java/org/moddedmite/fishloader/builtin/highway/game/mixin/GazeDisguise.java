package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(EntityEnderman.class)
abstract class GazeDisguise {
    @Redirect(method="shouldAttackPlayer", at=@At(value="FIELD", target="Lnet/minecraft/ItemStack;itemID:I"))
    private int highway$disguise(ItemStack helmet, EntityPlayer player) {
        return ((IItemStackExtension)(Object)helmet).isGazeDisguise(player, (EntityEnderman)(Object)this)
                ? Block.pumpkin.blockID : -1;
    }
}
