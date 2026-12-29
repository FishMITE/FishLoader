package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import static net.minecraft.core.component.DataComponents.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import static net.minecraft.core.registries.BuiltInRegistries.ITEM;

@Mixin(ItemStack.class)
public abstract class ItemTooltipMixin {
    @Inject(method = "hasEffect", at = @At("RETURN"), cancellable = true)
    private void highway$enchantmentGlint(CallbackInfoReturnable<Boolean> ci) {
        var stack = (ItemStack)(Object)this;
        Boolean override = stack.get(net.minecraft.core.component.DataComponents.ENCHANTMENT_GLINT_OVERRIDE);
        if (override != null) {
            ci.setReturnValue(override);
            return;
        }
        if (!ci.getReturnValueZ() && !EnchantmentHelper.getDataEnchantments(stack,
                stack.getItem() == net.minecraft.Item.enchantedBook).levels().isEmpty()) ci.setReturnValue(true);
    }

    // Both ID formats pass the closing parenthesis (or an empty suffix) last.
    @Redirect(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Ljava/lang/String;format(Ljava/lang/String;[Ljava/lang/Object;)Ljava/lang/String;",
            remap = false), require = 2, allow = 2)
    private String highway$showResourceName(String format, Object[] args) {
        var key = ITEM.getKey(((ItemStack) (Object) this).getItem());
        return (key == null ? "unknown" : key.toString()) + args[args.length - 1];
    }

    @Inject(method = "getRarity", at = @At("HEAD"), cancellable = true)
    private void highway$rarity(CallbackInfoReturnable<EnumRarity> ci) {
        var rarity = ((ItemStack)(Object)this).get(RARITY);
        if (rarity != null) ci.setReturnValue(rarity);
    }

    @WrapMethod(method = "getTooltip")
    private List<String> highway$visibility(EntityPlayer player, boolean advanced, Slot slot, Operation<List<String>> original) {
        var display = ((ItemStack)(Object)this).get(TOOLTIP_DISPLAY);
        return display != null && display.hideTooltip() ? new java.util.ArrayList<>() : original.call(player, advanced, slot);
    }
}
