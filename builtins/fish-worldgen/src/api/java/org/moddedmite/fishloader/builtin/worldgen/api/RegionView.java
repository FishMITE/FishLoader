package org.moddedmite.fishloader.builtin.worldgen.api;

/** Read-only queries in absolute block coordinates. */
public interface RegionView<S> {
    HeightRange heights();
    S get(int x, int y, int z);
}
