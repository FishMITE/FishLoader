package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.util.HashMap;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.modifier.BiomeRules;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpawnerAnimals.class)
public abstract class SpawningMixin {
    @Shadow private HashMap<ChunkCoordIntPair,Boolean> eligibleChunksForSpawning;

    // R196 otherwise generates a second, much larger watch square on a spawning tick.
    @Inject(method="setEligibleChunksForSpawning",at=@At("RETURN"))
    private void dimensions$resident(WorldServer world, boolean hostile, CallbackInfo ci) {
        if (world.provider instanceof Dimensions.Provider)
            eligibleChunksForSpawning.keySet().removeIf(p -> !world.canUpdateLightByType(p.chunkXPos<<4,p.chunkZPos<<4));
    }

    @WrapOperation(method = {"trySpawningHostileMobs", "trySpawningPeacefulMobs"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/EntityLiving;getCanSpawnHere(Z)Z"))
    private boolean highway$spawnBudget(EntityLiving mob, boolean flag, Operation<Boolean> original) {
        return original.call(mob, flag) && BiomeRules.allowsSpawn(mob);
    }
}
