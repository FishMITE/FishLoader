package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.List;
import static net.minecraft.core.component.DataComponents.*;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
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
        var context = new TooltipContext(player, advanced, slot);
        var display = ((ItemStack)(Object)this).get(TOOLTIP_DISPLAY);
        if (display != null) for (var id : display.hiddenComponents()) {
            var type = net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id);
            if (type != null) context.hide(type);
        }
        ref.set(context);
        RegisterTooltipAppendersEvent.append(HEAD, (ItemStack)(Object)this, ref.get(), lines);
    }

    @Inject(method="getTooltip", at=@At(value="INVOKE", shift=At.Shift.AFTER,
            target="Lnet/minecraft/Item;addInformation(Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;Ljava/util/List;ZLnet/minecraft/Slot;)V"))
    private void fish$tooltip(CallbackInfoReturnable<List<String>> ci, @Local(index=4) java.util.ArrayList<String> lines,
                              @Share("tooltip") LocalRef<TooltipContext> ref) {
        var stack = (ItemStack)(Object)this;
        var context = ref.get();
        var data = net.minecraft.world.item.enchantment.EnchantmentHelper.nonNativeEntries(stack, stack.getItem() == Item.enchantedBook);
        if (context.shows(stack.getItem() == Item.enchantedBook ? STORED_ENCHANTMENTS : ENCHANTMENTS) && !data.levels().isEmpty()) {
            var registry = net.minecraft.world.item.enchantment.EnchantmentHelper.registries()
                    .lookupRegistry(net.minecraft.core.registries.Registries.ENCHANTMENT).orElse(null);
            data.levels().forEach((id, level) -> {
                var def = registry == null ? null : registry.getValue(id);
                if (def == null) lines.add("§8" + id + " " + level);
                else lines.add("§7" + Translator.get(def.description().getString()) + (def.maxLevel() == 1 ? "" :
                        " " + Math.min(level, def.maxLevel())));
            });
        }
        var fuel = net.minecraft.world.item.crafting.MiteRules.fuel(stack);
        if (context.shows(COOKING_FUEL) && fuel != null && fuel.burnTime() > 0) lines.add(Translator.getFormatted("fish.fuel.heat", fuel.heatLevel(), fuel.burnTime()));
        if (stack.getItem() instanceof net.minecraft.ItemBlock form) {
            if (form.getBlock() instanceof net.minecraft.world.level.block.WorkbenchBlock bench)
                lines.add(Translator.getFormatted("fish.bench.tier", bench.tierId, Math.round(100 * bench.tier().speedBonus())));
            if (form.getBlock() instanceof net.minecraft.world.level.block.FurnaceBlock furnace)
                lines.add(Translator.getFormatted("fish.furnace.max", furnace.getMaxHeatLevel()));
        }
        RegisterTooltipAppendersEvent.append(POST_CUSTOM, stack, context, lines);
        var skip = new GatherSkippedAttributeTooltipsEvent(stack, context);
        EVENT_BUS.post(skip);
        if (!context.shows(ATTRIBUTE_MODIFIERS)) skip.setSkipAll(true);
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

    @ModifyExpressionValue(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;getEnchantmentTagList()Lnet/minecraft/NBTTagList;"))
    private NBTTagList highway$enchants(NBTTagList list, @Share("tooltip") LocalRef<TooltipContext> ref) {
        return ref.get().shows(ENCHANTMENTS) ? list : null;
    }

    @Redirect(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/NBTTagCompound;hasKey(Ljava/lang/String;)Z"))
    private boolean highway$display(NBTTagCompound tag, String key, @Share("tooltip") LocalRef<TooltipContext> ref) {
        return tag.hasKey(key) && switch (key) {
            case "Lore" -> ref.get().shows(LORE);
            case "color" -> ref.get().shows(DYED_COLOR);
            default -> true;
        };
    }

    @ModifyExpressionValue(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;getAttributeModifiers()Lcom/google/common/collect/Multimap;"))
    private com.google.common.collect.Multimap<String, AttributeModifier> highway$attributes(
            com.google.common.collect.Multimap<String, AttributeModifier> values, @Share("tooltip") LocalRef<TooltipContext> ref) {
        return ref.get().shows(ATTRIBUTE_MODIFIERS) ? values : com.google.common.collect.ImmutableMultimap.of();
    }

    @ModifyExpressionValue(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ItemStack;isItemStackDamageable()Z"))
    private boolean highway$durability(boolean value, @Share("tooltip") LocalRef<TooltipContext> ref) {
        return value && ref.get().shows(DAMAGE);
    }

    @com.llamalad7.mixinextras.injector.v2.WrapWithCondition(method = "getTooltip", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Item;addInformation(Lnet/minecraft/ItemStack;Lnet/minecraft/EntityPlayer;Ljava/util/List;ZLnet/minecraft/Slot;)V"))
    private boolean highway$itemDetails(Item item, ItemStack stack, EntityPlayer player, List<String> lines,
                                        boolean advanced, Slot slot, @Share("tooltip") LocalRef<TooltipContext> ref) {
        var context = ref.get();
        if (item instanceof ItemEnchantedBook) return context.shows(STORED_ENCHANTMENTS);
        if (item instanceof ItemPotion) return context.shows(POTION_CONTENTS);
        if (item instanceof ItemFirework) return context.shows(FIREWORKS);
        if (item instanceof ItemFireworkCharge) return context.shows(FIREWORK_EXPLOSION);
        if (item instanceof ItemEditableBook) return context.shows(WRITTEN_BOOK_CONTENT);
        if (item instanceof ItemMap) return context.shows(MAP_ID);
        return true;
    }
}
