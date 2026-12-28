package org.moddedmite.fishloader.builtin.highway.game.client.renderer;

import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** R196 wraps all three renderer indices. Empty intersections must yield an inverted interval. */
public record RenderSections(HeightRange range) {
    public int origin(int relativeY) { return relativeY + range.minY(); }
    public int first(int y) { return y > range.getMaxY() ? range.height() : Math.max(y,range.minY()) - range.minY(); }
    public int last(int y) { return y < range.minY() ? -1 : Math.min(y,range.getMaxY()) - range.minY(); }

    // Fish Client Performance 0.1.000 uses 16-bit receive masks for its voxel grid.
    public static boolean fixedRayGrid(String renderer,String mode) {
        if (!"vulkan".equalsIgnoreCase(renderer.strip()) && !"auto".equalsIgnoreCase(renderer.strip())) return false;
        return switch (mode.strip().toLowerCase(java.util.Locale.ROOT)) {
            case "grid","voxel","auto","lighting","quality","cinematic","native","native-water","native-gi",
                    "compute","water","gi" -> true;
            case "rtx" -> System.getProperty("os.name","").startsWith("Windows");
            default -> false;
        };
    }
}
