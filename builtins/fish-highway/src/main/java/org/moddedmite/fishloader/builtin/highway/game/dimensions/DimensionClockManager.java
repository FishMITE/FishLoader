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
    private Identifier defaultClock;
    private volatile boolean paused;

    public DimensionClockManager(WorldServer level) {
        fallback = new ClockInstance() {
            public long totalTicks() { return level.getTotalWorldTime(); }
            public float partialTick() { return 0; }
            public float rate() { return paused ? 0f : 1f; }
            public boolean isPaused() { return paused; }
        };
    }

    public void setDefaultClock(Identifier key) {
        this.defaultClock = Objects.requireNonNull(key);
    }

    public Optional<Identifier> defaultClock() {
        return Optional.ofNullable(defaultClock);
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    public void bind(Identifier key, ClockInstance instance) {
        overrides.put(key, Objects.requireNonNull(instance));
    }

    public ClockInstance getInstance(Holder<WorldClock> definition) {
        var id = definition.unwrapKey().orElseThrow().identifier();
        var override = overrides.get(id);
        if (override != null) return override;
        if (defaultClock != null) {
            var def = overrides.get(defaultClock);
            if (def != null) return def;
        }
        return fallback;
    }
}
