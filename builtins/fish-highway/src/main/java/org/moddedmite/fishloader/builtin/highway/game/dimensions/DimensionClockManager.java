package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.*;

/** Clocks follow this dimension's time unless the host supplies a separate clock instance. */
public final class DimensionClockManager implements ClockManager {
    private final ClockInstance fallback;
    private final Map<Identifier, ClockInstance> overrides = new HashMap<>();

    public DimensionClockManager(WorldServer level) {
        fallback = new ClockInstance() {
            public long totalTicks() { return level.getTotalWorldTime(); }
            public float partialTick() { return 0; }
            public float rate() { return 1; }
            public boolean isPaused() { return false; }
        };
    }

    public void bind(Identifier key, ClockInstance instance) {
        overrides.put(key, Objects.requireNonNull(instance));
    }

    public ClockInstance getInstance(Holder<WorldClock> definition) {
        return overrides.getOrDefault(definition.unwrapKey().orElseThrow().identifier(), fallback);
    }
}
