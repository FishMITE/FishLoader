package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Fixed-biome layers, bottom first, starting at the generation range's absolute minimum Y. */
public final class FlatLevelSource<S> implements ChunkGenerator<S, Identifier, NBTTagCompound> {
    public static final Identifier TYPE = Identifier.parse("minecraft:flat");

    private record BlockRef(Identifier id, Map<String, String> properties) {
        private static final Codec<BlockRef> OBJECT_CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("Name").forGetter(BlockRef::id),
                Codec.unboundedMap(Codec.STRING, Codec.STRING)
                        .optionalFieldOf("Properties", Map.of()).forGetter(BlockRef::properties)
        ).apply(i, BlockRef::new));
        private static final Codec<BlockRef> CODEC = Codec.either(Identifier.CODEC, OBJECT_CODEC)
                .xmap(e -> e.map(id -> new BlockRef(id, Map.of()), Function.identity()),
                        ref -> ref.properties.isEmpty() ? Either.left(ref.id) : Either.right(ref));
    }

    public record Layer(Identifier block, Map<String, String> properties, int height) {
        public Layer {
            Objects.requireNonNull(block);
            properties = properties.isEmpty() ? Map.of() : Collections.unmodifiableMap(new TreeMap<>(properties));
        }

        public Layer(Identifier block, int height) {
            this(block, Map.of(), height);
        }

        private static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockRef.CODEC.fieldOf("block").forGetter(l -> new BlockRef(l.block, l.properties)),
                Codec.intRange(1, 512).fieldOf("height").forGetter(Layer::height)
        ).apply(i, (ref, height) -> new Layer(ref.id, ref.properties, height)));
    }

    public static final Codec<List<Layer>> LAYERS = Layer.CODEC.listOf().fieldOf("layers").codec();

    public static WorldgenRegistries.Node configNode(List<Layer> layers) {
        return new WorldgenRegistries.Node(LAYERS.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, layers)
                .getOrThrow(IllegalArgumentException::new));
    }

    private final DimensionType type;
    private final HeightRange range;
    private final Identifier biome;
    private final List<S> column = new ArrayList<>();

    public FlatLevelSource(DimensionType type, HeightRange range, Set<Identifier> biomes,
                           List<Layer> layers, Function<Identifier, S> states) {
        this(type, range, biomes, layers, (id, props) -> {
            if (!props.isEmpty()) throw new IllegalArgumentException("Unsupported properties for flat layer " + id);
            return states.apply(id);
        });
    }

    public FlatLevelSource(DimensionType type, HeightRange range, Set<Identifier> biomes,
                           List<Layer> layers, BiFunction<Identifier, Map<String, String>, S> states) {
        if (biomes.size() != 1 || layers.isEmpty())
            throw new IllegalArgumentException("Flat terrain needs one biome and layers");
        this.type = type;
        this.range = range;
        this.biome = biomes.iterator().next();
        for (var layer : layers) {
            if (layer.height() < 1 || layer.height() > range.height() - column.size())
                throw new IllegalArgumentException("Flat layers outside generation height");
            var state = Objects.requireNonNull(states.apply(layer.block(), layer.properties()),
                    "Missing layer block " + layer.block());
            column.addAll(Collections.nCopies(layer.height(), state));
        }
    }

    @Override public DimensionEnvironment environment() { return type.environment(); }
    @Override public double coordinateScale() { return type.coordinateScale(); }
    @Override public HeightRange getHeightAccessor() { return new HeightRange(type.minY(), type.height()); }
    @Override public HeightRange getHeightAccessorForGeneration() { return range; }
    @Override public Set<Identifier> possibleBiomes() { return Set.of(biome); }
    @Override public Identifier getNoiseBiome(int x, int y, int z) { return biome; }
    @Override public void buildTerrain(int cx, int cz, ChunkAccess<S, NBTTagCompound> out) {
        for (int i = 0; i < column.size(); i++) {
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                out.setBlockState(x, range.minY() + i, z, column.get(i));
        }
    }
}
