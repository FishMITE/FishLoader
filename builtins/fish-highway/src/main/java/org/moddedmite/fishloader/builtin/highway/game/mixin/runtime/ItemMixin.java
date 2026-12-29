package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.MiteDataMaps;
import org.moddedmite.fishloader.builtin.highway.game.crafting.NativeRecipes;
import org.spongepowered.asm.mixin.Shadow;
import org.moddedmite.fishloader.builtin.highway.game.registry.LegacyObjectSlots;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Item.class)
public abstract class ItemMixin implements NativeRecipes.Access {
    @Shadow private boolean is_crafting_product;
    @Shadow private float crafting_difficulty_as_component;
    @Shadow private java.util.List<Object> crafting_products_this_is_component_of;

    public boolean highway$product() { return is_crafting_product; }
    public float highway$difficulty() { return crafting_difficulty_as_component; }
    public java.util.List<Object> highway$products() { return crafting_products_this_is_component_of; }
    public void highway$restore(boolean product, float difficulty) {
        is_crafting_product = product;
        crafting_difficulty_as_component = difficulty;
    }

    @ModifyReturnValue(method = "getNutrition", at = @At("RETURN"))
    private int highway$nutrition(int original) {
        var food = MiteDataMaps.item(((Item)(Object)this).itemID, MiteDataMaps.NUTRITION);
        return food == null ? original : food.nutrition();
    }

    // Replace the base value before the player's sugar penalty, including tooltip checks.
    @ModifyExpressionValue(method = {"getSatiation", "addInformation"},
            at = @At(value = "FIELD", target = "Lnet/minecraft/Item;satiation:I"))
    private int highway$satiation(int original) {
        var food = MiteDataMaps.item(((Item)(Object)this).itemID, MiteDataMaps.NUTRITION);
        return food == null ? original : food.satiation().orElse(original);
    }

    @ModifyExpressionValue(method = "canBeCompostedByWorms",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/Item;getCompostingValue()F"))
    private float highway$wormFood(float original) {
        return MiteDataMaps.compostingValue((Item)(Object)this, original);
    }

    @ModifyVariable(method = {
            "<init>(ILjava/lang/String;)V",
            "<init>(ILjava/lang/String;I)V",
            "<init>(ILnet/minecraft/Material;Ljava/lang/String;)V",
            "<init>(I[Lnet/minecraft/Material;Ljava/lang/String;)V"},
            at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private static int highway$allocateLegacyItemSlot(int requested) {
        return LegacyObjectSlots.item(requested);
    }

    @org.spongepowered.asm.mixin.injection.Redirect(method="addInformation",at=@At(value="INVOKE",
            target="Lnet/minecraft/Item;getNutrition()I"))
    private int highway$foodInfo(Item item,net.minecraft.ItemStack stack,net.minecraft.EntityPlayer player,
            java.util.List lines,boolean advanced,net.minecraft.Slot slot) {
        return MiteRules.food(stack,player).nutrition();
    }
    @org.spongepowered.asm.mixin.injection.Redirect(method="addInformation",at=@At(value="INVOKE",
            target="Lnet/minecraft/Item;getSatiation(Lnet/minecraft/EntityPlayer;)I"))
    private int highway$fullnessInfo(Item item,net.minecraft.EntityPlayer consumer,net.minecraft.ItemStack stack,
            net.minecraft.EntityPlayer player,java.util.List lines,boolean advanced,net.minecraft.Slot slot) {
        return MiteRules.food(stack,consumer).satiation();
    }

    @ModifyReturnValue(method="getStrVsBlock", at=@At("RETURN"))
    private float highway$stackSpeed(float original, net.minecraft.Block block, int metadata) {
        if ((Object)this instanceof net.minecraft.ItemTool) return original;
        var context = RuleScopes.tool(this, block);
        if (context == null || !context.tool().has(net.minecraft.core.component.DataComponents.TOOL)) return original;
        return context.effective(false) ? context.speed(original, true) : original;
    }

    @ModifyReturnValue(method="onBlockDestroyed", at=@At("RETURN"))
    private boolean highway$stackWear(boolean original, net.minecraft.BlockBreakInfo info) {
        if (original || info.world == null || info.world.isRemote || (Object)this instanceof net.minecraft.ItemTool) return original;
        var stack = info.getHarvesterItemStack();
        if (stack == null || stack.getItem() != (Object)this) return false;
        var tool = stack.get(net.minecraft.core.component.DataComponents.TOOL);
        var entity = info.getHarvester();
        if (tool == null || entity == null || !tool.matches(info.block) || info.getBlockHardness() <= 0
                || entity instanceof net.minecraft.EntityPlayer p && p.capabilities.isCreativeMode) return false;
        int wear = MiteRules.harvestWear(stack, info);
        if (wear > 0) stack.tryDamageItem(net.minecraft.DamageSource.generic,wear,entity);
        return true;
    }
}
