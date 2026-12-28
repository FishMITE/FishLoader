package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.List;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.neoforged.neoforge.common.tooltip.*;
import net.neoforged.neoforge.event.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static net.neoforged.neoforge.common.tooltip.TooltipLocation.*;

@Mixin(ItemStack.class)
abstract class EquipmentTooltip {
    @Inject(method="getTooltip", at=@At(value="INVOKE",
            target="Lnet/minecraft/Item;addInformationBeforeEnchantments(Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;Ljava/util/List;ZLnet/minecraft/Slot;)V"))
    private void fish$head(EntityPlayer player, boolean advanced, Slot slot, CallbackInfoReturnable<List<String>> ci,
                           @Local(index=4) java.util.ArrayList<String> lines, @Share("tooltip") LocalRef<TooltipContext> ref) {
        ref.set(new TooltipContext(player, advanced, slot));
        RegisterTooltipAppendersEvent.append(HEAD, (ItemStack)(Object)this, ref.get(), lines);
    }

    @Inject(method="getTooltip", at=@At(value="INVOKE", shift=At.Shift.AFTER,
            target="Lnet/minecraft/Item;addInformation(Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;Ljava/util/List;ZLnet/minecraft/Slot;)V"))
    private void fish$tooltip(CallbackInfoReturnable<List<String>> ci, @Local(index=4) java.util.ArrayList<String> lines,
                              @Share("tooltip") LocalRef<TooltipContext> ref) {
        var stack = (ItemStack)(Object)this;
        var context = ref.get();
        var data = net.minecraft.world.item.enchantment.EnchantmentHelper.getDataEnchantments(stack, stack.getItem() == Item.enchantedBook);
        if (!data.levels().isEmpty()) {
            var registry = net.minecraft.world.item.enchantment.EnchantmentHelper.registries()
                    .lookupRegistry(net.minecraft.core.registries.Registries.ENCHANTMENT_DEFINITION).orElse(null);
            data.levels().forEach((id, level) -> {
                var def = registry == null ? null : registry.getValue(id);
                if (def == null) lines.add("§8" + id + " " + level);
                else lines.add("§7" + Translator.get(def.description()) + (def.maxLevel() == 1 ? "" :
                        " " + Math.min(level, def.maxLevel())));
            });
        }
        var fuel = org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps.fuel(stack);
        if (fuel != null) lines.add(Translator.getFormatted("fish.fuel.heat", fuel.heatLevel(), fuel.burnTime()));
        if (stack.getItem() instanceof net.minecraft.ItemBlock form) {
            if (form.getBlock() instanceof net.minecraft.world.level.block.WorkbenchBlock bench)
                lines.add(Translator.getFormatted("fish.bench.tier", bench.tierId, Math.round(100 * bench.tier().speedBonus())));
            if (form.getBlock() instanceof net.minecraft.world.level.block.FurnaceBlock furnace)
                lines.add(Translator.getFormatted("fish.furnace.max", furnace.getMaxHeatLevel()));
        }
        RegisterTooltipAppendersEvent.append(POST_CUSTOM, stack, context, lines);
        var skip = new GatherSkippedAttributeTooltipsEvent(stack, context);
        EVENT_BUS.post(skip);
        for (var e : ((IItemStackExtension)this).getEquipmentModifiers().modifiers()) {
            if (skip.isSkipped(e.id()) || skip.isSkipped(e.slot())) continue;
            String amount = e.operation().ordinal() == 0 ? Double.toString(e.amount()) : (100 * e.amount()) + "%";
            String name = e.attribute().value().getAttributeUnlocalizedName();
            String translated = StatCollector.translateToLocal("attribute.name." + name);
            lines.add(e.slot() + " " + (translated.equals("attribute.name." + name) ? name : translated)
                    + " " + (e.amount() > 0 ? "+" : "") + amount);
        }
        EVENT_BUS.post(new AddAttributeTooltipsEvent(stack, lines::add, context, !skip.isSkippingAll()));
        RegisterTooltipAppendersEvent.append(PRE_ITEM_INFO, stack, context, lines);
    }

    // Run before TooltipEvents posts the editable final list at the default order (1000).
    @Inject(method="getTooltip", at=@At("RETURN"), order=900)
    private void fish$tail(CallbackInfoReturnable<List<String>> ci, @Share("tooltip") LocalRef<TooltipContext> ref) {
        RegisterTooltipAppendersEvent.append(TAIL, (ItemStack)(Object)this, ref.get(), ci.getReturnValue());
    }
}
