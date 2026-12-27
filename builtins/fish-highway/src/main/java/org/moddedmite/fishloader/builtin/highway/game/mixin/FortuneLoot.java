package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

import net.neoforged.neoforge.event.enchanting.EnchantedBlockLootEvent;

@Mixin(BlockBreakInfo.class)
public abstract class FortuneLoot {
    @Unique private boolean fish$reading;

    @Inject(method="getHarvesterFortune",at=@At("RETURN"),cancellable=true)
    private void fish$fortune(CallbackInfoReturnable<Integer> ci) {
        var info = (BlockBreakInfo)(Object)this;
        if (fish$reading || info.world == null || info.world.isRemote || info.getHarvester() == null) return;
        fish$reading = true;
        try {
            var tool = ItemStack.copyItemStack(info.getHarvesterItemStack());
            var event = EVENT_BUS.post(new EnchantedBlockLootEvent(info,tool,ci.getReturnValueI()));
            ci.setReturnValue(Math.max(0,Math.min(32767,event.getEnchantmentLevel())));
        } finally { fish$reading = false; }
    }
}
