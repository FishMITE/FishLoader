package org.moddedmite.fishloader.builtin.highway.game.mixin;

import net.minecraft.*;
import net.minecraft.world.attribute.BedRule;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import static net.minecraft.world.attribute.EnvironmentAttributes.*;

@Mixin(EntityLiving.class)
abstract class EnvironmentSunlight {
    @Redirect(method="getChanceOfCatchingFireFromSunlightThisTick", at=@At(value="INVOKE", target="Lnet/minecraft/World;isDaytime()Z"))
    private boolean highway$burn(World world) {
        var mob = (EntityLiving)(Object)this;
        return ((TimelineReload.Access)world).highway$timelines().overrideAt(MONSTERS_BURN,
                mob.getBlockPosX(), mob.getBlockPosY(), mob.getBlockPosZ(), world.isDaytime());
    }
}

@Mixin(BlockBed.class)
abstract class EnvironmentBed {
    @Redirect(method="onBlockActivated", at=@At(value="INVOKE", target="Lnet/minecraft/WorldProvider;canRespawnHere()Z"))
    private boolean highway$bed(WorldProvider provider, World world, int x, int y, int z, EntityPlayer player,
                               EnumFace face, float hitX, float hitY, float hitZ) {
        var rule = ((TimelineReload.Access)world).highway$timelines().overrideAt(BED_RULE,x,y,z,null);
        return rule == null ? provider.canRespawnHere() : !rule.destroyOnUse();
    }
}

@Mixin(ServerPlayer.class)
abstract class EnvironmentSleep {
    @Redirect(method="tryToSleepInBedAt", at=@At(value="INVOKE", target="Lnet/minecraft/WorldProvider;isSurfaceWorld()Z"))
    private boolean highway$sleep(WorldProvider provider, int x, int y, int z) {
        var world = ((ServerPlayer)(Object)this).worldObj;
        var rule = ((TimelineReload.Access)world).highway$timelines().overrideAt(BED_RULE,x,y,z,null);
        // R196 allows getting into bed during the day. Keep that for the native default.
        if (rule == null || world.isOverworld() && rule == BedRule.CAN_SLEEP_WHEN_DARK) return provider.isSurfaceWorld();
        return !rule.destroyOnUse() && rule.canSleep(world);
    }
}

@Mixin(EntityPlayer.class)
abstract class EnvironmentSpawn {
    @Redirect(method="getIntoBed", at=@At(value="INVOKE", target="Lnet/minecraft/EntityPlayer;setSpawnChunk(Lnet/minecraft/ChunkCoordinates;Z)V"))
    private void highway$spawn(EntityPlayer player, ChunkCoordinates pos, boolean forced) {
        var world = player.worldObj;
        if (!world.isRemote) {
            var rule = ((TimelineReload.Access)world).highway$timelines().overrideAt(BED_RULE,pos.posX,pos.posY,pos.posZ,null);
            if (rule != null && !rule.canSetSpawn(world)) return;
        }
        player.setSpawnChunk(pos,forced);
    }
}

@Mixin(BlockFire.class)
abstract class EnvironmentFire {
    @Redirect(method="updateTick", at=@At(value="INVOKE", target="Lnet/minecraft/World;isBlockHighHumidity(III)Z"))
    private boolean highway$burnout(World world, int x, int y, int z) {
        return ((TimelineReload.Access)world).highway$timelines().overrideAt(INCREASED_FIRE_BURNOUT,
                x,y,z,world.isBlockHighHumidity(x,y,z));
    }
}

@Mixin(EntitySnowman.class)
abstract class EnvironmentSnow {
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="onLivingUpdate",
            at=@At(value="INVOKE", target="Lnet/minecraft/BiomeGenBase;getFloatTemperature()F", ordinal=0))
    private float highway$melt(float temperature) {
        var golem = (EntitySnowman)(Object)this;
        Boolean melts = ((TimelineReload.Access)golem.worldObj).highway$timelines().overrideAt(SNOW_GOLEM_MELTS,
                golem.getBlockPosX(), golem.getBlockPosY(), golem.getBlockPosZ(), null);
        if (melts == null) return temperature;
        if (melts) golem.attackEntityFrom(new Damage(DamageSource.melt, 1f));
        // Bypass only the old temperature-dependent damage interval. Keep wet damage and snow trails.
        return 0f;
    }
}
