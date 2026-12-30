package net.minecraft.world.level.levelgen;

import java.util.Locale;
import java.util.function.Predicate;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.RegionView;

/** First free Y, captured before feature placement. */
public final class Heightmap {
    public enum Types implements net.minecraft.util.StringRepresentable {
        WORLD_SURFACE_WG, OCEAN_FLOOR_WG, WORLD_SURFACE, OCEAN_FLOOR, MOTION_BLOCKING, MOTION_BLOCKING_NO_LEAVES;

        public static final com.mojang.serialization.Codec<Types> CODEC =
                net.minecraft.util.StringRepresentable.fromEnum(Types::values);
        @Override public String getSerializedName() { return name(); }

        public static Types fromName(String name) {
            return valueOf(name.toUpperCase(Locale.ROOT));
        }
    }

    private final int x0, z0;
    private final int[] values = new int[256];

    public <S> Heightmap(RegionView<S> region, int cx, int cz, Predicate<S> occupied) {
        x0 = cx * 16;
        z0 = cz * 16;
        for (int i = 0; i < 256; i++) {
            int y = region.heights().endY();
            while (y > region.heights().minY() && !occupied.test(region.get(x0 + i % 16, y - 1, z0 + i / 16))) y--;
            values[i] = y;
        }
    }

    public int getFirstAvailable(int x, int z) {
        if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) throw new IndexOutOfBoundsException();
        return values[(z - z0) * 16 + x - x0];
    }
}
