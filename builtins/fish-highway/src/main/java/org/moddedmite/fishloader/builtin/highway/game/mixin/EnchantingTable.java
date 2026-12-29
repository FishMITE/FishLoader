package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.neoforged.neoforge.event.entity.player.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import net.neoforged.neoforge.event.enchanting.EnchantmentLevelSetEvent;

@Mixin(ContainerEnchantment.class)
public abstract class EnchantingTable {
    @Unique private java.util.List<EnchantmentData> fish$selection;

    @Redirect(method="enchantItem",at=@At(value="INVOKE",
            target="Lnet/minecraft/EnchantmentHelper;buildEnchantmentList(Ljava/util/Random;Lnet/minecraft/ItemStack;I)Ljava/util/List;"))
    private java.util.List<?> fish$roll(java.util.Random random, ItemStack item, int level) {
        var menu = (ContainerEnchantment)(Object)this;
        var result = fish$selection != null ? null : net.minecraft.world.item.enchantment.EnchantmentHelper.rollTable(
                net.minecraft.world.item.enchantment.EnchantmentHelper.registries(), item, level, random);
        if (result == null) {
            var choices = fish$selection != null ? fish$selection : EnchantmentHelper.buildEnchantmentList(random,item,level);
            if (choices == null || choices.isEmpty()) return null;
            if (item.getItem() == Item.book) return choices;
            result = item.copy();
            for (Object choice : choices) {
                var entry = (EnchantmentData)choice;
                if (!net.minecraft.world.item.enchantment.EnchantmentHelper.addNative(
                        result, entry.enchantmentobj, entry.enchantmentLevel)) return null;
            }
        }
        // The native affordability and special-item checks precede this call. Null skips native payment and writes.
        int cost = Enchantment.getExperienceCost(level);
        if (menu.player.experience < cost && !menu.player.capabilities.isCreativeMode) return null;
        menu.player.addExperience(-cost);
        menu.tableInventory.setInventorySlotContents(0, result);
        menu.getSlot(0).onSlotChanged();
        EVENT_BUS.post(new PlayerEnchantedItemEvent(menu.player, fish$input, result.copy(),
                Math.max(0, fish$xp - menu.player.experience)));
        return null;
    }

