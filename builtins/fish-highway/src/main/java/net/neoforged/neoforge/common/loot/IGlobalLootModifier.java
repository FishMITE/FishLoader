package net.neoforged.neoforge.common.loot;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;
import net.minecraft.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** Strict NeoForge 26.4 IGlobalLootModifier contract. */
public interface IGlobalLootModifier {
    Codec<IGlobalLootModifier> DIRECT_CODEC = Codec.lazyInitialized(IGlobalLootModifier::createDirectCodec);

    @SuppressWarnings("unchecked")
    private static Codec<IGlobalLootModifier> createDirectCodec() {
        Codec<MapCodec<? extends IGlobalLootModifier>> mapCodec =
                NeoForgeRegistries.GLOBAL_LOOT_MODIFIER_SERIALIZERS.byNameCodec().comapFlatMap(
                        codec -> DataResult.success((MapCodec<? extends IGlobalLootModifier>) codec),
                        codec -> codec);
        return mapCodec.dispatch("type", IGlobalLootModifier::codec, codec -> codec);
    }

    Codec<List<LootItemCondition>> LOOT_CONDITIONS_CODEC = LootItemCondition.DIRECT_CODEC.listOf();

    ObjectArrayList<ItemStack> apply(ObjectArrayList<ItemStack> generatedLoot, LootContext context);

    MapCodec<? extends IGlobalLootModifier> codec();
}
