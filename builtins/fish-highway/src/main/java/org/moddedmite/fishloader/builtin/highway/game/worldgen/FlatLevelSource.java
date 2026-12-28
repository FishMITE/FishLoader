package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Function;
import net.minecraft.NBTTagCompound;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionEnvironment;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;

/** Fixed-biome layers, bottom first, starting at the generation range's absolute minimum Y. */
public final class FlatLevelSource<S> implements ChunkGenerator<S,Identifier,NBTTagCompound> {
    public static final Identifier TYPE = Identifier.parse("minecraft:flat");
    public record Layer(Identifier block,int height) {
        private static final Codec<Layer> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("block").forGetter(Layer::block),
                Codec.intRange(1,512).fieldOf("height").forGetter(Layer::height)
        ).apply(i,Layer::new));
    }
    public static final Codec<List<Layer>> LAYERS = Layer.CODEC.listOf().fieldOf("layers").codec();

    private final DimensionType type;
    private final HeightRange range;
    private final Identifier biome;
    private final List<S> column = new ArrayList<>();

    public FlatLevelSource(DimensionType type, HeightRange range, Set<Identifier> biomes,
                           List<Layer> layers, Function<Identifier,S> states) {
        if (biomes.size()!=1 || layers.isEmpty()) throw new IllegalArgumentException("Flat terrain needs one biome and layers");
        this.type = type;
        this.range = range;
        biome = biomes.iterator().next();
        for (var layer : layers) {
            if (layer.height()<1 || layer.height()>range.height()-column.size())
                throw new IllegalArgumentException("Flat layers outside generation height");
            var state = Objects.requireNonNull(states.apply(layer.block()),"Missing layer block "+layer.block());
            column.addAll(Collections.nCopies(layer.height(),state));
        }
    }

    @Override public DimensionEnvironment environment() { return type.environment(); }
    @Override public double coordinateScale() { return type.coordinateScale(); }
    @Override public HeightRange getHeightAccessor() { return new HeightRange(type.minY(),type.height()); }
    @Override public HeightRange getHeightAccessorForGeneration() { return range; }
    @Override public Set<Identifier> possibleBiomes() { return Set.of(biome); }
    @Override public Identifier getNoiseBiome(int x,int y,int z) { return biome; }
    @Override public void buildTerrain(int cx,int cz,ChunkAccess<S,NBTTagCompound> out) {
        for (int i=0;i<column.size();i++) {
            for (int z=0;z<16;z++) for (int x=0;x<16;x++)
                out.setBlockState(x,range.minY()+i,z,column.get(i));
        }
    }
}
