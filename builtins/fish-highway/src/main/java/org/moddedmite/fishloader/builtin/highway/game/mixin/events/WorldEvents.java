package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import org.moddedmite.fishloader.builtin.highway.game.events.Placement;
import com.llamalad7.mixinextras.injector.wrapoperation.*;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalDoubleRef;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import net.minecraft.core.SectionPos;
import java.util.EnumSet;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.moddedmite.fishloader.builtin.highway.game.Highway;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import org.moddedmite.fishloader.builtin.highway.game.events.SectionMoves;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.events.JoinAdmission;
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
        if (DropCapture.capture(world, entity) || Placement.captureDrop(world,entity)) {
            ci.setReturnValue(true);
            return;
        }
        if (!world.isRemote && entity.getClass() == EntityItem.class) {
            var stack = (net.neoforged.neoforge.common.extensions.IItemStackExtension)(Object)((EntityItem)entity).getEntityItem();
            if (stack != null && stack.hasCustomEntity()) {
                var replacement = stack.createEntity(world, entity);
                if (replacement != null && replacement != entity) {
                    if (replacement.getClass() == EntityItem.class || replacement.worldObj != world)
                        throw new IllegalArgumentException("Custom dropped entity must be a custom type in the same level");
                    boolean spawned = world.spawnEntityInWorld(replacement);
                    if (spawned) entity.setDead();
                    ci.setReturnValue(spawned);
                    return;
                }
            }
        }
        if (!JoinAdmission.approved(entity, world) && EVENT_BUS.post(new EntityJoinLevelEvent(entity, world)).isCanceled())
            ci.setReturnValue(false);
    }

    @Inject(method="onEntityAdded", at=@At("RETURN"))
    private void highway$added(Entity entity, CallbackInfo ci) {
        ((org.moddedmite.fishloader.builtin.highway.game.events.LevelMembership)entity).highway$membership(true);
    }

    @Inject(method="onEntityRemoved", at=@At("RETURN"))
    private void fish$leave(Entity entity, CallbackInfo ci) {
        if (entity instanceof EntityLivingBase living && (Object)this instanceof WorldServer level) {
            var extension = (net.neoforged.neoforge.common.extensions.ILivingEntityExtension)living;
            for (var effect : java.util.List.copyOf(extension.getActiveEffects())) effect.onMobRemoved(level, living);
        }
        if (entity instanceof EntityLiving mob && (Object)this instanceof WorldServer world) {
            var runtime = ((BrainAccess) mob).highway$peekBrainRuntime();
            if (runtime != null) runtime.detach(world, mob);
            PoiManager.leave(world, mob);
        }
        if (entity instanceof org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks.Equipped equipped)
            equipped.highway$clearLocationEffects();
        ((org.moddedmite.fishloader.builtin.highway.game.events.LevelMembership)entity).highway$membership(false);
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

    // Tick relocation uses removeFromChunk + addEntity instead of transferToChunk(target).
    @Inject(method = "updateEntityWithOptionalForce", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Entity;removeFromChunk()V"))
    private void highway$depart(Entity entity, boolean force, CallbackInfo ci,
                                @Share("from") LocalRef<SectionPos> from) {
        from.set(SectionMoves.current(entity));
    }

    @Inject(method = "updateEntityWithOptionalForce", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/Chunk;addEntity(Lnet/minecraft/Entity;)V", shift = At.Shift.AFTER))
    private void highway$arrive(Entity entity, boolean force, CallbackInfo ci,
                                @Share("from") LocalRef<SectionPos> from) {
        SectionMoves.moved(entity, from.get());
    }

    // Apply the multiplier after both sneaking and armor have affected range, before squaring it.
    @Inject(method = "getClosestVulnerablePlayer", at = @At(value = "CONSTANT", args = "doubleValue=0.0"))
    private void highway$visibility(EntityLiving observer, double radius, boolean sight,
            CallbackInfoReturnable<EntityPlayer> ci, @Local(index = 15) EntityPlayer target,
            @Local(index = 18) LocalDoubleRef range) {
        if (radius <= 0) return;
        var event = EVENT_BUS.post(new LivingEvent.LivingVisibilityEvent(target, observer, range.get() / radius));
        range.set(radius * Math.max(0, event.getVisibilityModifier()));
    }

    @Inject(method = "notifyBlocksOfNeighborChange(IIII)V", at = @At("HEAD"), cancellable = true)
    private void highway$neighbors(int x, int y, int z, int id, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.notifyBlocksOfNeighborChange(x,y,z,id));
            ci.cancel();
        } else highway$notify(x, y, z, -1, ci);
    }

    @Inject(method = "notifyBlocksOfNeighborChange(IIIII)V", at = @At("HEAD"), cancellable = true)
    private void highway$except(int x, int y, int z, int id, int except, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (Placement.restoring(world)) ci.cancel();
        else if (Placement.capturing(world)) {
            Placement.afterCommit(world, () -> world.notifyBlocksOfNeighborChange(x,y,z,id,except));
            ci.cancel();
        } else highway$notify(x, y, z, except, ci);
    }

    @Unique private void highway$notify(int x, int y, int z, int except, CallbackInfo ci) {
        var world = (World)(Object)this;
        if (world.isRemote) return;
        var sides = EnumSet.allOf(EnumFace.class);
        if (EnumFace.isValidOrdinal(except)) sides.remove(EnumFace.get(except));
        if (EVENT_BUS.post(new BlockEvent.NeighborNotifyEvent(world, new BlockPos(x, y, z),
                Highway.getBlockState(world, x, y, z), sides, false)).isCanceled()) ci.cancel();
    }
}
