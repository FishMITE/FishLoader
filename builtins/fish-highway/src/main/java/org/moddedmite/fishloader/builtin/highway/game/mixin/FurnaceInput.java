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

@Mixin(Slot.class)
abstract class FurnaceInput {
    @ModifyReturnValue(method="isItemValid",at=@At("RETURN"))
    private boolean highway$accept(boolean allowed,ItemStack stack) {
        var slot=(Slot)(Object)this;
        if (!allowed || stack==null || !(slot.inventory instanceof TileEntityFurnace tile)
                || !(slot.getContainer() instanceof ContainerFurnace menu) || menu.getSlot(0)!=slot) return allowed;
        return MiteRules.acceptsInput(stack,tile.hasWorldObj()?tile.getFurnaceBlock():null);
    }

    @Redirect(method="isItemValid", at=@At(value="INVOKE",
            target="Lnet/minecraft/ContainerFurnace;canPlayerAddItemToSmelt(Lnet/minecraft/Item;)Z"))
    private boolean highway$skill(ContainerFurnace menu, Item item, ItemStack stack) {
        return MiteRules.canAddToFurnace(menu.player, stack);
    }
}
