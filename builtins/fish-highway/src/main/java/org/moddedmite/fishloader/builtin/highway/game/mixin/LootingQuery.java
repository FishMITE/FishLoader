package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

import net.neoforged.neoforge.event.enchanting.EnchantedEntityLootEvent;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootingContext;

@Mixin(DamageSource.class)
public abstract class LootingQuery {
    @Inject(method="getLootingModifier",at=@At("RETURN"),cancellable=true)
    private void fish$looting(CallbackInfoReturnable<Integer> ci) {
        var context = LootingContext.current();
        if (context == null || context.source() != (Object)this || context.victim().worldObj.isRemote) return;
        var event = new EnchantedEntityLootEvent(context.victim(),context.source(),ci.getReturnValueI());
        LootingContext.run(null,() -> EVENT_BUS.post(event));
        ci.setReturnValue(Math.max(0,Math.min(32767,event.getEnchantmentLevel())));
    }
}
