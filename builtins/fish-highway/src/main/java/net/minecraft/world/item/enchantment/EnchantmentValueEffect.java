package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.random.RandomGenerator;
import net.minecraft.core.registries.BuiltInRegistries;

public interface EnchantmentValueEffect {
    Codec<EnchantmentValueEffect> CODEC = Codec.lazyInitialized(() ->
            BuiltInRegistries.ENCHANTMENT_VALUE_EFFECT_TYPE.byNameCodec().dispatch(EnchantmentValueEffect::codec, type -> type));

    MapCodec<? extends EnchantmentValueEffect> codec();
    float process(EnchantmentContext context, float value);

    record Add(LevelBasedValue value) implements EnchantmentValueEffect {
        public static final MapCodec<Add> TYPE = LevelBasedValue.CODEC.fieldOf("value")
                .xmap(Add::new, Add::value);
        public MapCodec<Add> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            return input + value.calculate(context.level());
        }
    }

    record CreatureDamage(String creature, LevelBasedValue value) implements EnchantmentValueEffect {
        public static final MapCodec<CreatureDamage> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.validate(name -> name.equals("undead") || name.equals("arthropod")
                        ? com.mojang.serialization.DataResult.success(name)
                        : com.mojang.serialization.DataResult.error(() -> "Unknown creature: " + name))
                        .fieldOf("creature").forGetter(CreatureDamage::creature),
                LevelBasedValue.CODEC.fieldOf("value").forGetter(CreatureDamage::value)
        ).apply(i, CreatureDamage::new));
        public MapCodec<CreatureDamage> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            if (!(context.subject() instanceof net.minecraft.EntityLivingBase living)) return input;
            boolean matches = creature.equals("undead") ? living.isEntityUndead() : living.isArthropod();
            return matches ? input + value.calculate(context.level()) : input;
        }
    }

    record Multiply(LevelBasedValue factor) implements EnchantmentValueEffect {
        public static final MapCodec<Multiply> TYPE = LevelBasedValue.CODEC.fieldOf("factor")
                .xmap(Multiply::new, Multiply::factor);
        public MapCodec<Multiply> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            return input * factor.calculate(context.level());
        }
    }

    record SetValue(LevelBasedValue value) implements EnchantmentValueEffect {
        public static final MapCodec<SetValue> TYPE = LevelBasedValue.CODEC.fieldOf("value")
                .xmap(SetValue::new, SetValue::value);
        public MapCodec<SetValue> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            return value.calculate(context.level());
        }
    }

    record Exponential(LevelBasedValue base, LevelBasedValue exponent) implements EnchantmentValueEffect {
        public static final MapCodec<Exponential> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                LevelBasedValue.CODEC.fieldOf("base").forGetter(Exponential::base),
                LevelBasedValue.CODEC.fieldOf("exponent").forGetter(Exponential::exponent)
        ).apply(i, Exponential::new));
        public MapCodec<Exponential> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            return (float)(input * Math.pow(base.calculate(context.level()), exponent.calculate(context.level())));
        }
    }

    record AllOf(List<EnchantmentValueEffect> effects) implements EnchantmentValueEffect {
        public static final MapCodec<AllOf> TYPE = EnchantmentValueEffect.CODEC.listOf().fieldOf("effects")
                .xmap(AllOf::new, AllOf::effects);
        public AllOf { effects = List.copyOf(effects); }
        public MapCodec<AllOf> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            for (var effect : effects) input = effect.process(context, input);
            return input;
        }
    }

    record RemoveBinomial(LevelBasedValue chance) implements EnchantmentValueEffect {
        public static final MapCodec<RemoveBinomial> TYPE = LevelBasedValue.CODEC.fieldOf("chance")
                .xmap(RemoveBinomial::new, RemoveBinomial::chance);
        public MapCodec<RemoveBinomial> codec() { return TYPE; }
        public float process(EnchantmentContext context, float input) {
            return sample(context.random(), input, chance.calculate(context.level()));
        }

        static float sample(RandomGenerator random, float n, float p) {
            if (!(n > 0) || !Float.isFinite(n) || !Float.isFinite(p)) return n;
            float mean = n * p;
            if (n > 128 && mean >= 20 && n * (1 - p) >= 20) {
                double removed = Math.floor(mean) + random.nextGaussian() * Math.sqrt(mean * (1 - p));
                return n - (float)Math.clamp(Math.floor(removed + 0.5), 0, Math.floor(n));
            }
            // Large sparse tails: skip runs of common outcomes instead of looping once per unit.
            if (n > 65536) {
                double trials = Math.ceil(n);
                if (p <= 0) return n;
                if (p >= 1) return (float)(n - trials);
                double logMiss = Math.log1p(-Math.min(p, 1 - p));
                int rare = 0;
                double remaining = trials;
                // Expected rare count is below 20. Bound work even for a degenerate mod RNG.
                while (rare < 256) {
                    remaining -= 1 + Math.floor(Math.log1p(-random.nextDouble()) / logMiss);
                    if (remaining < 0) break;
                    rare++;
                }
                return (float)(p > 0.5F ? n - trials + rare : n - rare);
            }
            int removed = 0;
            for (int i = 0; i < n; i++) if (random.nextFloat() < p) removed++;
            return n - removed;
        }
    }
}
