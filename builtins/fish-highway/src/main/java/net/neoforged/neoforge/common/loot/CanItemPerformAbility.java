package net.neoforged.neoforge.common.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Set;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootRegistries;
import net.minecraft.world.level.storage.loot.parameters.LootContextParam;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemConditionType;
import net.neoforged.neoforge.common.ItemAbility;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;

public record CanItemPerformAbility(ItemAbility ability) implements LootItemCondition {
    public static final MapCodec<CanItemPerformAbility> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.xmap(ItemAbility::get, ItemAbility::name).fieldOf("ability").forGetter(CanItemPerformAbility::ability)
    ).apply(i, CanItemPerformAbility::new));

    public static LootItemCondition.Builder canItemPerformAbility(ItemAbility ability) {
        return () -> new CanItemPerformAbility(ability);
    }

    @Override
    public boolean test(LootContext context) {
        return Runtime.test(ability, context);
    }

    private static final class Runtime {
        static boolean test(ItemAbility ability, LootContext context) {
            var tool = context.getOptionalParameter(LootContextParams.TOOL);
            return tool != null && ((IItemStackExtension) (Object) tool).canPerformAction(ability);
        }
    }

    @Override public Set<LootContextParam<?>> getReferencedContextParams() { return Set.of(LootContextParams.TOOL); }
    @Override public LootItemConditionType getType() { return LootRegistries.NEOFORGE_CAN_ITEM_PERFORM_ABILITY; }
}
