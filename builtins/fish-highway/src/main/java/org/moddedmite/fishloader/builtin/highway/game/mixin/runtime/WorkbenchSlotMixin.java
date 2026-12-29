package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import net.minecraft.world.item.crafting.MiteRules;
import org.moddedmite.fishloader.builtin.highway.game.crafting.RuleScopes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SlotCrafting.class)
public abstract class WorkbenchSlotMixin {
    @Inject(method = "canPlayerCraftItem", at = @At("RETURN"), cancellable = true)
    private void highway$requireTools(EntityPlayer player, CallbackInfoReturnable<Boolean> result) {
        var slot=(SlotCrafting)(Object)this;
        if (!result.getReturnValueZ() || !(slot.getContainer() instanceof MITEContainerCrafting menu)) return;
        var raw=slot.crafting_result;
        if (raw==null) { result.setReturnValue(false); return; }
        var output=slot.getStack();
        boolean skilled=!player.worldObj.areSkillsEnabled() || player.hasSkillsForCraftingResult(raw)
                || output.getItem().hasQuality() && !(raw.recipe instanceof RecipesArmorDyes);
        var context=new MiteRules.Craft(player,menu,raw,output);
        result.setReturnValue(context.skills(skilled) && WorkbenchRules.allows(menu,menu.getRecipe()));
    }

    // Evaluate only the native skill branch above. Web, damage and coin checks remain native.
    @Redirect(method="canPlayerCraftItem",at=@At(value="INVOKE",target="Lnet/minecraft/World;areSkillsEnabled()Z"))
    private boolean highway$deferSkills(World world) {
        return !(((Slot)(Object)this).getContainer() instanceof MITEContainerCrafting) && world.areSkillsEnabled();
    }

    @Redirect(method={"tryIncrementCraftingResultIndex","getMaxCraftingResultIndex","getNumCraftingResults"},
            at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;getMaxCraftingQuality(FLnet/minecraft/Item;[I)Lnet/minecraft/EnumQuality;"))
    private EnumQuality highway$quality(EntityPlayer player,float difficulty,Item item,int[] skills) {
        var slot=(SlotCrafting)(Object)this;
        var raw=slot.crafting_result;
        if (raw==null || raw.item_stack==null || raw.isRepair()) return player.getMaxCraftingQuality(difficulty,item,skills);
        var context=new MiteRules.Craft(player,slot.getContainer(),raw,raw.item_stack);
        return ScopedValue.where(RuleScopes.QUALITY,context).call(() -> player.getMaxCraftingQuality(difficulty,item,skills));
    }

    @Redirect(method="updatePlayerCrafting",at=@At(value="INVOKE",target="Lnet/minecraft/CraftingResult;getQualityAdjustedDifficulty(Lnet/minecraft/EnumQuality;)F"))
    private float highway$difficulty(CraftingResult raw,EnumQuality quality,EntityPlayer player) {
        var slot=(SlotCrafting)(Object)this;
        return new MiteRules.Craft(player,slot.getContainer(),raw,slot.getStack()).difficulty(quality);
    }

    @Redirect(method="updatePlayerCrafting",at=@At(value="INVOKE",target="Lnet/minecraft/EntityPlayer;getCraftingExperienceCost(F)I"))
    private int highway$experience(EntityPlayer player,float difficulty) {
        var slot=(SlotCrafting)(Object)this;
        return new MiteRules.Craft(player,slot.getContainer(),slot.crafting_result,slot.getStack()).experience(difficulty);
    }

}
