package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.ItemStack;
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
}
