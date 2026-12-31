package net.minecraft.world.level.levelgen;

import java.util.concurrent.atomic.AtomicLong;

public final class RandomSupport {
    private static final AtomicLong SEED_UNIQUIFIER = new AtomicLong(8682522807148012L);

    public static long generateUniqueSeed() {
        return SEED_UNIQUIFIER.updateAndGet(current -> current * 1181783497276652981L) ^ System.nanoTime();
    }
}
