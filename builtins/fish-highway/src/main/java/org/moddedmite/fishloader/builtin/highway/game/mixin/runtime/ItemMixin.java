package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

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
}
