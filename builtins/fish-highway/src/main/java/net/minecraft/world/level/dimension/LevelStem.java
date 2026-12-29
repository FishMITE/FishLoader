package net.minecraft.world.level.dimension;

import java.util.List;
import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.data.BiomeSourceData;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.FlatLevelSource;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Node;

/** Unbound registry references, resolved together after pack selection. */
public record LevelStem(Identifier type, Generator generator, List<Identifier> structureSets,
                        Optional<Long> seedOverride) {
    public LevelStem {
        structureSets = List.copyOf(structureSets);
        seedOverride = java.util.Objects.requireNonNull(seedOverride, "seedOverride");
        if (structureSets.stream().distinct().count()!=structureSets.size())
            throw new IllegalArgumentException("Duplicate structure set");
    }
    public LevelStem(Identifier type, Generator generator, List<Identifier> structureSets) {
        this(type, generator, structureSets, Optional.empty());
    }
    public LevelStem(Identifier type, Generator generator) {
        this(type, generator, List.of(), Optional.empty());
    }

    public record Generator(Identifier type, Identifier settings, BiomeSourceData biomeSource, Optional<Node> config) {
        public Generator(Identifier type, Identifier settings, BiomeSourceData biomeSource) {
            this(type, settings, biomeSource, Optional.empty());
        }
        public static Generator noise(Identifier settings, BiomeSourceData biomeSource) {
            return new Generator(Identifier.parse("minecraft:noise"), settings, biomeSource, Optional.empty());
        }
        public static Generator flat(Identifier settings, BiomeSourceData biomeSource, List<FlatLevelSource.Layer> layers) {
            return new Generator(FlatLevelSource.TYPE, settings, biomeSource, Optional.of(FlatLevelSource.configNode(layers)));
        }
        public static final Codec<Generator> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Generator::type),
                Identifier.CODEC.fieldOf("settings").forGetter(Generator::settings),
                BiomeSourceData.CODEC.fieldOf("biome_source").forGetter(Generator::biomeSource),
                Node.CODEC.optionalFieldOf("config").forGetter(Generator::config)
        ).apply(i,Generator::new));
    }

    public static final Codec<LevelStem> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(LevelStem::type),
            Generator.CODEC.fieldOf("generator").forGetter(LevelStem::generator),
            Identifier.CODEC.listOf().optionalFieldOf("structure_sets",List.of()).forGetter(LevelStem::structureSets),
            Codec.LONG.optionalFieldOf("fish:seed_override").forGetter(LevelStem::seedOverride)
    ).apply(i,LevelStem::new));
}
