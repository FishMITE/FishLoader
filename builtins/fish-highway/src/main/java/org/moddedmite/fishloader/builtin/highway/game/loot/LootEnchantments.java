package org.moddedmite.fishloader.builtin.highway.game.loot;

import net.minecraft.BlockBreakInfo;
import net.minecraft.DamageSource;
import net.minecraft.Enchantment;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.enchanting.EnchantedBlockLootEvent;
import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;

/** Unified enchantment level lookup for loot tables so EnchantedBlockLootEvent & EnchantedEntityLootEvent apply identically. */
public final class LootEnchantments {
    private static final Identifier FORTUNE = Identifier.withDefaultNamespace("fortune");
    private static final Identifier LOOTING = Identifier.withDefaultNamespace("looting");

    private LootEnchantments() {}

    public static int toolLevel(LootContext context, Identifier enchantmentId) {
        var tool = context.getOptionalParameter(LootContextParams.TOOL);
        int base = tool == null ? 0 : EnchantmentHelper.getLevel(context.getResolver(), tool, enchantmentId);
        if (FORTUNE.equals(enchantmentId) && context.hasParameter(LootContextParams.BLOCK_BREAK_INFO)) {
            BlockBreakInfo info = context.getParameter(LootContextParams.BLOCK_BREAK_INFO);
            if (info != null && info.world != null && !info.world.isRemote && info.getHarvester() != null) {
                var event = NeoForge.EVENT_BUS.post(new EnchantedBlockLootEvent(
                        info, tool == null ? null : ItemStack.copyItemStack(tool), base));
                return Math.clamp(event.getEnchantmentLevel(), 0, 32767);
            }
        }
        return base;
    }

    public static int entityKillLevel(LootContext context, Identifier enchantmentId) {
        int base = 0;
        Entity attacker = context.getOptionalParameter(LootContextParams.ATTACKING_ENTITY);
        if (attacker instanceof EntityLivingBase living) {
            var weapon = living.getHeldItemStack();
            if (weapon != null) base = EnchantmentHelper.getLevel(context.getResolver(), weapon, enchantmentId);
        } else if (context.hasParameter(LootContextParams.TOOL)) {
            var tool = context.getOptionalParameter(LootContextParams.TOOL);
            if (tool != null) base = EnchantmentHelper.getLevel(context.getResolver(), tool, enchantmentId);
        }
        if (LOOTING.equals(enchantmentId) && context.hasParameter(LootContextParams.THIS_ENTITY)
                && context.hasParameter(LootContextParams.DAMAGE_SOURCE)) {
            Entity victim = context.getParameter(LootContextParams.THIS_ENTITY);
            DamageSource source = context.getParameter(LootContextParams.DAMAGE_SOURCE);
            if (victim instanceof EntityLivingBase livingVictim && livingVictim.worldObj != null
                    && !livingVictim.worldObj.isRemote && source != null) {
                var event = NeoForge.EVENT_BUS.post(new EnchantedEntityLootEvent(livingVictim, source, base));
                return Math.clamp(event.getEnchantmentLevel(), 0, 32767);
            }
        }
        return base;
    }
}
