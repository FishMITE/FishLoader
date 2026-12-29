package net.minecraft.world.level.storage.loot.entries;

import com.mojang.datafixers.Products;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.ValidationContext;
import net.minecraft.world.level.storage.loot.functions.FunctionUserBuilder;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public abstract class LootPoolSingletonContainer extends LootPoolEntryContainer {
    public static final int DEFAULT_WEIGHT = 1;
    public static final int DEFAULT_QUALITY = 0;

    protected final int weight;
    protected final int quality;
    protected final List<LootItemFunction> functions;
    private final BiFunction<ItemStack, LootContext, ItemStack> compositeFunction;
    private final LootPoolEntry entry = new EntryBase() {
        @Override
        public void createItemStack(Consumer<ItemStack> output, LootContext context) {
            LootPoolSingletonContainer.this.createItemStack(
                    LootItemFunction.decorate(compositeFunction, output, context), context);
        }
    };

    protected LootPoolSingletonContainer(int weight, int quality, List<LootItemCondition> conditions,
                                         List<LootItemFunction> functions) {
        super(conditions);
        this.weight = weight;
        this.quality = quality;
        this.functions = List.copyOf(functions);
        this.compositeFunction = LootItemFunctions.compose(this.functions);
    }

    protected static <T extends LootPoolSingletonContainer>
    Products.P4<RecordCodecBuilder.Mu<T>, Integer, Integer, List<LootItemCondition>, List<LootItemFunction>>
    singletonFields(RecordCodecBuilder.Instance<T> instance) {
        return instance.group(
                Codec.INT.optionalFieldOf("weight", DEFAULT_WEIGHT).forGetter(e -> e.weight),
                Codec.INT.optionalFieldOf("quality", DEFAULT_QUALITY).forGetter(e -> e.quality),
                LootItemCondition.DIRECT_CODEC.listOf().optionalFieldOf("conditions", List.of()).forGetter(e -> e.conditions),
                LootItemFunctions.ROOT_CODEC.listOf().optionalFieldOf("functions", List.of()).forGetter(e -> e.functions)
        );
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        for (int i = 0; i < functions.size(); i++) {
            functions.get(i).validate(context.forChild(".functions[" + i + "]"));
        }
    }

    protected final Consumer<ItemStack> decorateOutput(Consumer<ItemStack> output, LootContext context) {
        return LootItemFunction.decorate(compositeFunction, output, context);
    }

    protected abstract void createItemStack(Consumer<ItemStack> output, LootContext context);

    @Override
    public boolean expand(LootContext context, Consumer<LootPoolEntry> output) {
        if (!canRun(context)) return false;
        output.accept(entry);
        return true;
    }

    protected abstract class EntryBase implements LootPoolEntry {
        @Override
        public int getWeight(float luck) {
            return Math.max((int) Math.floor(weight + quality * luck), 0);
        }
    }

    @FunctionalInterface
    protected interface EntryConstructor {
        LootPoolSingletonContainer build(int weight, int quality, List<LootItemCondition> conditions, List<LootItemFunction> functions);
    }

    public abstract static class Builder<T extends Builder<T>>
            extends LootPoolEntryContainer.Builder<T> implements FunctionUserBuilder<T> {
        protected int weight = DEFAULT_WEIGHT;
        protected int quality = DEFAULT_QUALITY;
        private final List<LootItemFunction> functions = new ArrayList<>();

        @Override
        public T apply(LootItemFunction.Builder function) {
            functions.add(function.build());
            return getThis();
        }

        protected List<LootItemFunction> getFunctions() { return List.copyOf(functions); }
        public T setWeight(int weight) { this.weight = weight; return getThis(); }
        public T setQuality(int quality) { this.quality = quality; return getThis(); }
    }

    protected static Builder<?> simpleBuilder(EntryConstructor constructor) {
        return new DummyBuilder(constructor);
    }

    private static final class DummyBuilder extends Builder<DummyBuilder> {
        private final EntryConstructor constructor;
        DummyBuilder(EntryConstructor constructor) { this.constructor = constructor; }
        @Override protected DummyBuilder getThis() { return this; }
        @Override public LootPoolEntryContainer build() {
            return constructor.build(weight, quality, getConditions(), getFunctions());
        }
    }
}
