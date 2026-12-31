package net.minecraft.world.level.dimension;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.predicates.PredicateCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.data.BiomeSourceData;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.WorldgenRegistries.Node;

/** Unbound registry references, resolved together after pack selection. */
public record LevelStem(Identifier type, Generator generator) {
    public static final Identifier FLAT = Identifier.withDefaultNamespace("flat");
    public static final Identifier NOISE = Identifier.withDefaultNamespace("noise");

    public record Layer(Identifier block, int height) {
        static final Codec<Layer> CODEC = PredicateCodecs.record(i -> i.group(
                Identifier.CODEC.fieldOf("block").forGetter(Layer::block),
                Codec.intRange(0, 512).fieldOf("height").forGetter(Layer::height)
        ).apply(i, Layer::new));
    }

    public record FlatSettings(List<Layer> layers, Identifier biome, Optional<List<Identifier>> structureOverrides,
                               boolean lakes, boolean features) {
        public FlatSettings {
            layers = List.copyOf(layers);
            structureOverrides = structureOverrides.map(List::copyOf);
        }

        static final Codec<FlatSettings> CODEC = PredicateCodecs.record(i -> i.group(
                Layer.CODEC.listOf().fieldOf("layers").forGetter(FlatSettings::layers),
                Identifier.CODEC.optionalFieldOf("biome", Identifier.parse("minecraft:plains")).forGetter(FlatSettings::biome),
                Identifier.CODEC.listOf().optionalFieldOf("structure_overrides").forGetter(FlatSettings::structureOverrides),
                Codec.BOOL.optionalFieldOf("lakes", false).forGetter(FlatSettings::lakes),
                Codec.BOOL.optionalFieldOf("features", false).forGetter(FlatSettings::features)
        ).apply(i, FlatSettings::new));
    }

    public sealed interface Generator {
        Identifier type();

        static Configured noise(Identifier settings, BiomeSourceData source) {
            return new Configured(NOISE, settings, source, Optional.empty());
        }

        Codec<Generator> CODEC = Codec.either(Flat.CODEC, Configured.CODEC)
                .xmap(v -> v.map(f -> f, c -> c), g -> g instanceof Flat f ? Either.left(f) : Either.right((Configured) g));
    }

    public record Flat(FlatSettings settings) implements Generator {
        @Override public Identifier type() { return FLAT; }
        static final Codec<Flat> CODEC = PredicateCodecs.record(i -> i.group(
                Identifier.CODEC.validate(id -> FLAT.equals(id) ? DataResult.success(id)
                        : DataResult.error(() -> "Expected minecraft:flat")).fieldOf("type").forGetter(Flat::type),
                FlatSettings.CODEC.fieldOf("settings").forGetter(Flat::settings)
        ).apply(i, (type, settings) -> new Flat(settings)));
    }

    public record Configured(Identifier type, Identifier settings, BiomeSourceData biomeSource,
                             Optional<Node> config) implements Generator {
        static final Codec<Configured> CODEC = PredicateCodecs.<Configured>record(i -> i.group(
                Identifier.CODEC.fieldOf("type").forGetter(Configured::type),
                Identifier.CODEC.fieldOf("settings").forGetter(Configured::settings),
                BiomeSourceData.CODEC.fieldOf("biome_source").forGetter(Configured::biomeSource),
                Node.CODEC.optionalFieldOf("config").forGetter(Configured::config)
        ).apply(i, Configured::new)).validate(g -> FLAT.equals(g.type) || NOISE.equals(g.type) && g.config.isPresent()
                ? DataResult.error(() -> "Invalid generator settings for " + g.type) : DataResult.success(g));
    }

    public static final Codec<LevelStem> CODEC = PredicateCodecs.record(i -> i.group(
            Identifier.CODEC.fieldOf("type").forGetter(LevelStem::type),
            Generator.CODEC.fieldOf("generator").forGetter(LevelStem::generator)
    ).apply(i, LevelStem::new));
}
