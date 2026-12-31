package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import net.minecraft.*;
import net.minecraft.world.attribute.BedRule;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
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
        if (rule == null) return provider.canRespawnHere();
        return !rule.destroyOnUse() && (rule.canSleep() != BedRule.Rule.NEVER || rule.canSetSpawn() != BedRule.Rule.NEVER);
    }
}

@Mixin(ServerPlayer.class)
abstract class EnvironmentSleep {
    @Redirect(method="tryToSleepInBedAt", at=@At(value="INVOKE", target="Lnet/minecraft/WorldProvider;isSurfaceWorld()Z"))
    private boolean highway$sleep(WorldProvider provider, int x, int y, int z) {
        var player = (ServerPlayer)(Object)this;
        var world = player.worldObj;
        var rule = ((TimelineReload.Access)world).highway$timelines().overrideAt(BED_RULE,x,y,z,null);
        if (rule == null) return provider.isSurfaceWorld();
        if (!rule.destroyOnUse() && rule.canSleep(world)) return true;
        if (!rule.destroyOnUse()) {
            if (rule.canSetSpawn(world)) player.setSpawnChunk(new ChunkCoordinates(x, y, z), false);
            highway$sendBedError(player, rule);
        }
        return false;
    }

    @Unique
    private static void highway$sendBedError(ServerPlayer player, BedRule rule) {
        if (rule.errorMessage().isEmpty()) return;
        JsonElement element = rule.errorMessage().get().convert(JsonOps.INSTANCE).getValue();
        if (element instanceof JsonObject obj) {
            if (obj.get("translate") instanceof JsonPrimitive p && p.isString()) {
                String key = p.getAsString();
                if ("block.minecraft.bed.no_sleep".equals(key)) key = "tile.bed.noSleep";
                player.addChatMessage(key);
            } else if (obj.get("text") instanceof JsonPrimitive p && p.isString()) {
                player.sendChatToPlayer(ChatMessageComponent.createFromText(p.getAsString()));
            }
        } else if (element instanceof JsonPrimitive p && p.isString()) {
            player.sendChatToPlayer(ChatMessageComponent.createFromText(p.getAsString()));
        }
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
        if (melts && golem.getTicksExistedWithOffset() % 100 == 0)
            golem.attackEntityFrom(new Damage(DamageSource.melt, 1f));
        // Bypass only the old temperature-dependent damage interval. Keep wet damage and snow trails.
        return 0f;
    }
}
