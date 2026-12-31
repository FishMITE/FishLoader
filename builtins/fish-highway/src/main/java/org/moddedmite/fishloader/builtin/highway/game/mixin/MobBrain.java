package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.EntityLiving;
import net.minecraft.NBTTagCompound;
import net.minecraft.WorldServer;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.*;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityLiving.class)
abstract class MobBrain implements BrainAccess {
    @Unique private BrainRuntime fish$runtime;

    public BrainRuntime highway$peekBrainRuntime() { return fish$runtime; }

    public BrainRuntime highway$brainRuntime() {
        if (!((Object)this instanceof Brain.Owner<?>)) throw new IllegalStateException("Entity has no Brain.Owner");
        if (fish$runtime == null) fish$runtime = new BrainRuntime();
        return fish$runtime;
    }

    public java.util.Optional<Brain<?>> getBrainIfPresent() {
        return java.util.Optional.ofNullable(fish$runtime == null ? null : fish$runtime.peek());
    }

    public Brain<?> getBrain() {
        return highway$brainRuntime().getOrCreate((EntityLiving)(Object)this);
    }

    @Inject(method = "updateAITasks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityLiving;updateAITick()V", shift = At.Shift.AFTER))
    private void fish$tickBrain(CallbackInfo ci) {
        var mob = (EntityLiving)(Object)this;
        if (mob instanceof Brain.Owner<?> && mob.worldObj instanceof WorldServer level)
            highway$brainRuntime().tick(level, mob);
    }

    @Inject(method = "updateAITasks", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/EntityMoveHelper;onUpdateMoveHelper()V"))
    private void fish$tickNavigation(CallbackInfo ci) {
        if ((Object)this instanceof PathNavigation.Owner owner && ((EntityLiving)(Object)this).worldObj instanceof WorldServer)
            owner.getNavigation().tick();
    }

    @Inject(method = "writeEntityToNBT", at = @At("RETURN"))
    private void fish$saveBrain(NBTTagCompound tag, CallbackInfo ci) {
        if (fish$runtime != null) fish$runtime.save(tag);
    }

    @Inject(method = "readEntityFromNBT", at = @At("RETURN"))
    private void fish$loadBrain(NBTTagCompound tag, CallbackInfo ci) {
        if ((Object)this instanceof Brain.Owner<?>)
            highway$brainRuntime().restore((EntityLiving)(Object)this, tag);
    }
}
