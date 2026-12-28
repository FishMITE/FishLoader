package net.minecraft.world.entity.schedule;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;

/** A repeating day expressed in unadjusted world ticks. */
@Deprecated
public final class Schedule {
    private final NavigableMap<Integer, Activity> frames;

    public Schedule(Map<Integer, Activity> frames) {
        this.frames = new TreeMap<>(Map.copyOf(frames));
        if (frames.isEmpty() || this.frames.firstKey() < 0 || this.frames.lastKey() >= 24000)
            throw new IllegalArgumentException("Schedule requires keyframes within one day");
    }

    public Activity getActivityAt(long dayTime) {
        var entry = frames.floorEntry(Math.floorMod(dayTime, 24000));
        return (entry == null ? frames.lastEntry() : entry).getValue();
    }
}
