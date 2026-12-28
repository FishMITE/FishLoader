package net.minecraft.world.entity.ai.village.poi;

import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import net.minecraft.world.level.block.state.BlockState;

public record PoiType(Set<BlockState> matchingStates, int maxTickets, int validRange) {
    public static final Predicate<Holder<PoiType>> NONE = type -> false;

    public PoiType {
        matchingStates = Set.copyOf(matchingStates);
        if (matchingStates.isEmpty() || matchingStates.stream().anyMatch(BlockState::isAir)
                || maxTickets < 0 || validRange < 0) throw new IllegalArgumentException("Invalid POI type");
    }

    public boolean is(BlockState state) { return matchingStates.contains(state); }
}
