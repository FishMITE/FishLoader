package net.minecraft.world.item.component;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.core.Registry;
import net.minecraft.core.component.predicates.PredicateCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.reload.HighwayResourceReload;

public record CookingFuel(Either<Integer, Identifier> burnTime, Either<Float, Identifier> speedMultiplier) {
    public static final Codec<CookingFuel> CODEC = PredicateCodecs.record(i -> i.group(
            Codec.either(Codec.intRange(0, Integer.MAX_VALUE), Identifier.CODEC).fieldOf("burn_time").forGetter(CookingFuel::burnTime),
            Codec.either(Codec.floatRange(0, Float.MAX_VALUE), Identifier.CODEC).fieldOf("speed_multiplier").forGetter(CookingFuel::speedMultiplier)
    ).apply(i, CookingFuel::new));

    public CookingFuel(int burnTime, float speedMultiplier) {
        this(Either.left(burnTime), Either.left(speedMultiplier));
    }

    public CookingFuel {
        if (burnTime.left().orElse(0) < 0 || speedMultiplier.left().filter(v -> v < 0 || !Float.isFinite(v)).isPresent())
            throw new IllegalArgumentException("Invalid cooking fuel");
    }

    // Resolve on use so an existing stack observes the currently published data pack generation.
    public int resolvedBurnTime() {
        return burnTime.map(value -> value, id -> resolve(Registries.CONTEXT_INT_PROVIDER, id, 0));
    }

    public float resolvedSpeedMultiplier() {
        return speedMultiplier.map(value -> value, id -> resolve(Registries.CONTEXT_FLOAT_PROVIDER, id, 1f));
    }

    private static <T> T resolve(ResourceKey<Registry<Constant<T>>> key, Identifier id, T fallback) {
        return HighwayResourceReload.currentRegistries().lookupRegistry(key)
                .flatMap(registry -> registry.get(id)).map(holder -> holder.value().value()).orElse(fallback);
    }

    /** The R196 furnace uses the normal-speed constant branch of vanilla cooking providers. */
    public record Constant<T>(T value) {
        public static <T> Codec<Constant<T>> codec(Codec<T> number) {
            var type = Identifier.parse("minecraft:constant");
            var constant = Identifier.CODEC.validate(id -> id.equals(type) ? DataResult.success(id)
                    : DataResult.error(() -> "Unsupported context provider " + id));
            Codec<Constant<T>> object = PredicateCodecs.record(i -> i.group(
                    constant.fieldOf("type").forGetter(v -> type),
                    number.fieldOf("value").forGetter(Constant::value)
            ).apply(i, (id, value) -> new Constant<>(value)));
            return Codec.withAlternative(number.xmap(Constant::new, Constant::value), object);
        }
    }
}
