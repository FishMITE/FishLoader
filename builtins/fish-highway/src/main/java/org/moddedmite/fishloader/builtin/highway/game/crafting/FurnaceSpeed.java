package org.moddedmite.fishloader.builtin.highway.game.crafting;

/** Speed of the fuel already consumed, independent of the current slot contents. */
public interface FurnaceSpeed {
    float highway$speed();
    void highway$setSpeed(float speed);
}
