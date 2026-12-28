package net.minecraft.world.entity.ai.sensing;

import com.google.common.collect.ImmutableSet;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityPlayer;
import net.minecraft.WorldServer;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;

public class PlayerSensor extends Sensor<EntityLivingBase> {
    @Override
    public Set<MemoryModuleType<?>> requires() {
        return ImmutableSet.of(
            MemoryModuleType.NEAREST_PLAYERS,
            MemoryModuleType.NEAREST_VISIBLE_PLAYER,
            MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER,
            MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYERS
        );
    }

    @Override
    protected void doTick(WorldServer level, EntityLivingBase body) {
        double range = getFollowDistance(body);
        List<EntityPlayer> players = ((List<?>) level.playerEntities).stream()
            .map(EntityPlayer.class::cast)
            .filter(EntityPlayer::isEntityAlive)
            .filter(player -> body.getDistanceSqToEntity(player) < range * range)
            .sorted(Comparator.comparingDouble(body::getDistanceSqToEntity))
            .collect(Collectors.toList());
        Brain<?> brain = Brain.of(body);
        brain.setMemory(MemoryModuleType.NEAREST_PLAYERS, players);
        List<EntityPlayer> visiblePlayers = players.stream().filter(livingEntity -> isEntityTargetable(level, body, livingEntity)).collect(Collectors.toList());
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_PLAYER, visiblePlayers.isEmpty() ? null : visiblePlayers.get(0));
        List<EntityPlayer> visibleAttackablePlayers = visiblePlayers.stream().filter(livingEntity -> isEntityAttackableIgnoringLineOfSight(level, body, livingEntity)).toList();
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYERS, visibleAttackablePlayers);
        brain.setMemory(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER, visibleAttackablePlayers.isEmpty() ? null : visibleAttackablePlayers.get(0));
    }

    protected double getFollowDistance(EntityLivingBase body) {
        return body.getEntityAttributeValue(Attributes.FOLLOW_RANGE.value());
    }
}
