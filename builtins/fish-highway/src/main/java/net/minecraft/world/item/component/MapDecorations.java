package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record MapDecorations(Map<String,Entry> decorations) {
    public static final Codec<MapDecorations> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.unboundedMap(Codec.string(1, 128), Entry.CODEC).fieldOf("decorations").forGetter(MapDecorations::decorations)
    ).apply(i, MapDecorations::new));

    public MapDecorations {
        decorations = Collections.unmodifiableMap(new LinkedHashMap<>(decorations));
        if (decorations.size() > 256 || decorations.keySet().stream().anyMatch(s -> s.isEmpty() || s.length() > 128))
            throw new IllegalArgumentException("Invalid map decorations");
    }
    public record Entry(int type, double x, double z, double rotation) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 15).fieldOf("type").forGetter(Entry::type),
                Codec.DOUBLE.fieldOf("x").forGetter(Entry::x), Codec.DOUBLE.fieldOf("z").forGetter(Entry::z),
                Codec.DOUBLE.fieldOf("rotation").forGetter(Entry::rotation)
        ).apply(i, Entry::new));
        public Entry {
            if (type < 0 || type > 15 || !Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(rotation))
                throw new IllegalArgumentException("Invalid map marker");
        }
    }
}
