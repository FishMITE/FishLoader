package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.network.CraftingSession;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.neoforged.neoforge.common.crafting.IRecipeContainer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(MITEContainerCrafting.class)
abstract class RecipeContainerMixin implements IRecipeContainer, CraftingSession.Access {
    @org.spongepowered.asm.mixin.Unique private final CraftingSession highway$job = new CraftingSession();
    public CraftingSession highway$crafting() { return highway$job; }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="onUpdate",at=@At(value="FIELD",
            target="Lnet/minecraft/EntityClientPlayerMP;crafting_proceed:Z",ordinal=1))
    private boolean highway$clientProgress(boolean active) {
        CraftingSession.Client.tick((MITEContainerCrafting)(Object)this);
        return false;
    }

    @Inject(method="onUpdate",at=@At("RETURN"))
    private void highway$serverProgress(CallbackInfo ci) {
        highway$job.tick((MITEContainerCrafting)(Object)this);
    }

    @Inject(method="onContainerClosed",at=@At("HEAD"))
    private void highway$reset(CallbackInfo ci) { highway$job.reset(); }

    @Shadow public InventoryCrafting craft_matrix;
    @Shadow public IInventory craft_result;

    public InventoryCrafting getCraftMatrix() { return craft_matrix; }
    public IInventory getCraftResult() { return craft_result; }
}
