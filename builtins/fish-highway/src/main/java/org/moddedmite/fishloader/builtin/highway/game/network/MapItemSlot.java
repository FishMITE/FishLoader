package org.moddedmite.fishloader.builtin.highway.game.network;

/** Packet 131 keeps its legacy short field and constructor for existing callers. */
public interface MapItemSlot {
    int highway$mapItem();
    void highway$mapItem(int slot);
}
