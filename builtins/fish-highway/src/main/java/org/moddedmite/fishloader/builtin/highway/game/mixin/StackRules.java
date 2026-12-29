package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import net.minecraft.*;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(ItemStack.class)
abstract class StackRules {
    @Inject(method="hasEnchantment", at=@At("HEAD"), cancellable=true)
    private void highway$has(Enchantment enchantment, boolean only, CallbackInfoReturnable<Boolean> ci) {
        var stack = (ItemStack)(Object)this;
        if (!only) ci.setReturnValue(stack.getEnchantmentLevel(enchantment) > 0);
        else {
            var levels = ((net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)stack).getAllEnchantments();
            ci.setReturnValue(levels.size() == 1 && levels.containsKey(enchantment));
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
            if (active.tool()==(Object)this && active.state().getBlock()==block) return original.call(block,meta);
        }
        var context=RuleScopes.harvest((ItemStack)(Object)this,block,meta,null,null,null);
        return ScopedValue.where(RuleScopes.TOOL,context).call(() -> original.call(block,meta));
    }

    @com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod(method="onItemUseFinish")
    private void highway$use(World level,EntityPlayer player,
            com.llamalad7.mixinextras.injector.wrapoperation.Operation<Void> original) {
        var stack=(ItemStack)(Object)this;
        if (!stack.getItem().isIngestable(stack.getItemSubtype())) { original.call(level,player); return; }
        var meal=new RuleScopes.Meal(stack.copy(),player);
        ScopedValue.where(RuleScopes.MEAL,meal).run(() -> original.call(level,player));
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

}
