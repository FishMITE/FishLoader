package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import java.util.*;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;
import net.neoforged.neoforge.common.extensions.IEnchantmentExtension;

@Mixin(EnchantmentHelper.class)
public abstract class EnchantmentQueries {
    @Unique private static final ThreadLocal<IdentityHashMap<ItemStack,BitSet>> fish$active =
            ThreadLocal.withInitial(IdentityHashMap::new);

    @Inject(method="getEnchantmentLevel(ILnet/minecraft/ItemStack;)I", at=@At("RETURN"), cancellable=true)
    private static void fish$level(int id, ItemStack stack, CallbackInfoReturnable<Integer> ci) {
        if (stack == null || id < 0 || id >= Enchantment.enchantmentsList.length) return;
        var enchantment = Enchantment.enchantmentsList[id];
        if (enchantment == null) return;
        var active = fish$active.get();
        var ids = active.computeIfAbsent(stack, s -> new BitSet());
        if (ids.get(id)) return;
        ids.set(id);
        try {
            int stored = ci.getReturnValueI();
            int effective = ((net.neoforged.neoforge.common.extensions.IItemExtension)stack.getItem())
                    .getEnchantmentLevel(stack, enchantment, stored);
            var event = EVENT_BUS.post(new GetEnchantmentLevelEvent(stack,enchantment,stored,effective));
            ci.setReturnValue(Math.max(0,Math.min(32767,event.getLevel())));
        } finally {
            ids.clear(id);
            if (ids.isEmpty()) active.remove(stack);
        }
    }

    @Redirect(method="mapEnchantmentData",at=@At(value="INVOKE",
            target="Lnet/minecraft/Enchantment;canEnchantItem(Lnet/minecraft/Item;)Z"))
    private static boolean fish$apply(Enchantment enchantment, Item item, int level, ItemStack stack) {
        return ((IEnchantmentExtension)enchantment).canApplyAtEnchantingTable(stack);
    }

    @Redirect(method="buildEnchantmentList", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getItemEnchantability()I"))
    private static int highway$value(Item item, java.util.Random random, ItemStack stack, int level) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.enchantability(stack);
    }

    @Redirect(method="addRandomEnchantment", at=@At(value="INVOKE", target="Lnet/minecraft/EnchantmentHelper;getEnchantmentLevelsAlteredByItemEnchantability(ILnet/minecraft/Item;)I"))
    private static int highway$power(int power, Item item, java.util.Random random, ItemStack stack, int level) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.adjustedPower(power, stack);
    }
}
