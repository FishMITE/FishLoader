package net.minecraft.world.level.dimension;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Node;

/** Unbound registry references, resolved together after pack selection. */
public record LevelStem(Identifier type, Generator generator) {
    public record Generator(Identifier type, Identifier settings, Node biomeSource) {
        public static final Codec<Generator> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Generator::type),
                Identifier.CODEC.fieldOf("settings").forGetter(Generator::settings),
                Node.CODEC.fieldOf("biome_source").forGetter(Generator::biomeSource)
        ).apply(i,Generator::new));
    }

    public static final Codec<LevelStem> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(LevelStem::type),
            Generator.CODEC.fieldOf("generator").forGetter(LevelStem::generator)
    ).apply(i,LevelStem::new));
}
