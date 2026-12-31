package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(ItemBucket.class)
abstract class EnvironmentBucket {
    @Redirect(method="tryPlaceContainedLiquid", at=@At(value="FIELD", target="Lnet/minecraft/WorldProvider;isHellWorld:Z"))
    private boolean highway$evaporates(WorldProvider provider, World world, EntityPlayer player, int x, int y, int z, boolean check) {
        return ((TimelineReload.Access)world).highway$timelines()
                .overrideAt(EnvironmentAttributes.WATER_EVAPORATES, x,y,z, provider.isHellWorld);
    }
}

@Mixin(BlockFlowing.class)
abstract class EnvironmentLava {
    @Redirect(method="updateTick", at=@At(value="FIELD", target="Lnet/minecraft/WorldProvider;isHellWorld:Z"))
    private boolean highway$flow(WorldProvider provider, World world, int x, int y, int z, java.util.Random random) {
        var env = ((ILevelExtension)world).environmentAttributes();
        var key = EnvironmentAttributes.FAST_LAVA;
        return env.hasLayer(key) ? env.getDimensionValue(key) : provider.isHellWorld;
    }
}
