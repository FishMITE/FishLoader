package org.moddedmite.fishloader.builtin.highway.game.dimensions;

import java.util.*;
import net.minecraft.World;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.clock.*;

/** Clocks follow this dimension's time unless the host supplies a separate clock instance. */
public final class DimensionClockManager implements ClockManager {
    private final World level;
    private final ClockInstance fallback;
    private final Map<Identifier, ClockInstance> overrides = new HashMap<>();
    private Identifier defaultClock;

    public DimensionClockManager(World level) {
        this.level = level;
        fallback = new ClockInstance() {
            public long totalTicks() { return level.getTotalWorldTime(); }
            public float partialTick() { return 0; }
            public float rate() { return 1f; }
            public boolean isPaused() { return false; }
        };
    }

    public static final class ManagedClock implements ClockInstance {
        private long totalTicks;
        private double partial;
        private float rate;
        private boolean paused;
        private long lastHostTick;

        ManagedClock(long totalTicks, double partial, float rate, boolean paused, long hostTick) {
            this.totalTicks = totalTicks;
            this.partial = partial;
            this.rate = rate;
            this.paused = paused;
            this.lastHostTick = hostTick;
        }

        boolean advanceTo(long hostTick) {
            if (hostTick <= lastHostTick) {
                lastHostTick = hostTick;
                return false;
            }
            long elapsed = hostTick - lastHostTick;
            lastHostTick = hostTick;
            if (paused || rate == 0f) return false;
            double total = partial + elapsed * (double) rate;
            long whole = (long) Math.floor(total);
            double nextPartial = total - whole;
            boolean changed = whole != 0 || Double.compare(nextPartial, partial) != 0;
            totalTicks += whole;
            partial = nextPartial;
            return changed;
        }

        long setTotalTicks(long ticks, long hostTick) {
            this.totalTicks = Math.max(0L, ticks);
            this.partial = 0.0;
            this.lastHostTick = hostTick;
            return this.totalTicks;
        }

        long addTicks(long delta, long hostTick) {
            advanceTo(hostTick);
            this.totalTicks = Math.max(0L, this.totalTicks + delta);
            return this.totalTicks;
        }

        void setPaused(boolean paused, long hostTick) {
            advanceTo(hostTick);
            this.paused = paused;
        }

        void setRate(float rate, long hostTick) {
            if (!Float.isFinite(rate) || rate < 0f) throw new IllegalArgumentException("Invalid clock rate: " + rate);
            advanceTo(hostTick);
            this.rate = rate;
        }

        @Override public long totalTicks() { return totalTicks; }
        @Override public float partialTick() { return (float) partial; }
        @Override public float rate() { return rate; }
        @Override public boolean isPaused() { return paused; }
    }

    public void setDefaultClock(Identifier key) {
        this.defaultClock = Objects.requireNonNull(key);
    }

    public void clearDefaultClock() {
        this.defaultClock = null;
    }

    public Optional<Identifier> defaultClock() {
        return Optional.ofNullable(defaultClock);
    }

    public void bind(Identifier key, ClockInstance instance) {
        overrides.put(key, Objects.requireNonNull(instance));
    }

    public void replace(Map<Identifier, ClockInstance> clocks) {
        overrides.clear();
        overrides.putAll(clocks);
        defaultClock = null;
    }

    public boolean tick(long hostTick) {
        boolean changed = false;
        for (var instance : overrides.values()) {
            if (instance instanceof ManagedClock managed && managed.advanceTo(hostTick)) {
                changed = true;
            }
        }
        return changed;
    }

    public boolean hasOverride(Identifier key) {
        return overrides.containsKey(key);
    }

    private ManagedClock managed(Identifier key) {
        var existing = overrides.get(key);
        if (existing instanceof ManagedClock managed) return managed;
        var current = getInstance(key);
        var created = new ManagedClock(current.totalTicks(), current.partialTick(), current.rate(), current.isPaused(), level.getTotalWorldTime());
        overrides.put(key, created);
        return created;
    }

    public long setTime(Identifier key, long ticks) {
        return managed(key).setTotalTicks(ticks, level.getTotalWorldTime());
    }

    public long addTime(Identifier key, long delta) {
        return managed(key).addTicks(delta, level.getTotalWorldTime());
    }

    public void setPaused(Identifier key, boolean paused) {
        managed(key).setPaused(paused, level.getTotalWorldTime());
    }

    public void setRate(Identifier key, float rate) {
        managed(key).setRate(rate, level.getTotalWorldTime());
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
