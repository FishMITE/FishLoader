package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.*;
import net.minecraft.World;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.*;

/** Clocks follow this dimension's time unless the host supplies a separate clock instance. */
public final class DimensionClockManager implements ClockManager {
    private final ClockInstance fallback;
    private final Map<Identifier, ClockInstance> overrides = new HashMap<>();
    private Identifier defaultClock;

    public DimensionClockManager(World level) {
        fallback = new ClockInstance() {
            public long totalTicks() { return level.getTotalWorldTime(); }
            public float partialTick() { return 0; }
            public float rate() { return 1f; }
            public boolean isPaused() { return false; }
        };
    }

    public void setDefaultClock(Identifier key) {
        this.defaultClock = Objects.requireNonNull(key);
    }

    public void bind(Identifier key, ClockInstance instance) {
        overrides.put(key, Objects.requireNonNull(instance));
    }

    public void replace(Map<Identifier, ClockInstance> clocks) {
        overrides.clear();
        overrides.putAll(clocks);
        defaultClock = null;
    }

    public ClockInstance getInstance(Holder<WorldClock> definition) {
        return getInstance(definition.unwrapKey().orElseThrow().identifier());
    }

    public ClockInstance getInstance(Identifier id) {
        var override = overrides.get(id);
        if (override != null) return override;
        if (defaultClock != null) {
            var def = overrides.get(defaultClock);
            if (def != null) return def;
        }
        return fallback;
    }
}
