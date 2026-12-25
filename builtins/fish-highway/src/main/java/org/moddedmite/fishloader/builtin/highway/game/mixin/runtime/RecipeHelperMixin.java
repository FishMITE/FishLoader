package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import net.minecraft.RecipeHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(RecipeHelper.class)
public class RecipeHelperMixin {
    // Report the final slot in missing crafting difficulty warnings.
    @ModifyConstant(method = "addRecipe", constant = @Constant(intValue = 256), allow = 1)
    private static int highway$omitConstructorBias(int value) {
        return 0;
    }
}
