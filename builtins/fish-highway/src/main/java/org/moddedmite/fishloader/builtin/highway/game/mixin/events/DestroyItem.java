package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import org.spongepowered.asm.mixin.Mixin;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(ItemStack.class)
public abstract class DestroyItem {
    @WrapMethod(method="tryDamageItem(Lnet/minecraft/DamageSource;ILnet/minecraft/EntityLivingBase;)Lnet/minecraft/ItemDamageResult;")
    private ItemDamageResult fish$broken(DamageSource cause, int amount, EntityLivingBase owner, Operation<ItemDamageResult> original) {
        if (!(owner instanceof EntityPlayer player) || player.worldObj.isRemote) return original.call(cause,amount,owner);
        var before = ((ItemStack)(Object)this).copy();
        var result = original.call(cause,amount,owner);
        if (result != null && result.itemWasDestroyed()) EVENT_BUS.post(new PlayerDestroyItemEvent(player,before));
        return result;
    }
}
