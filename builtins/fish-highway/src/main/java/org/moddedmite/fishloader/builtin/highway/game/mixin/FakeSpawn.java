package org.moddedmite.fishloader.builtin.highway.game.mixin;

import java.util.*;
import net.minecraft.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.world.chunk.ForcedChunkManager;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

@Mixin(value=net.minecraft.ServerPlayer.class, priority=1100)
public abstract class FakeSpawn {
    @Redirect(method="<init>", at=@At(value="INVOKE", target="Lnet/minecraft/World;getTopSolidOrLiquidBlockMITE(IIZ)I"))
    private int fish$height(World world, int x, int z, boolean flag) {
        return (Object)this instanceof FakePlayer ? 64 : world.getTopSolidOrLiquidBlockMITE(x,z,flag);
    }
    @Redirect(method="<init>", at=@At(value="INVOKE", target="Lnet/minecraft/World;getCollidingBoundingBoxes(Lnet/minecraft/Entity;Lnet/minecraft/AxisAlignedBB;)Ljava/util/List;"))
    private List<?> fish$collision(World world, Entity entity, AxisAlignedBB box) {
        return entity instanceof FakePlayer ? List.of() : world.getCollidingBoundingBoxes(entity,box);
    }
}
