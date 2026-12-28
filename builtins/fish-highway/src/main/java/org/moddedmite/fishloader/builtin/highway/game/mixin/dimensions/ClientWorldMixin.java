package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionLogin;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(WorldClient.class)
public abstract class ClientWorldMixin {
    @Redirect(method="<init>",at=@At(value="INVOKE",
            target="Lnet/minecraft/WorldProvider;getProviderForDimension(I)Lnet/minecraft/WorldProvider;"))
    private static WorldProvider dimensions$provider(int id, NetClientHandler handler, WorldSettings settings,
            int dimension, int difficulty, Profiler profiler, ILogAgent log, long creation, long time) {
        if (id>=-2 && id<=1) return WorldProvider.getProviderForDimension(id);
        return ((DimensionLogin.Access)(Object)handler).dimensions$table().provider(id);
    }
}
