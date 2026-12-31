/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.event;

import net.neoforged.neoforge.event.entity.player.AdvancementEvent;

import net.minecraft.Enchantment;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup.RegistryLookup;
import net.minecraft.world.item.ItemInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.enchanting.GetEnchantmentLevelEvent;

public class EventHooks {
    public static int getEnchantmentLevelSpecific(int level, ItemInstance stack, Holder<Enchantment> ench) {
        RegistryLookup<Enchantment> lookup = ench.unwrapLookup();
        if (lookup == null) {
            return level;
        }

        var enchantments = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
        enchantments.set(ench, level);
        var event = new GetEnchantmentLevelEvent(stack, enchantments, ench, lookup);
        NeoForge.EVENT_BUS.post(event);
        return enchantments.getLevel(ench);
    }

    /**
     * Fires {@link GetEnchantmentLevelEvent} and for all enchantments, returning the (possibly event-modified) enchantment map.
     *
     * @param enchantments The original enchantment map as provided by the Item.
     * @param stack        The stack being queried against.
     * @return The new enchantment map.
     */
    public static ItemEnchantments getAllEnchantmentLevels(ItemEnchantments enchantments, ItemStack stack, RegistryLookup<Enchantment> lookup) {
        var mutableEnchantments = new ItemEnchantments.Mutable(enchantments);
        var event = new GetEnchantmentLevelEvent(stack, mutableEnchantments, null, lookup);
        NeoForge.EVENT_BUS.post(event);
        return mutableEnchantments.toImmutable();
    }

    public static void onAdvancementEarnedEvent(net.minecraft.ServerPlayer player, net.minecraft.advancements.AdvancementHolder earned) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new AdvancementEvent.AdvancementEarnEvent(player, earned));
    }

    public static void onAdvancementProgressedEvent(net.minecraft.ServerPlayer player, net.minecraft.advancements.AdvancementHolder holder,
            net.minecraft.advancements.AdvancementProgress progress, String name, AdvancementEvent.AdvancementProgressEvent.ProgressType type) {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(new AdvancementEvent.AdvancementProgressEvent(player, holder, progress, name, type));
    }
}
