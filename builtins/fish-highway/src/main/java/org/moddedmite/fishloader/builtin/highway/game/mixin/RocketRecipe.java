package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.ArrayList;
import net.minecraft.*;
import net.minecraft.world.item.component.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import static net.minecraft.core.component.DataComponents.*;

@Mixin(RecipeFireworks.class)
abstract class RocketRecipe {
    @Shadow private ItemStack field_92102_a;

    // R196 only writes Flight if at least one star is present.
    @Inject(method="matches", at=@At("RETURN"), cancellable=true)
    private void highway$rocket(InventoryCrafting grid, World world, CallbackInfoReturnable<Boolean> ci) {
        if (!ci.getReturnValueZ() || field_92102_a == null || field_92102_a.getItem() != Item.firework) return;
        int flight = 0;
        var explosions = new ArrayList<FireworkExplosion>();
        for (int i = 0; i < grid.getSizeInventory(); i++) {
            var stack = grid.getStackInSlot(i);
            if (stack == null) continue;
            if (stack.getItem() == Item.gunpowder) flight++;
            if (stack.getItem() == Item.fireworkCharge) {
                var star = stack.get(FIREWORK_EXPLOSION);
                if (star == null) {
                    field_92102_a = null;
                    ci.setReturnValue(false);
                    return;
                }
                explosions.add(star);
            }
        }
        field_92102_a.set(FIREWORKS, new Fireworks(flight, explosions));
    }
}
