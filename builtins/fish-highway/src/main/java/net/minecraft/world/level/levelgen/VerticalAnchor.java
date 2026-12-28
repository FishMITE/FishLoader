package net.minecraft.world.level.levelgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Map;
import java.util.Locale;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

public record VerticalAnchor(Type type, int offset) {
    public enum Type { ABSOLUTE, ABOVE_BOTTOM, BELOW_TOP }
    public static final Codec<VerticalAnchor> CODEC = Codec.unboundedMap(Codec.STRING, Codec.intRange(-2032, 2031))
            .comapFlatMap(map -> {
                if (map.size() == 1) {
                    for (Type t : Type.values()) {
                        Integer n = map.get(t.name().toLowerCase(Locale.ROOT));
                        if (n != null) return DataResult.success(new VerticalAnchor(t, n));
                    }
                }
                return DataResult.error(() -> "Expected one vertical anchor");
            }, a -> Map.of(a.type.name().toLowerCase(Locale.ROOT), a.offset));

    public static VerticalAnchor absolute(int y) { return new VerticalAnchor(Type.ABSOLUTE, y); }
    public static VerticalAnchor aboveBottom(int n) { return new VerticalAnchor(Type.ABOVE_BOTTOM, n); }
    public static VerticalAnchor belowTop(int n) { return new VerticalAnchor(Type.BELOW_TOP, n); }
    public static VerticalAnchor bottom() { return aboveBottom(0); }
    public static VerticalAnchor top() { return belowTop(0); }

    public int resolveY(HeightRange range) {
        return switch (type) {
            case ABSOLUTE -> offset;
            case ABOVE_BOTTOM -> range.minY() + offset;
            case BELOW_TOP -> range.endY() - 1 - offset;
        };
    }
}
