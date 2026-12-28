package net.minecraft.world.ticks;

/** Generation-only sink. Positions are absolute and the delay is in game ticks. */
@FunctionalInterface
public interface TickContainerAccess {
    void schedule(String key, int x, int y, int z, int delay, int priority, long subTickOrder);
}
