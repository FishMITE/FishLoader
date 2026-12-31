package net.minecraft.world.item.enchantment;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.List;

public interface LevelBasedValue {
    Codec<Float> NUMBER = Codec.floatRange(-Float.MAX_VALUE, Float.MAX_VALUE);
    Codec<LevelBasedValue> CODEC = Codec.either(NUMBER, Codec.<LevelBasedValue>lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_LEVEL_BASED_VALUE_TYPE.byNameCodec().dispatch(LevelBasedValue::codec, t -> t)))
            .xmap(e -> e.map(Constant::new, v -> v), v -> v instanceof Constant c ? Either.left(c.value) : Either.right(v));

    float calculate(int level);
    MapCodec<? extends LevelBasedValue> codec();

    record Constant(float value) implements LevelBasedValue {
        public static final MapCodec<Constant> TYPE = NUMBER.fieldOf("value").xmap(Constant::new, Constant::value);
        public float calculate(int level) { return value; }
        public MapCodec<Constant> codec() { return TYPE; }
    }

    record Linear(float base, float perLevelAboveFirst) implements LevelBasedValue {
        public static final MapCodec<Linear> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                NUMBER.fieldOf("base").forGetter(Linear::base),
                NUMBER.fieldOf("per_level_above_first").forGetter(Linear::perLevelAboveFirst)
        ).apply(i, Linear::new));
        public float calculate(int level) { return base + (level - 1) * perLevelAboveFirst; }
        public MapCodec<Linear> codec() { return TYPE; }
    }

    record LevelsSquared(float added) implements LevelBasedValue {
        public static final MapCodec<LevelsSquared> TYPE = NUMBER.fieldOf("added").xmap(LevelsSquared::new, LevelsSquared::added);
        public float calculate(int level) { return level * level + added; }
        public MapCodec<LevelsSquared> codec() { return TYPE; }
    }

    record Lookup(List<Float> values, float fallback) implements LevelBasedValue {
        public Lookup { values = List.copyOf(values); }
        public static final MapCodec<Lookup> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                NUMBER.listOf().fieldOf("values").forGetter(Lookup::values),
                NUMBER.fieldOf("fallback").forGetter(Lookup::fallback)
        ).apply(i, Lookup::new));
        public float calculate(int level) { return level > 0 && level <= values.size() ? values.get(level - 1) : fallback; }
        public MapCodec<Lookup> codec() { return TYPE; }
    }
}
