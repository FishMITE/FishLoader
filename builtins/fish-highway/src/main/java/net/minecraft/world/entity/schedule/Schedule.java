package net.minecraft.world.entity.schedule;

import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import static net.minecraft.world.entity.schedule.Activity.*;

/** A repeating day, expressed in unadjusted world ticks, matching the 26.4 villager timelines. */
public final class Schedule {
    public static final Schedule VILLAGER_DEFAULT = new Schedule(Map.of(
            10, IDLE, 2000, WORK, 9000, MEET, 11000, IDLE, 12000, REST));
    public static final Schedule VILLAGER_BABY = new Schedule(Map.of(
            10, IDLE, 3000, PLAY, 6000, IDLE, 10000, PLAY, 12000, REST));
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
