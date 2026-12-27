package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.*;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(Explosion.class)
public abstract class ExplosionEvents {
    @Shadow private World worldObj;

    @ModifyExpressionValue(method="doExplosionA", at=@At(value="INVOKE",
            target="Lnet/minecraft/World;getEntitiesWithinAABBExcludingEntity(Lnet/minecraft/Entity;Lnet/minecraft/AxisAlignedBB;)Ljava/util/List;"))
    private java.util.List<Entity> fish$targets(java.util.List<Entity> entities) {
        var targets = new java.util.ArrayList<>(entities);
        EVENT_BUS.post(new ExplosionEvent.Detonate(worldObj,(Explosion)(Object)this,targets));
        return targets;
    }
}
