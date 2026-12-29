package net.minecraft.world.level.pathfinder;

/** R196 PathFinder clearance results. A null override delegates to the native evaluator. */
public enum PathType {
    OPEN(1), BLOCKED(0), WATER(2), LAVA(-2), FENCE(-3), TRAPDOOR(-4), DAMAGE_CACTUS(3);

    private final int code;
    PathType(int code) { this.code = code; }
    public int clearance(boolean avoidWater) { return this == WATER && avoidWater ? -1 : code; }
}
