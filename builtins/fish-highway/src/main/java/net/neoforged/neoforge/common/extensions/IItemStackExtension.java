package net.neoforged.neoforge.common.extensions;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.enchantment.EnchantmentDefinition;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.common.ToolUseContext;
import net.neoforged.neoforge.common.ToolUseResult;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.neoforge.capabilities.ItemCapability;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public interface IItemStackExtension extends net.minecraft.core.TypedInstance<Item> {
    @Override
    default net.minecraft.core.Holder<Item> typeHolder() {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.wrapAsHolder(stack().getItem());
    }

    default boolean matchesComponents(net.minecraft.advancements.criterion.DataComponentMatchers matchers,
                                      HolderLookup.Provider lookup) {
        return matchers.test(stack(), lookup);
    }

    default ItemStack copyWithComponents(net.minecraft.core.component.DataComponentPatch patch) {
        var result = stack().copy();
        result.applyComponents(patch);
        return result;
    }

    /** Keep explicit overrides and removals while switching to the new item's defaults. */
    default void changeItemPreservingComponents(net.minecraft.Item item) {
        var holder = (net.minecraft.core.component.MutableDataComponentHolder) this;
        var patch = holder.getComponentsPatch();
        ((ItemStack)(Object)this).itemID = item.itemID;
        holder.applyComponents(patch);
    }

    default int getEnchantmentLevel(HolderLookup.Provider registries, Identifier id) {
        return EnchantmentHelper.getLevel(registries, (ItemStack)(Object)this, id);
    }

    default java.util.Map<Identifier, Integer> getAllEnchantments(HolderLookup.Provider registries) {
        return EnchantmentHelper.getAllLevels(registries, (ItemStack)(Object)this);
    }

    default int getEnchantmentLevel(net.minecraft.Enchantment enchantment) {
        return net.minecraft.EnchantmentHelper.getEnchantmentLevel(enchantment, (ItemStack)(Object)this);
    }
    default java.util.Map<net.minecraft.Enchantment,Integer> getAllEnchantments() {
        var levels = new java.util.LinkedHashMap<net.minecraft.Enchantment,Integer>();
        for (var enchantment : net.minecraft.Enchantment.enchantmentsList) {
            if (enchantment == null) continue;
            int level = getEnchantmentLevel(enchantment);
            if (level > 0) levels.put(enchantment,level);
        }
        return java.util.Collections.unmodifiableMap(levels);
    }

    default boolean canEquip(EquipmentSlot slot, net.minecraft.EntityLivingBase entity) {
        var stack = (ItemStack)(Object)this;
        var equipment = stack.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        if (slot != EquipmentSlot.MAINHAND && entity instanceof net.minecraft.EntityPlayer player
                && player.hasCurse(net.minecraft.Curse.cannot_wear_armor, true)) return false;
        if (slot != EquipmentSlot.MAINHAND && equipment != null && (!equipment.allows(entity) || equipment.slot() != slot)) return false;
        return stack.stackSize > 0 && slot != null && stack.getItem() instanceof IItemExtension item
                && item.canEquip(stack, slot, entity);
    }
    default ItemAttributeModifiers getEquipmentModifiers() {
        var stack = (ItemStack)(Object)this;
        if (stack.stackSize <= 0 || !(stack.getItem() instanceof IItemExtension item)) return ItemAttributeModifiers.EMPTY;
        var modifiers = stack.get(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers == null) modifiers = item.getDefaultAttributeModifiers(stack);
        return net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(
                new net.neoforged.neoforge.event.ItemAttributeModifierEvent(stack, modifiers)).build();
    }

    default <T, C> T getCapability(ItemCapability<T, C> capability, C context) {
        return capability.getCapability((ItemStack) (Object) this, context);
    }

    default <T> T getCapability(ItemCapability<T, Void> capability) {
        return capability.getCapability((ItemStack) (Object) this, null);
    }

    default boolean canPerformAction(net.neoforged.neoforge.common.ItemAbility action) {
        ItemStack stack = (ItemStack) (Object) this;
        if (action == null || stack.stackSize <= 0 || stack.itemID < 0
                || stack.itemID >= net.minecraft.Item.itemsList.length) return false;
        return stack.getItem() instanceof IItemExtension item && item.canPerformAction(stack, action);
    }

    private ItemStack stack() { return (ItemStack)(Object)this; }
    private IItemExtension owner() { return (IItemExtension)stack().getItem(); }

    default ToolUseResult onItemUseFirst(ToolUseContext context) {
        return owner().onItemUseFirst(stack(), context);
    }

    default boolean doesSneakBypassUse(World level, BlockPos pos, EntityPlayer player) {
        return owner().doesSneakBypassUse(stack(), level, pos, player);
    }

    default boolean onLeftClickEntity(EntityPlayer player, Entity target) {
        return owner().onLeftClickEntity(stack(), player, target);
    }

    default boolean onDroppedByPlayer(EntityPlayer player) {
        return owner().onDroppedByPlayer(stack(), player);
    }

    default boolean onEntitySwing(EntityLivingBase entity, InteractionHand hand) {
        return owner().onEntitySwing(stack(), entity, hand);
    }

    default void onUseTick(World level, EntityLivingBase user, int remaining) {
        owner().onUseTick(level, user, stack(), remaining);
    }

    default void onStopUsing(EntityLivingBase entity, int remaining) {
        owner().onStopUsing(stack(), entity, remaining);
    }

    default boolean canContinueUsing(ItemStack next) {
        return owner().canContinueUsing(stack(), next);
    }

    default boolean shouldCauseBlockBreakReset(ItemStack next) {
        return owner().shouldCauseBlockBreakReset(stack(), next);
    }

    default boolean shouldCauseReequipAnimation(ItemStack next, boolean slotChanged) {
        return owner().shouldCauseReequipAnimation(stack(), next, slotChanged);
    }

    default int getEntityLifespan(World level) {
        return owner().getEntityLifespan(stack(), level);
    }

    default boolean onEntityItemUpdate(EntityItem entity) {
        return owner().onEntityItemUpdate(stack(), entity);
    }

    default boolean canBeHurtBy(DamageSource source) {
        var resistance = stack().get(net.minecraft.core.component.DataComponents.DAMAGE_RESISTANT);
        return (resistance == null || !resistance.isResistantTo(source)) && owner().canBeHurtBy(stack(), source);
    }

    default String getCreatorModId() {
        return owner().getCreatorModId(stack());
    }

    default ItemStack getCraftingRemainder() {
        return owner().getCraftingRemainder(stack());
    }

    default boolean hasCustomEntity() {
        return owner().hasCustomEntity(stack());
    }

    default Entity createEntity(World level, Entity original) {
        return owner().createEntity(level, original, stack());
    }

    default void onDestroyed(EntityItem entity, DamageSource source) { owner().onDestroyed(entity, source); }

    default boolean supportsEnchantment(EnchantmentDefinition enchantment) {
        return owner().supportsEnchantment(stack(), enchantment);
    }

    default boolean isPrimaryItemFor(EnchantmentDefinition enchantment) {
        return owner().isPrimaryItemFor(stack(), enchantment);
    }

    default boolean isCombineRepairable() { return owner().isCombineRepairable(stack()); }
    default boolean canFitInsideContainerItems() { return owner().canFitInsideContainerItems(stack()); }
    default void clientInventoryTick(EntityPlayer player, int slot, boolean selected) {
        owner().clientInventoryTick(stack(), player, slot, selected);
    }
    default boolean isNotReplaceableByPickAction(EntityPlayer player) {
        return owner().isNotReplaceableByPickAction(stack(), player);
    }
    default boolean isGazeDisguise(EntityPlayer player, EntityLivingBase observer) {
        return owner().isGazeDisguise(stack(), player, observer);
    }
    default ToolUseResult onEntityInteract(EntityPlayer player, Entity target) {
        return owner().onEntityInteract(stack(), player, target);
    }
    default boolean canMergeEntities(EntityItem self, EntityItem other) {
        return owner().canMergeEntities(stack(), self, other);
    }

    default MiteRules.Food getFoodValues(EntityPlayer consumer) { return MiteRules.food(stack(),consumer); }
    default int getMinimumSmeltingHeat() { return MiteRules.minimumHeat(stack()); }

    default int getHarvestWear(net.minecraft.BlockBreakInfo info) {
        return MiteRules.harvestWear(stack(), info);
    }

    default int getAttackWear(net.minecraft.EntityLivingBase target) {
        var stack = stack();
        if (stack.getItem() instanceof net.minecraft.ItemTool tool) return tool.getToolDecayFromAttackingEntity(stack, target);
        var weapon = stack.get(net.minecraft.core.component.DataComponents.WEAPON);
        return weapon == null ? 0 : weapon.itemDamagePerAttack();
    }
}
