package org.moddedmite.fishloader.builtin.highway.game.mixin;

import static net.minecraft.core.component.MiteDataComponents.MELEE_DAMAGE_BONUS;

import static org.moddedmite.fishloader.builtin.highway.game.item.NativeItemDefaults.nativeValues;
import net.minecraft.world.item.crafting.MiteRules;
import static net.minecraft.core.component.DataComponents.*;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemStack.class)
abstract class StackRules {
    @Inject(method="hasEnchantment", at=@At("HEAD"), cancellable=true)
    private void highway$has(Enchantment enchantment, boolean only, CallbackInfoReturnable<Boolean> ci) {
        var stack = (ItemStack)(Object)this;
        var target = BuiltInRegistries.NATIVE_ENCHANTMENT.wrapAsHolder(enchantment);
        if (!only) ci.setReturnValue(EnchantmentHelper.getEnchantmentLevel(enchantment.effectId, stack) > 0);
        else {
            var levels = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).getAllEnchantments(BuiltInRegistries.NATIVE_ENCHANTMENT);
            ci.setReturnValue(levels.size() == 1 && levels.getLevel(target) > 0);
        }
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="addEnchantment")
    private void highway$apply(Enchantment enchantment, int level,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        var stack = (ItemStack)(Object)this;
        int next = ((IItemExtension)stack.getItem()).applyEnchantments(stack, enchantment, level);
        if (next > 0) original.call(enchantment, Math.min(127, next));
    }

    @Redirect(method="getRepairItem", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getRepairItem()Lnet/minecraft/Item;"))
    private Item highway$ingredient(Item item) {
        return ((IItemExtension)item).getRepairItem((ItemStack)(Object)this);
    }

    @Redirect(method="getMaterialForRepairs", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getMaterialForRepairs()Lnet/minecraft/Material;"))
    private Material highway$material(Item item) {
        return ((IItemExtension)item).getMaterialForRepairs((ItemStack)(Object)this);
    }

    @Redirect(method="getRepairCost", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getRepairCost()I"))
    private int highway$cost(Item item) {
        return ((IItemExtension)item).getRepairCost((ItemStack)(Object)this);
    }

    @Redirect(method="hasRepairCost", at=@At(value="INVOKE", target="Lnet/minecraft/Item;hasRepairCost()Z"))
    private boolean highway$repairable(Item item) {
        var stack = (ItemStack)(Object)this;
        int cost = stack.getRepairCost();
        return cost > 0 && cost <= stack.getMaxDamage();
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="getStrVsBlock")
    private float highway$stackTool(Block block,int meta,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Float> original) {
        if (block==null || meta<0 || meta>15) return original.call(block,meta);
        if (RuleScopes.TOOL.isBound()) {
            var active = RuleScopes.TOOL.get();
            if (active.tool()==(Object)this && active.state().getBlock()==block && active.state().getMetadata()==meta)
                return active.strength(original.call(block,meta));
        }
        var context=RuleScopes.harvest((ItemStack)(Object)this,block,meta,null,null,null);
        return ScopedValue.where(RuleScopes.TOOL,context).call(() -> context.strength(original.call(block,meta)));
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="onItemUseFinish")
    private void highway$use(World level,EntityPlayer player,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        var stack=(ItemStack)(Object)this;
        if (level.isRemote || player.getHeldItemStack() != stack || stack.stackSize <= 0) return;
        if (nativeValues(stack).has(CONSUMABLE) && !stack.has(CONSUMABLE)) return;
        org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.run(player, stack, true, () -> {
            if (!stack.isIngestable()) {
                original.call(level, player);
                return true;
            }
            var meal = new RuleScopes.Meal(stack.copy(), player);
            ScopedValue.where(RuleScopes.MEAL, meal).run(() -> {
                original.call(level, player);
                // Milk and some modded vessels call FoodStats directly.
                if (!meal.applied() && meal.stack().has(FOOD)) player.addFoodValue(meal.stack().getItem());
            });
            return true;
        });
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="onPlayerStoppedUsing")
    private void highway$release(World level, EntityPlayer player, int remaining,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        org.moddedmite.fishloader.builtin.highway.game.item.ItemUse.release(player, (ItemStack)(Object)this, remaining,
                () -> original.call(level, player, remaining));
    }

    @Inject(method="getNutrition",at=@At("HEAD"),cancellable=true)
    private void highway$nutrition(CallbackInfoReturnable<Integer> ci) {
        ci.setReturnValue(MiteRules.food((ItemStack)(Object)this,null).nutrition());
    }
    @Inject(method="getSatiation",at=@At("HEAD"),cancellable=true)
    private void highway$satiation(EntityPlayer player,CallbackInfoReturnable<Integer> ci) {
        ci.setReturnValue(MiteRules.food((ItemStack)(Object)this,player).satiation());
    }
    @Redirect(method="getTooltip",at=@At(value="INVOKE",target="Lnet/minecraft/TileEntityFurnace;getHeatLevelRequired(I)I"))
    private int highway$heat(int ignored) { return MiteRules.minimumHeat((ItemStack)(Object)this); }


    // R196 calculates actual melee damage from the equipped attribute, not the tooltip getter.
    @Inject(method="getAttributeModifiers", at=@At("RETURN"), cancellable=true)
    private void highway$attack(CallbackInfoReturnable<com.google.common.collect.Multimap<String, AttributeModifier>> ci) {
        var stack = (ItemStack)(Object)this;
        var bonus = stack.get(MELEE_DAMAGE_BONUS);
        boolean override = stack.has(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS);
        var base = nativeValues(stack).get(MELEE_DAMAGE_BONUS);
        if (!override && java.util.Objects.equals(bonus, base)) return;
        com.google.common.collect.Multimap<String, AttributeModifier> values = com.google.common.collect.HashMultimap.create();
        if (!override) values.putAll(ci.getReturnValue());
        if (bonus != null || base != null) {
            var attack = SharedMonsterAttributes.attackDamage.getAttributeUnlocalizedName();
            values.get(attack).removeIf(modifier -> "Tool modifier".equals(modifier.getName()));
            if (bonus != null) values.put(attack, new AttributeModifier(java.util.UUID.fromString("71c6b98e-3da8-4ef7-9d8b-9d6607f2f53d"),
                    "Weapon modifier", bonus, 0).setSaved(false));
        }
        ci.setReturnValue(values);
    }

    @Inject(method="getMeleeDamageBonus", at=@At("HEAD"), cancellable=true)
    private void highway$weaponBonus(CallbackInfoReturnable<Float> ci) {
        var bonus = ((ItemStack)(Object)this).get(MELEE_DAMAGE_BONUS);
        if (bonus != null) ci.setReturnValue(bonus);
        else if (nativeValues(((ItemStack)(Object)this).getItem()).has(MELEE_DAMAGE_BONUS)) ci.setReturnValue(0f);
    }

    @Inject(method="hitEntity", at=@At("RETURN"))
    private void highway$weaponWear(EntityLivingBase target, EntityPlayer player, CallbackInfo ci) {
        var stack = (ItemStack)(Object)this;
        if (stack.getItem() instanceof ItemTool || player.worldObj.isRemote || player.capabilities.isCreativeMode) return;
        var weapon = stack.get(net.minecraft.core.component.DataComponents.WEAPON);
        if (weapon != null && weapon.itemDamagePerAttack() > 0)
            stack.tryDamageItem(DamageSource.generic, weapon.itemDamagePerAttack(), player);
    }

    @Redirect(method="isEnchantable", at=@At(value="INVOKE", target="Lnet/minecraft/Item;getItemEnchantability()I"))
    private int highway$enchantability(Item item) {
        return net.minecraft.world.item.enchantment.EnchantmentHelper.enchantability((ItemStack)(Object)this);
    }

    @Inject(method="hasMaterial(Lnet/minecraft/Material;Z)Z", at=@At("HEAD"), cancellable=true)
    private void highway$materialCheck(Material material, boolean exclusive, CallbackInfoReturnable<Boolean> ci) {
        var value = ((ItemStack)(Object)this).get(net.minecraft.core.component.MiteDataComponents.MATERIAL);
        if (value != null) ci.setReturnValue(value == material);
    }

    @Inject(method="getMaxItemUseDuration", at=@At("HEAD"), cancellable=true)
    private void highway$duration(CallbackInfoReturnable<Integer> ci) {
        var stack = (ItemStack)(Object)this;
        var use = stack.get(CONSUMABLE);
        if (use == null && stack.has(BLOCKS_ATTACKS)) { ci.setReturnValue(72000); return; }
        if (use != null && use.equals(nativeValues(stack).get(CONSUMABLE))) return;
        if (use != null) ci.setReturnValue(use.consumeTicks());
        else if (nativeValues(stack).has(CONSUMABLE)) ci.setReturnValue(0);
    }

    @Inject(method="getItemInUseAction", at=@At("HEAD"), cancellable=true)
    private void highway$action(EntityPlayer player, CallbackInfoReturnable<EnumItemInUseAction> ci) {
        var stack = (ItemStack)(Object)this;
        var use = stack.get(CONSUMABLE);
        if (use != null && use.equals(nativeValues(stack).get(CONSUMABLE))) return;
        if (use == null && stack.has(BLOCKS_ATTACKS)) { ci.setReturnValue(EnumItemInUseAction.BLOCK); return; }
        if (use != null) ci.setReturnValue(switch (use.animation()) {
            case DRINK -> EnumItemInUseAction.DRINK;
            case BLOCK -> EnumItemInUseAction.BLOCK;
            case BOW -> EnumItemInUseAction.BOW;
            default -> EnumItemInUseAction.EAT;
        });
        else if (nativeValues(stack).has(CONSUMABLE)) ci.setReturnValue(null);
    }

    @Inject(method="isIngestable", at=@At("HEAD"), cancellable=true)
    private void highway$ingest(CallbackInfoReturnable<Boolean> ci) {
        var stack = (ItemStack)(Object)this;
        var base = nativeValues(stack).get(CONSUMABLE);
        if (base != null && base.equals(stack.get(CONSUMABLE))) return;
        if (base != null) ci.setReturnValue(stack.has(CONSUMABLE));
        else if (stack.has(CONSUMABLE)) ci.setReturnValue(true);
    }

    @Inject(method="isAlwaysEdible", at=@At("HEAD"), cancellable=true)
    private void highway$always(CallbackInfoReturnable<Boolean> ci) {
        var stack = (ItemStack)(Object)this;
        var food = stack.get(FOOD);
        if (food != null) ci.setReturnValue(food.canAlwaysEat());
        else if (stack.has(CONSUMABLE)) ci.setReturnValue(true);
    }
}
