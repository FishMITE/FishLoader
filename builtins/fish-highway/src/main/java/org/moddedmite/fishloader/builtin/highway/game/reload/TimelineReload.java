package org.moddedmite.fishloader.builtin.highway.game.reload;

import java.util.*;
import net.minecraft.WorldServer;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.timeline.Timeline;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.DimensionClockManager;

/** Per-dimension binding. Never retain a holder from a previous registry in a new sampler. */
public final class TimelineReload {
    public interface Access { TimelineReload highway$timelines(); }

    private final WorldServer level;
    private final DimensionClockManager clocks;
    private List<Identifier> keys = List.of();
    private Registry<Timeline> registry;
    private long tick;
    private EnvironmentAttributeSystem system = EnvironmentAttributeSystem.builder().build();

    public TimelineReload(WorldServer level) {
        this.level = level;
        clocks = new DimensionClockManager(level);
    }

    private static Registry<Timeline> current() {
        return HighwayResourceReload.currentRegistries().registryOrThrow(Registries.TIMELINE);
    }

    public void bind(List<Identifier> timelines) {
        var replacement = List.copyOf(timelines);
        rebuild(current(), replacement, true);
        keys = replacement;
    }

    private void rebuild(Registry<Timeline> snapshot, List<Identifier> ids, boolean strict) {
        var builder = EnvironmentAttributeSystem.builder();
        for (var id : ids) {
            var holder = snapshot.getHolder(id);
            if (holder.isPresent()) builder.addTimelineLayer(holder.get(), clocks);
            else if (strict) throw new IllegalArgumentException("Unknown timeline " + id);
            else System.getLogger("FishLoader").log(System.Logger.Level.WARNING, "Removed timeline " + id);
        }
        system = builder.build();
        registry = snapshot;
    }

    public void bindClock(Identifier id, ClockInstance clock) {
        clocks.bind(id, clock);
        system.invalidateTickCache();
    }

    public EnvironmentAttributeSystem get() {
        if (!keys.isEmpty()) {
            var snapshot = current();
            if (snapshot != registry) rebuild(snapshot, keys, false);
        }
        long now = level.getTotalWorldTime();
        if (tick != now) {
            tick = now;
            system.invalidateTickCache();
        }
        return system;
    }
}
