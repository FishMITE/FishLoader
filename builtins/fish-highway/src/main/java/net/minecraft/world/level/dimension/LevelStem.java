package net.minecraft.world.level.dimension;

import java.util.List;
import java.util.Optional;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Node;

/** Unbound registry references, resolved together after pack selection. */
public record LevelStem(Identifier type, Generator generator, List<Identifier> structureSets) {
    public LevelStem {
        structureSets = List.copyOf(structureSets);
        if (structureSets.stream().distinct().count()!=structureSets.size())
            throw new IllegalArgumentException("Duplicate structure set");
    }
    public LevelStem(Identifier type,Generator generator) { this(type,generator,List.of()); }

    public record Generator(Identifier type, Identifier settings, Node biomeSource, Optional<Node> config) {
        public Generator(Identifier type,Identifier settings,Node biomeSource) {
            this(type,settings,biomeSource,Optional.empty());
        }
        public static final Codec<Generator> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Generator::type),
                Identifier.CODEC.fieldOf("settings").forGetter(Generator::settings),
                Node.CODEC.fieldOf("biome_source").forGetter(Generator::biomeSource),
                Node.CODEC.optionalFieldOf("config").forGetter(Generator::config)
        ).apply(i,Generator::new));
    }

    public static final Codec<LevelStem> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(LevelStem::type),
            Generator.CODEC.fieldOf("generator").forGetter(LevelStem::generator),
            Identifier.CODEC.listOf().optionalFieldOf("structure_sets",List.of()).forGetter(LevelStem::structureSets)
    ).apply(i,LevelStem::new));
}
