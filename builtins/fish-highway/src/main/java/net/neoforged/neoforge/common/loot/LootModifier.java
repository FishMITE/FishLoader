package net.neoforged.neoforge.common.loot;

import com.mojang.datafixers.Products;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditions;

/** Standard NeoForge 26.4 base class for conditional Global Loot Modifiers. */
public abstract class LootModifier implements IGlobalLootModifier {
    protected final LootItemCondition[] conditions;
    private final Predicate<LootContext> combinedConditions;

    protected static <T extends LootModifier> Products.P1<RecordCodecBuilder.Mu<T>, LootItemCondition[]>
    codecStart(RecordCodecBuilder.Instance<T> instance) {
        return instance.group(
                IGlobalLootModifier.LOOT_CONDITIONS_CODEC
                        .xmap(list -> list.toArray(LootItemCondition[]::new), Arrays::asList)
                        .optionalFieldOf("conditions", new LootItemCondition[0])
                        .forGetter(lm -> lm.conditions)
        );
    }

    protected LootModifier(LootItemCondition[] conditionsIn) {
        this.conditions = conditionsIn.clone();
        this.combinedConditions = LootItemConditions.andConditions(List.of(this.conditions));
    }

    @Override
    public final ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        return combinedConditions.test(context) ? doApply(generatedLoot, context) : generatedLoot;
    }

    protected abstract ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context);
}
