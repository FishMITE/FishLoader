package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.EntityLiving;
import net.minecraft.NBTTagCompound;
import net.minecraft.WorldServer;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.ai.Brain;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLiving.class)
abstract class MobBrain {
    // The villager package supplies its own goals. All other owners keep both legacy selectors.
    @com.llamalad7.mixinextras.injector.v2.WrapWithCondition(method = "updateAITasks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityAITasks;onUpdateTasks()V"))
    private boolean fish$useTasks(net.minecraft.EntityAITasks tasks) {
        return !((Object)this instanceof net.minecraft.world.entity.ai.behavior.VillagerGoalPackages.Owner);
    }

    @Unique private Brain<EntityLiving> fish$brain;

    @SuppressWarnings("unchecked")
    public Brain<?> getBrain() {
        if (fish$brain == null) {
            if (!((Object)this instanceof Brain.Owner<?> owner)) throw new IllegalStateException("Entity has no Brain.Owner");
            fish$brain = (Brain<EntityLiving>) owner.makeBrain(Brain.Packed.EMPTY);
        }
        return fish$brain;
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "updateAITasks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLiving;updateAITick()V", shift = At.Shift.AFTER))
    private void fish$tickBrain(CallbackInfo ci) {
        var mob = (EntityLiving)(Object)this;
        if (!(mob instanceof Brain.Owner<?> owner) || !(mob.worldObj instanceof WorldServer level)) return;
        var brain = (Brain<EntityLiving>) getBrain();
        brain.tick(level, mob);
        ((Brain.Owner<EntityLiving>) owner).updateActivity(brain);
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void fish$saveBrain(NBTTagCompound tag, CallbackInfo ci) {
        if (fish$brain != null) tag.setTag("Brain", Brain.Packed.CODEC.encodeStart(NbtOps.INSTANCE, fish$brain.pack()).getOrThrow());
    }

    @SuppressWarnings("unchecked")
    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void fish$loadBrain(NBTTagCompound tag, CallbackInfo ci) {
        if (!((Object)this instanceof Brain.Owner<?> owner)) return;
        var packed = tag.getTag("Brain") instanceof NBTTagCompound data
                ? Brain.Packed.CODEC.parse(NbtOps.INSTANCE, data)
                    .resultOrPartial(error -> System.getLogger("FishLoader").log(System.Logger.Level.WARNING, error))
                    .orElse(Brain.Packed.EMPTY)
                : Brain.Packed.EMPTY;
        fish$brain = (Brain<EntityLiving>) owner.makeBrain(packed);
    }
}
