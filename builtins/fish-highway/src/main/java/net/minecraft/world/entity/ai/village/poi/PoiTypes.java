package net.minecraft.world.entity.ai.village.poi;

import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.state.BlockState;
import static net.minecraft.core.registries.BuiltInRegistries.POINT_OF_INTEREST_TYPE;

public final class PoiTypes {
    private static Map<BlockState, Holder<PoiType>> index = Map.of();

    private PoiTypes() {}

    public static void bootstrap() {
        var next = new HashMap<BlockState, Holder<PoiType>>();
        for (var key : POINT_OF_INTEREST_TYPE.keySet()) {
            var holder = POINT_OF_INTEREST_TYPE.getHolder(key).orElseThrow();
            for (var state : holder.value().matchingStates()) {
                var previous = next.putIfAbsent(state, holder);
                if (previous != null) throw new IllegalStateException("POI state " + state + " used by "
                        + previous.unwrapKey().orElseThrow() + " and " + key);
            }
        }
        index = Map.copyOf(next);
    }

    public static boolean isEmpty() { return index.isEmpty(); }
    public static boolean hasPoi(BlockState state) { return index.containsKey(state); }
    public static Optional<Holder<PoiType>> forState(BlockState state) { return Optional.ofNullable(index.get(state)); }
}
