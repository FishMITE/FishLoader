package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.neoforged.neoforge.common.extensions.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import com.llamalad7.mixinextras.injector.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

@Mixin(ItemBlock.class)
abstract class HarvestTooltip {
    @Redirect(method="addInformation",at=@At(value="INVOKE",target="Lnet/minecraft/Block;getMinHarvestLevel(I)I"))
    private int highway$level(Block block,int meta,ItemStack stack,EntityPlayer player,java.util.List lines,boolean advanced,Slot slot) {
        var state=org.moddedmite.fishloader.builtin.highway.game.item.BlockItemState.restore(block,stack,meta);
        return new MiteRules.Harvest(null,state,null,null,player).requiredLevel(block.getMinHarvestLevel(meta));
    }
}
