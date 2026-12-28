package org.moddedmite.fishloader.builtin.highway.api.worldgen;

/** Read-only queries in absolute block coordinates. */
public interface RegionView<S> {
    HeightRange heights();
    S get(int x, int y, int z);
}
