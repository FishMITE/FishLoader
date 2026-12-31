package net.minecraft.world.entity.ai.behavior;

import java.util.function.Predicate;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;

public class ValidateNearbyPoi {
    private static final int MAX_DISTANCE = 16;

    public static BehaviorControl<Mob> create(Predicate<Holder<PoiType>> poiType, MemoryModuleType<GlobalPos> memoryType) {
        return BehaviorBuilder.create(i -> i.group(i.present(memoryType)).apply(i, memory -> (level, body, timestamp) -> {
            GlobalPos target = i.get(memory);
            var pos = target.pos();
            if (!target.dimension().equals(GlobalPos.dimensionOf(level))
                    || !pos.closerToCenterThan(body.position(), MAX_DISTANCE)
                    || level.getChunkProvider().getChunkIfItExists(pos.getX() >> 4, pos.getZ() >> 4) == null) return false;
            if (!PoiManager.of(level).exists(pos, poiType)) memory.erase();
            return true;
        }));
    }
}
