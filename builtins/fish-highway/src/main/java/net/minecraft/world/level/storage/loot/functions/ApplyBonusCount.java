package net.minecraft.world.level.storage.loot.functions;

import net.minecraft.util.context.ContextKey;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.parameters.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import org.moddedmite.fishloader.builtin.highway.game.loot.LootEnchantments;

/** Full 26.4 ApplyBonusCount (binomial_with_bonus_count, ore_drops, uniform_bonus_count). */
public final class ApplyBonusCount extends LootItemConditionalFunction {
    public interface Formula {
        int calculateNewCount(RandomSource random, int originalCount, int enchantmentLevel);
        Identifier getType();
    }

    public record BinomialWithBonusCount(int extraRounds, float probability) implements Formula {
        public static final Identifier TYPE = Identifier.withDefaultNamespace("binomial_with_bonus_count");
        public static final MapCodec<BinomialWithBonusCount> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("extra").forGetter(BinomialWithBonusCount::extraRounds),
                Codec.FLOAT.fieldOf("probability").forGetter(BinomialWithBonusCount::probability)
        ).apply(i, BinomialWithBonusCount::new));

        @Override
        public int calculateNewCount(RandomSource random, int originalCount, int level) {
            int total = level + extraRounds;
            for (int i = 0; i < total; i++) {
                if (random.nextFloat() < probability) originalCount++;
            }
            return originalCount;
        }
        @Override public Identifier getType() { return TYPE; }
    }

    public record OreDrops() implements Formula {
        public static final Identifier TYPE = Identifier.withDefaultNamespace("ore_drops");
        public static final MapCodec<OreDrops> CODEC = MapCodec.unit(new OreDrops());

        @Override
        public int calculateNewCount(RandomSource random, int originalCount, int level) {
            if (level > 0) {
                int bonus = random.nextInt(level + 2) - 1;
                if (bonus < 0) bonus = 0;
                return originalCount * (bonus + 1);
            }
            return originalCount;
        }
        @Override public Identifier getType() { return TYPE; }
    }

    public record UniformBonusCount(int bonusMultiplier) implements Formula {
        public static final Identifier TYPE = Identifier.withDefaultNamespace("uniform_bonus_count");
        public static final MapCodec<UniformBonusCount> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.fieldOf("bonusMultiplier").forGetter(UniformBonusCount::bonusMultiplier)
        ).apply(i, UniformBonusCount::new));

        @Override
        public int calculateNewCount(RandomSource random, int originalCount, int level) {
            return originalCount + random.nextInt(bonusMultiplier * level + 1);
        }
        @Override public Identifier getType() { return TYPE; }
    }

    private static final MapCodec<Formula> FORMULA_MAP_CODEC = Identifier.CODEC.dispatchMap(
            "formula", Formula::getType, type -> {
                if (BinomialWithBonusCount.TYPE.equals(type)) return BinomialWithBonusCount.CODEC.fieldOf("parameters");
                if (UniformBonusCount.TYPE.equals(type)) return UniformBonusCount.CODEC.fieldOf("parameters");
                if (OreDrops.TYPE.equals(type)) return OreDrops.CODEC;
                throw new IllegalArgumentException("Unknown bonus formula: " + type);
            });

    public static final MapCodec<ApplyBonusCount> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("enchantment").forGetter(f -> f.enchantment),
            FORMULA_MAP_CODEC.forGetter(f -> f.formula)
    )).apply(i, ApplyBonusCount::new));

    private final Identifier enchantment;
    private final Formula formula;

    private ApplyBonusCount(List<LootItemCondition> conditions, Identifier enchantment, Formula formula) {
        super(conditions);
        this.enchantment = enchantment;
        this.formula = formula;
    }

    public static LootItemConditionalFunction.Builder<?> addBonusBinomialDistributionCount(
            Identifier enchantment, float probability, int extraRounds) {
        return simpleBuilder(c -> new ApplyBonusCount(c, enchantment, new BinomialWithBonusCount(extraRounds, probability)));
    }

    public static LootItemConditionalFunction.Builder<?> addOreBonusCount(Identifier enchantment) {
        return simpleBuilder(c -> new ApplyBonusCount(c, enchantment, new OreDrops()));
    }

    public static LootItemConditionalFunction.Builder<?> addUniformBonusCount(Identifier enchantment) {
        return simpleBuilder(c -> new ApplyBonusCount(c, enchantment, new UniformBonusCount(1)));
    }

    public static LootItemConditionalFunction.Builder<?> addUniformBonusCount(Identifier enchantment, int bonusMultiplier) {
        return simpleBuilder(c -> new ApplyBonusCount(c, enchantment, new UniformBonusCount(bonusMultiplier)));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        if (stack == null) return null;
        int level = LootEnchantments.toolLevel(context, enchantment);
        stack.stackSize = Math.max(0, formula.calculateNewCount(context.getRandom(), stack.stackSize, level));
        return stack;
    }

    @Override public Set<ContextKey<?>> getReferencedContextParams() { return Set.of(LootContextParams.TOOL); }
    @Override public LootItemFunctionType<ApplyBonusCount> getType() { return LootRegistries.APPLY_BONUS; }
}
