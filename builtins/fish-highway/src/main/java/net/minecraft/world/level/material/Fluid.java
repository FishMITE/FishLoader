package net.minecraft.world.level.material;

/** Registry identity for transfer. World simulation remains owned by MITE. */
public class Fluid {
    public boolean isEmpty() { return this == Fluids.EMPTY; }
}
