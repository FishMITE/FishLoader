package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntries;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetContainerContents extends LootItemConditionalFunction {
    public static final MapCodec<SetContainerContents> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("component").forGetter(f -> f.component),
            LootPoolEntries.CODEC.listOf().fieldOf("entries").forGetter(f -> f.entries)
    )).apply(i, SetContainerContents::new));

    private final Identifier component;
    private final List<LootPoolEntryContainer> entries;

    private SetContainerContents(List<LootItemCondition> conditions, Identifier component, List<LootPoolEntryContainer> entries) {
        super(conditions);
        this.component = component;
        this.entries = List.copyOf(entries);
    }

    public static Builder setContents(Identifier component) {
        return new Builder(component);
    }

    public static final class Builder extends LootItemConditionalFunction.Builder<Builder> {
        private final Identifier component;
        private final List<LootPoolEntryContainer> entries = new ArrayList<>();
        public Builder(Identifier component) { this.component = Objects.requireNonNull(component); }
        public Builder withEntry(LootPoolEntryContainer.Builder<?> entry) { entries.add(entry.build()); return this; }
        @Override protected Builder getThis() { return this; }
        @Override public LootItemFunction build() {
            return new SetContainerContents(getConditions(), component, entries);
        }
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, context, component, entries);
    }

    @Override
    public void validate(ValidationContext context) {
        super.validate(context);
        for (int i = 0; i < entries.size(); i++) {
            entries.get(i).validate(context.forChild(".entries[" + i + "]"));
        }
    }

    @Override public LootItemFunctionType<SetContainerContents> getType() { return LootRegistries.SET_CONTENTS; }

    private static final class Runtime {
        private static final Identifier CONTAINER_ID = Identifier.withDefaultNamespace("container");

        static ItemStack run(ItemStack stack, LootContext context, Identifier component,
                             List<LootPoolEntryContainer> entries) {
            if (stack == null || !CONTAINER_ID.equals(component)) return stack;
            var items = new ArrayList<ItemStack>();
            for (var entry : entries) {
                entry.expand(context, e -> e.createItemStack(LootTable.createStackSplitter(items::add), context));
            }
            ((MutableDataComponentHolder) stack).applyComponents(net.minecraft.core.component.DataComponentPatch.builder()
                    .remove(DataComponents.CONTAINER_LOOT).set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items)).build());
            return stack;
        }
    }
}
