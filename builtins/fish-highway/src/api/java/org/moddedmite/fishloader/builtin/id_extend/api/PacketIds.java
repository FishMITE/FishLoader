package org.moddedmite.fishloader.builtin.id_extend.api;

/** @deprecated Use the fish-highway sequence for legacy packet registration. */
@Deprecated(since = "4.1.1", forRemoval = false)
public final class PacketIds {
    private PacketIds() {}

    public static int next() {
        return org.moddedmite.fishloader.builtin.highway.api.PacketIds.next();
    }
}
