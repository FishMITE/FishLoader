package org.moddedmite.fishloader.builtin.highway.game.worldgen.density;

import com.google.gson.JsonElement;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import org.moddedmite.fishloader.builtin.highway.api.worldgen.HeightRange;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.RecordBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions.*;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/** Per-caller type registry. Register immutable sampler records before building a library. */
public final class DensityTypes {
    private static final Codec<Float> VALUE = Codec.floatRange(-1_000_000f, 1_000_000f);
    private static final Codec<Integer> COORDINATE = Codec.DOUBLE.comapFlatMap(v ->
            v >= Integer.MIN_VALUE && v <= Integer.MAX_VALUE && v == Math.rint(v)
                    ? DataResult.success(v.intValue()) : DataResult.error(() -> "Expected integer coordinate"),
            Integer::doubleValue);

    private static <T extends Enum<T>> Codec<T> names(Class<T> type) {
        return Codec.STRING.comapFlatMap(name -> {
            for (T value : type.getEnumConstants()) {
                if (value.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(value);
            }
            return DataResult.error(() -> "Unknown " + type.getSimpleName() + " " + name);
        }, value -> value.name().toLowerCase(Locale.ROOT));
    }

    private static <T> MapCodec<T> field(String name, Codec<T> codec) {
        return withPath(name, codec.fieldOf(name));
    }

    // DFU 8 does not attach the failing field to errors produced inside an element codec.
    private static <T> MapCodec<T> withPath(String name, MapCodec<T> codec) {
        return codec.mapResult(new MapCodec.ResultFunction<>() {
            @Override public <V> DataResult<T> apply(DynamicOps<V> ops, MapLike<V> input, DataResult<T> result) {
                return result.mapError(error -> "$." + name + " " + error);
            }

            @Override public <V> RecordBuilder<V> coApply(DynamicOps<V> ops, T input, RecordBuilder<V> result) {
                return result;
            }
        });
    }

    private static MapCodec<Gradient> gradient(Codec<Integer> coordinate) {
        return RecordCodecBuilder.mapCodec(i -> i.group(
                field("axis", names(Axis.class)).forGetter(Gradient::axis),
                withPath("tiling", names(Tiling.class).optionalFieldOf("tiling", Tiling.CLAMP_TO_EDGE))
                        .forGetter(Gradient::tiling),
                field("from_coordinate", coordinate).forGetter(Gradient::fromCoordinate),
                field("to_coordinate", coordinate).forGetter(Gradient::toCoordinate),
                field("from_value", VALUE).forGetter(Gradient::fromValue),
                field("to_value", VALUE).forGetter(Gradient::toValue)
        ).apply(i, Gradient::new));
    }

    private record Type<T extends DensitySampler>(Class<T> implementation, MapCodec<T> codec) {
        JsonElement encode(DensitySampler value, Identifier id) {
            if (implementation == null) {
                throw new IllegalArgumentException("Density codec registered without class cannot be encoded: " + id);
            }
            var object = codec.codec().encodeStart(JsonOps.INSTANCE, implementation.cast(value))
                    .getOrThrow(IllegalArgumentException::new).getAsJsonObject();
            object.addProperty("type", id.toString());
            return object;
        }
    }

    private final MappedRegistry<Type<?>> types = new MappedRegistry<>(
            ResourceKey.createRegistryKey(Identifier.parse("worldgen/density_function_type")));
    private final Map<Class<?>, Type<?>> implementations = new HashMap<>();

    public DensityTypes() { this(COORDINATE); }

    public DensityTypes(HeightRange range) {
        this(Codec.either(COORDINATE, VerticalAnchor.CODEC).xmap(
                value -> value.map(n -> n, anchor -> anchor.resolveY(range)),
                com.mojang.datafixers.util.Either::left));
    }

    private DensityTypes(Codec<Integer> coordinate) {
        register(Identifier.parse("constant"), Constant.class, field("value", VALUE).xmap(Constant::new, Constant::value));
        register(Identifier.parse("gradient"), Gradient.class, gradient(coordinate));
    }

    private boolean frozen;

    public <T extends DensitySampler> DensityTypes register(Identifier id, Class<T> implementation, MapCodec<T> codec) {
        if (frozen) throw new IllegalStateException("Density types frozen: "+id);
        if (DensityDecoder.reserved(id)) throw new IllegalArgumentException("Reserved density type " + id);
        var type = new Type<>(Objects.requireNonNull(implementation), Objects.requireNonNull(codec));
        if (implementations.containsKey(implementation)) {
            throw new IllegalArgumentException("Duplicate density implementation " + implementation.getName());
        }
        Registry.register(types, id, type);
        implementations.put(implementation, type);
        return this;
    }

    @SuppressWarnings("unchecked")
    public DensityTypes register(Identifier id, MapCodec<? extends DensitySampler> codec) {
        if (frozen) throw new IllegalStateException("Density types frozen: " + id);
        if (DensityDecoder.reserved(id)) throw new IllegalArgumentException("Reserved density type " + id);
        var type = new Type<>(null, (MapCodec<DensitySampler>) Objects.requireNonNull(codec));
        Registry.register(types, id, type);
        return this;
    }

    public boolean supports(Identifier id) {
        return DensityDecoder.reserved(id) || types.containsKey(id);
    }

    public boolean canEncode(DensitySampler sampler) {
        return sampler instanceof Constant || implementations.containsKey(sampler.getClass());
    }

    public DensityTypes freeze() {
        types.freeze();
        frozen = true;
        return this;
    }

    /** Preserve caller codecs and bind the built-in coordinate codec to this noise range. */
    public DensityTypes forRange(HeightRange range) {
        var scoped = new DensityTypes(range);
        for (var type : types) {
            if (type.implementation() != Gradient.class && type.implementation() != Constant.class)
                scoped.copy(types.getKey(type),type);
        }
        return scoped.freeze();
    }

    private <T extends DensitySampler> void copy(Identifier id, Type<T> type) {
        if (type.implementation() == null) register(id, type.codec());
        else register(id, type.implementation(), type.codec());
    }

    public DensityLibrary build() {
        freeze();
        return new DensityLibrary(this);
    }

    DensitySampler decode(JsonElement json) {
        if (json.isJsonPrimitive() && json.getAsJsonPrimitive().isNumber()) {
            return new Constant(VALUE.parse(JsonOps.INSTANCE, json).getOrThrow(IllegalArgumentException::new));
        }
        if (!json.isJsonObject()) throw new IllegalArgumentException("Expected a number, object or reference");
        JsonElement name = json.getAsJsonObject().get("type");
        if (name == null) throw new IllegalArgumentException("Missing $.type");
        Type<?> type = types.byNameCodec().parse(JsonOps.INSTANCE, name)
                .getOrThrow(error -> new IllegalArgumentException("$.type " + error));
        return type.codec().codec().parse(JsonOps.INSTANCE, json).getOrThrow(IllegalArgumentException::new);
    }

    JsonElement encode(DensitySampler sampler) {
        if (sampler instanceof Constant constant) return new JsonPrimitive(constant.value());
        var type = implementations.get(sampler.getClass());
        if (type == null) throw new IllegalArgumentException("Unregistered density " + sampler.getClass());
        return type.encode(sampler, types.getKey(type));
    }
}
