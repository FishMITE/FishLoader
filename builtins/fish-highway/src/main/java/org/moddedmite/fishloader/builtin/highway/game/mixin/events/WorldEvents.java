package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import com.llamalad7.mixinextras.injector.wrapoperation.*;
import net.minecraft.*;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.BrainAccess;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.tick.*;
import org.moddedmite.fishloader.builtin.highway.game.events.DropCapture;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(World.class)
public abstract class WorldEvents implements PoiManager.Access {
    @Unique private PoiManager highway$sites;

    public PoiManager highway$sites(boolean create) {
        if (create && highway$sites == null) highway$sites = new PoiManager((World)(Object)this);
        return highway$sites;
    }

    @Inject(method="spawnEntityInWorld", at=@At("HEAD"), cancellable=true)
    private void fish$join(Entity entity, CallbackInfoReturnable<Boolean> ci) {
        World world = (World)(Object)this;
        if (DropCapture.capture(world, entity)) {
            ci.setReturnValue(true);
            return;
        }
        // A player is already attached to a connection. Reject travel at the transfer boundary.
        if (EVENT_BUS.post(new EntityJoinLevelEvent(entity, world)).isCanceled() && !(entity instanceof EntityPlayer))
            ci.setReturnValue(false);
    }

    @Inject(method="onEntityRemoved", at=@At("RETURN"))
    private void fish$leave(Entity entity, CallbackInfo ci) {
        if (entity instanceof EntityLiving mob && (Object)this instanceof WorldServer world) {
            var runtime = ((BrainAccess) mob).highway$peekBrainRuntime();
            if (runtime != null) runtime.detach(world, mob);
            PoiManager.leave(world, mob);
        }
        if (entity instanceof org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks.Equipped equipped)
            equipped.highway$clearLocationEffects();
        EVENT_BUS.post(new EntityLeaveLevelEvent(entity, (World)(Object)this));
    }

    @WrapOperation(method="updateEntityWithOptionalForce", at={
        @At(value="INVOKE", target="Lnet/minecraft/Entity;onUpdate()V"),
        @At(value="INVOKE", target="Lnet/minecraft/Entity;updateRidden()V")})
    private void fish$update(Entity entity, Operation<Void> update) {
        if (EVENT_BUS.post(new EntityTickEvent.Pre(entity)).isCanceled()) return;
        if (entity instanceof EntityPlayer player) EVENT_BUS.post(new PlayerTickEvent.Pre(player));
        update.call(entity);
        if (entity instanceof EntityPlayer player) EVENT_BUS.post(new PlayerTickEvent.Post(player));
        EVENT_BUS.post(new EntityTickEvent.Post(entity));
    }
}
