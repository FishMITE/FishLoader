package net.minecraft.world.level.storage.loot.entries;

import com.mojang.datafixers.Products.P5;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder.Instance;
import com.mojang.serialization.codecs.RecordCodecBuilder.Mu;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.core.Holder;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public abstract class ExpandableContainerBase extends LootPoolSingletonContainer {
    protected final boolean expand;

    protected static <T extends ExpandableContainerBase> P5<Mu<T>, Boolean, Integer, Integer, java.util.List<LootItemCondition>, java.util.List<LootItemFunction>> expandableFields(
        Instance<T> i
    ) {
        return i.group(Codec.BOOL.optionalFieldOf("expand", false).forGetter(e -> e.expand)).and(singletonFields(i));
    }

    protected ExpandableContainerBase(
        boolean expand, int weight, int quality, java.util.List<LootItemCondition> condition, java.util.List<LootItemFunction> modifier
    ) {
        super(weight, quality, condition, modifier);
        this.expand = expand;
    }

    public abstract MapCodec<? extends ExpandableContainerBase> codec();

    @Override
    public final boolean expand(LootContext context, Consumer<LootPoolEntry> output) {
        if (!canRun(context)) return false;
        return this.expand ? this.addExpandedEntries(output) : this.addUnexpandedEntry(output);
    }

    protected abstract boolean addExpandedEntries(Consumer<LootPoolEntry> output);

    protected abstract boolean addUnexpandedEntry(Consumer<LootPoolEntry> output);
}
