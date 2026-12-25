package org.moddedmite.fishloader.builtin.highway.api;

/** Shared sequence for the old IdUtil and implicit packet registration. */
public final class PacketIds {
    private static int next = 134;

    private PacketIds() {}

    public static synchronized int next() {
        return next++;
    }
}
