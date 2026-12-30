package net.neoforged.neoforge.common.loot;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.ItemStack;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

/** Standard NeoForge 26.4 built-in GLM that appends rolls from another loot table (raw, no GLM recursion). */
public class AddTableLootModifier extends LootModifier {
    public static final MapCodec<AddTableLootModifier> CODEC = RecordCodecBuilder.mapCodec(i -> codecStart(i).and(
            ResourceKey.codec(Registries.LOOT_TABLE).fieldOf("table").forGetter(AddTableLootModifier::table)
    ).apply(i, AddTableLootModifier::new));

    private final ResourceKey<LootTable> table;

    public AddTableLootModifier(Optional<Holder<LootItemCondition>> condition, int priority, ResourceKey<LootTable> table) {
        super(condition, priority);
        this.table = table;
    }

    public ResourceKey<LootTable> table() { return table; }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        context.getResolver().lookupOrThrow(Registries.LOOT_TABLE).get(table).ifPresent(target ->
                target.value().getRandomItemsRaw(context, LootTable.createStackSplitter(generatedLoot::add)));
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() { return CODEC; }
}
