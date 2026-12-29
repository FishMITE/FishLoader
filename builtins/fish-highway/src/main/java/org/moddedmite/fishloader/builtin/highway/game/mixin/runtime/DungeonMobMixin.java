package org.moddedmite.fishloader.builtin.highway.game.mixin.runtime;

import java.util.Random;
import net.minecraft.World;
import net.minecraft.WorldGenDungeons;
import org.moddedmite.fishloader.builtin.highway.game.registry.datamaps.DungeonMobs;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WorldGenDungeons.class)
public abstract class DungeonMobMixin {
    @Inject(method="pickMobSpawner", at=@At("HEAD"), cancellable=true)
    private void highway$pick(World world, Random random, int height, CallbackInfoReturnable<String> result) {
        var name = DungeonMobs.pick(random);
        if (name != null) result.setReturnValue(name);
    }
}
