package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.resources.Identifier;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record MapDecorations(Map<String,Entry> decorations) {
    public static final Codec<MapDecorations> CODEC = Codec.unboundedMap(Codec.string(1, 128), Entry.CODEC)
            .xmap(MapDecorations::new, MapDecorations::decorations);

    public MapDecorations {
        decorations = Collections.unmodifiableMap(new LinkedHashMap<>(decorations));
        if (decorations.size() > 256 || decorations.keySet().stream().anyMatch(s -> s.isEmpty() || s.length() > 128))
            throw new IllegalArgumentException("Invalid map decorations");
    }
    public record Entry(Identifier type, double x, double z, float rotation) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Entry::type),
                Codec.DOUBLE.fieldOf("x").forGetter(Entry::x), Codec.DOUBLE.fieldOf("z").forGetter(Entry::z),
                Codec.FLOAT.fieldOf("rotation").forGetter(Entry::rotation)
        ).apply(i, Entry::new));
        public Entry {
            if (type == null || !Double.isFinite(x) || !Double.isFinite(z) || !Double.isFinite(rotation))
                throw new IllegalArgumentException("Invalid map marker");
        }
    }
}
