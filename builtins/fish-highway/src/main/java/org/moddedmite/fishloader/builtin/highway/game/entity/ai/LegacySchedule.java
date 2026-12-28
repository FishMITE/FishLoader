package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import java.util.Optional;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;

@Deprecated
public final class LegacySchedule {
    private final Schedule schedule;
    private long last;
    private boolean sampled;

    public LegacySchedule(Schedule schedule) { this.schedule = schedule; }
    public Schedule schedule() { return schedule; }

    public Optional<Activity> sample(long dayTime, long time) {
        if (sampled && time >= last && time - last <= 20) return Optional.empty();
        sampled = true;
        last = time;
        return Optional.of(schedule == null ? Activity.IDLE : schedule.getActivityAt(dayTime));
    }
}
