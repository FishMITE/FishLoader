package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.common.extensions.IItemExtension;

@Mixin(SlotRepairOrEnchantConsumable.class)
public abstract class AnvilIngredient {
    @Shadow private BlockAnvil anvil;
    @Redirect(method="isItemValid", at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;isRepairItem()Z"))
    private boolean highway$repairIngredient(ItemStack candidate) {
        if (candidate.getItem() instanceof IItemExtension ext && ext.isAnvilIngredient(candidate)) return true;
        var base = ((Slot)(Object)this).inventory.getStackInSlot(0);
        if (base == null) return candidate.isRepairItem();
        var menu = ((Slot)(Object)this).getContainer();
        var player = menu instanceof ContainerRepair repair ? repair.player : null;
        return new net.minecraft.world.item.crafting.MiteRules.Repair(base, candidate, player, anvil)
                .material(anvil != null && anvil.getIsRepairable(base, candidate));
    }

    @Inject(method="isItemValid",at=@At("RETURN"),cancellable=true)
    private void fish$accept(ItemStack stack,CallbackInfoReturnable<Boolean> ci) {
        if (stack != null && !net.minecraft.world.item.enchantment.EnchantmentHelper
                .definitionEntries(stack, false).levels().isEmpty()) {
            ci.setReturnValue(false);
        }
    }
}
