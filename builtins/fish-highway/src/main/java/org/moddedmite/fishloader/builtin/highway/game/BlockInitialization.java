package org.moddedmite.fishloader.builtin.highway.game;

/** Access to R196's post-construction passes for blocks created after Block.<clinit>. */
public interface BlockInitialization {
    String getDescriptionId();
    void highway$properties(float hardness, float resistance, int light, boolean randomTicks);
    void highway$initializeBlock();
    void highway$initializeBrightness();
}