    @Redirect(method="enchantItem", at=@At(value="FIELD", opcode=181, target="Lnet/minecraft/ItemStack;itemID:I"))
    private void fish$convertBook(ItemStack stack, int id) {
        ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack)
                .changeItemPreservingComponents(Item.itemsList[id]);
    }

    @Unique private boolean fish$busy;
    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="enchantItem")
    private boolean fish$attempt(EntityPlayer player,int row,com.llamalad7.mixinextras.injector.wrapoperation.Operation<Boolean> original) {
        if (fish$busy) return false;
        fish$busy = true;
        try { return original.call(player,row); }
        finally { fish$row = -1; fish$selection = null; fish$input = null; fish$busy = false; }
    }

    @Unique private ItemStack fish$input;
    @Unique private int fish$xp;

    @Inject(method="enchantItem",at=@At(value="INVOKE",target="Lnet/minecraft/Slot;onSlotChanged()V",shift=At.Shift.AFTER))
    private void fish$success(EntityPlayer player,int row,CallbackInfoReturnable<Boolean> ci) {
        var menu = (ContainerEnchantment)(Object)this;
        var result = menu.tableInventory.getStackInSlot(0);
        if (!menu.world.isRemote && result != null && !ItemStack.areItemStacksEqual(result,fish$input))
            EVENT_BUS.post(new PlayerEnchantedItemEvent(player,fish$input,result.copy(),Math.max(0,fish$xp-player.experience)));
    }

    @Unique private int fish$row = -1, fish$price;

    @Inject(method="calcEnchantmentLevelsForSlot",at=@At("RETURN"),cancellable=true)
    private void fish$offer(java.util.Random random,int row,int books,ItemStack stack,CallbackInfoReturnable<Integer> ci) {
        var menu = (ContainerEnchantment)(Object)this;
        if (menu.world.isRemote || stack == null) return;
        int original = ci.getReturnValueI();
        var event = EVENT_BUS.post(new EnchantmentLevelSetEvent(menu.player,stack.copy(),row,books,original,original));
        ci.setReturnValue(Math.max(0,Math.min(Short.MAX_VALUE,event.getLevel())));
    }

    @Inject(method="enchantItem",at=@At("HEAD"),cancellable=true)
    private void fish$check(EntityPlayer player,int row,CallbackInfoReturnable<Boolean> ci) {
        var menu = (ContainerEnchantment)(Object)this;
        if (row < 0 || row >= menu.enchantLevels.length || player != menu.player) { ci.setReturnValue(false); return; }
        if (menu.world.isRemote) return;
        var item = menu.tableInventory.getStackInSlot(0);
        int level = menu.enchantLevels[row];
        if (item == null || level <= 0 || player.openContainer != menu || !menu.canInteractWith(player)) {
            ci.setReturnValue(false);
            return;
        }
        var original = item.copy();
        var event = EVENT_BUS.post(new PlayerEnchantItemEvent.Pre(player,item.copy(),row,level));
        if (event.isCanceled() || event.getLevel() <= 0 || event.getLevel() > Short.MAX_VALUE
                || player.openContainer != menu || menu.enchantLevels[row] != level
                || !ItemStack.areItemStacksEqual(original,menu.tableInventory.getStackInSlot(0))) {
            ci.setReturnValue(false);
            return;
        }
        fish$selection = null;
        if (!event.getEnchantments().isEmpty()) {
            var chosen = new java.util.ArrayList<EnchantmentData>();
            for (var entry : event.getEnchantments().entrySet()) {
                var enchant = entry.getKey();
                var rank = entry.getValue();
                if (enchant == null || enchant.effectId < 0 || enchant.effectId >= Enchantment.enchantmentsList.length
                        || rank == null || rank < 1 || rank > enchant.getNumLevels()
                        || Enchantment.get(enchant.effectId) != enchant
                        || (item.getItem() != Item.book && !((net.neoforged.neoforge.common.extensions.IEnchantmentExtension)
                            enchant).canApplyAtEnchantingTable(item))
                        || chosen.stream().anyMatch(d -> !enchant.canApplyTogether(d.enchantmentobj)
                            || !d.enchantmentobj.canApplyTogether(enchant))) {
                    ci.setReturnValue(false);
                    return;
                }
                chosen.add(new EnchantmentData(enchant,rank));
            }
            fish$selection = chosen;
        }
        fish$input = original;
        fish$xp = player.experience;
        fish$row = row;
        fish$price = event.getLevel();
    }

    // Read the accepted level for both cost and roll without overwriting the synchronized offers.
    @Redirect(method="enchantItem",at=@At(value="FIELD",target="Lnet/minecraft/ContainerEnchantment;enchantLevels:[I"))
    private int[] fish$accepted(ContainerEnchantment menu) {
        if (menu.world.isRemote || fish$row < 0) return menu.enchantLevels;
        var levels = menu.enchantLevels.clone();
        levels[fish$row] = fish$price;
        return levels;
    }

    // The native visibility mask decides which positions contribute. Round only after summing.
    @Redirect(method="getNumAccessibleBookshelves", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;getBlock(III)Lnet/minecraft/Block;"))
    private Block highway$bonus(World world, int x, int y, int z,
            @com.llamalad7.mixinextras.sugar.Share("power") com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef power) {
        var state = org.moddedmite.fishloader.builtin.highway.game.Highway.getBlockState(world,x,y,z);
        float value = state.getEnchantPowerBonus(world, new net.minecraft.core.BlockPos(x,y,z));
        if (Float.isFinite(value)) power.set(power.get() + value);
        return null;
    }

    @Inject(method="getNumAccessibleBookshelves", at=@At("RETURN"), cancellable=true)
    private void highway$total(CallbackInfoReturnable<Integer> result,
            @com.llamalad7.mixinextras.sugar.Share("power") com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef power) {
        result.setReturnValue(Math.max(0, (int)power.get()));
    }

    @Redirect(method="calcEnchantmentLevelsForSlot", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getItemEnchantability()I"))
    private int highway$value(Item item, java.util.Random random, int slot, int shelves, ItemStack stack) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.enchantability(stack);
    }

    @Redirect(method="calcEnchantmentLevelsForSlot", at=@At(value="INVOKE", target="Lnet/minecraft/EnchantmentHelper;getEnchantmentLevelsAlteredByItemEnchantability(ILnet/minecraft/Item;)I"))
    private int highway$power(int power, Item item, java.util.Random random, int slot, int shelves, ItemStack stack) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.adjustedPower(power, stack);
    }
}
