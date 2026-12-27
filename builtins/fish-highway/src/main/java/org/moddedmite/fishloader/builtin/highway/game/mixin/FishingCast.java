package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import net.minecraft.world.level.gameevent.GameEvent;
import net.neoforged.neoforge.common.extensions.*;
import static net.neoforged.neoforge.common.ItemAbilities.FISHING_ROD_CAST;

@Mixin(ItemFishingRod.class)
public abstract class FishingCast {
    @Inject(method="onItemRightClick",at=@At("HEAD"),cancellable=true)
    private void fish$canCast(EntityPlayer p,float partial,boolean flag,CallbackInfoReturnable<Boolean> ci) {
        if (p.fishEntity == null && (!((Object)p.getHeldItemStack() instanceof IItemStackExtension held)
                || !held.canPerformAction(FISHING_ROD_CAST)))
            ci.setReturnValue(false);
    }

    @Redirect(method="onItemRightClick",at=@At(value="INVOKE",target="Lnet/minecraft/WorldServer;spawnEntityInWorld(Lnet/minecraft/Entity;)Z"))
    private boolean fish$cast(WorldServer world,Entity entity) {
        boolean spawned = world.spawnEntityInWorld(entity);
        if (spawned) GameEvent.CAST.emit(((EntityFishHook)entity).angler);
        else {
            var hook = (EntityFishHook)entity;
            if (hook.angler != null && hook.angler.fishEntity == hook) hook.setDead();
        }
        return spawned;
    }
}
