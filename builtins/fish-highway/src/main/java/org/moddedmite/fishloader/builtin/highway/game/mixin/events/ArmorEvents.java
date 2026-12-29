package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.neoforged.neoforge.event.entity.living.*;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(InventoryPlayer.class)
abstract class ArmorEvents {
    @Shadow public ItemStack[] armorInventory;
    @WrapOperation(method="tryDamageArmor", at=@At(value="INVOKE",
            target="Lnet/minecraft/ItemStack;tryDamageItem(Lnet/minecraft/DamageSource;ILnet/minecraft/EntityLivingBase;)Lnet/minecraft/ItemDamageResult;"))
    private ItemDamageResult fish$wear(ItemStack stack, DamageSource source, int wear, EntityLivingBase entity,
                                      Operation<ItemDamageResult> original, @Local(index=5) int index) {
        var equipment = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        if (equipment != null && !equipment.damageOnHurt()) return null;
        var event = EVENT_BUS.post(new ArmorHurtEvent((EntityPlayer)entity, source, stack, index, wear));
        if (event.isCanceled() || event.getNewDamage() == 0 || armorInventory[index] != stack) return null;
        return original.call(stack, source, event.getNewDamage(), entity);
    }
}
