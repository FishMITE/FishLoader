package org.moddedmite.fishloader.builtin.highway.game.client;

import net.minecraft.StatCollector;

/** Only ID-free constructors supply a description. Legacy names follow R196's normal lookup. */
public interface ClientDescription {
    String getDescriptionId();
    boolean highway$hasDescription();

    default String highway$translation() {
        if (!highway$hasDescription()) return null;
        String key = getDescriptionId();
        return StatCollector.func_94522_b(key) ? StatCollector.translateToLocal(key) : null;
    }
}
