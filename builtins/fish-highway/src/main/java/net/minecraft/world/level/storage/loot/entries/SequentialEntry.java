package net.minecraft.world.level.storage.loot.entries;

import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SequentialEntry extends CompositeEntryBase {
    public static final MapCodec<SequentialEntry> CODEC = createCodec(SequentialEntry::new);

    private SequentialEntry(List<LootPoolEntryContainer> children, List<LootItemCondition> conditions) {
        super(children, conditions);
    }

    @Override
    protected ComposableEntryContainer compose(List<? extends ComposableEntryContainer> children) {
        return switch (children.size()) {
            case 0 -> ComposableEntryContainer.ALWAYS_TRUE;
            case 1 -> children.getFirst();
            default -> (ctx, out) -> {
                for (var child : children) if (!child.expand(ctx, out)) return false;
                return true;
            };
        };
    }

    @Override public LootPoolEntryType getType() { return LootRegistries.SEQUENCE_ENTRY; }

    public static Builder sequential(LootPoolEntryContainer.Builder<?>... entries) { return new Builder(entries); }

    public static final class Builder extends LootPoolEntryContainer.Builder<Builder> {
        private final List<LootPoolEntryContainer> entries = new ArrayList<>();
        public Builder(LootPoolEntryContainer.Builder<?>... entries) {
            for (var e : entries) this.entries.add(e.build());
        }
        @Override public Builder then(LootPoolEntryContainer.Builder<?> other) {
            entries.add(other.build());
            return this;
        }
        @Override protected Builder getThis() { return this; }
        @Override public LootPoolEntryContainer build() { return new SequentialEntry(entries, getConditions()); }
    }
}
