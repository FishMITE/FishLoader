package net.minecraft.world.level.storage.loot.functions;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.component.MutableDataComponentHolder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.storage.loot.*;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

public final class SetContainerLootTable extends LootItemConditionalFunction {
    public static final MapCodec<SetContainerLootTable> CODEC = RecordCodecBuilder.mapCodec(i -> commonFields(i).and(i.group(
            Identifier.CODEC.fieldOf("name").forGetter(f -> f.name),
            Codec.LONG.optionalFieldOf("seed", 0L).forGetter(f -> f.seed),
            Identifier.CODEC.fieldOf("type").forGetter(f -> f.blockEntityType)
    )).apply(i, SetContainerLootTable::new));

    private final Identifier name;
    private final long seed;
    private final Identifier blockEntityType;

    private SetContainerLootTable(List<LootItemCondition> conditions, Identifier name, long seed, Identifier blockEntityType) {
        super(conditions);
        this.name = name;
        this.seed = seed;
        this.blockEntityType = blockEntityType;
    }

    public static LootItemConditionalFunction.Builder<?> withLootTable(Identifier blockEntityType, Identifier name, long seed) {
        return simpleBuilder(c -> new SetContainerLootTable(c, name, seed, blockEntityType));
    }

    @Override
    protected ItemStack run(ItemStack stack, LootContext context) {
        return Runtime.run(stack, name, seed, blockEntityType);
    }

    @Override public LootItemFunctionType<SetContainerLootTable> getType() { return LootRegistries.SET_LOOT_TABLE; }

    private static final class Runtime {
        static ItemStack run(ItemStack stack, Identifier name, long seed, Identifier blockEntityType) {
            if (stack == null) return null;
            var holder = (MutableDataComponentHolder) stack;
            var existing = holder.get(DataComponents.BLOCK_ENTITY_DATA);
            var beTag = existing != null ? existing.copyTag() : new net.minecraft.NBTTagCompound();
            beTag.setString("id", blockEntityType.toString());
            beTag.removeTag("LootTable");
            beTag.removeTag("LootTableSeed");
            holder.applyComponents(net.minecraft.core.component.DataComponentPatch.builder()
                    .remove(DataComponents.CONTAINER)
                    .set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(beTag))
                    .set(DataComponents.CONTAINER_LOOT, new DataComponents.ContainerLoot(name, seed)).build());
            return stack;
        }
    }
}
