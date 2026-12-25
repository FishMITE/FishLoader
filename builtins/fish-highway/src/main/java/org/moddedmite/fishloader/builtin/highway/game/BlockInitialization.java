package org.moddedmite.fishloader.builtin.highway.game;

/** Access to R196's post-construction passes for blocks created after Block.<clinit>. */
public interface BlockInitialization {
    void highway$initializeBlock();
    void highway$initializeBrightness();
}
