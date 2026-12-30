package net.minecraft.data.loot;

import com.google.common.hash.HashCode;
import com.google.common.hash.Hashing;
import java.nio.charset.StandardCharsets;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.SingleRegistryBootstrap;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.context.ContextKeySet;
import net.minecraft.world.level.storage.loot.LootTable;
import net.neoforged.neoforge.common.conditions.ICondition;

public class LootTableProvider implements SingleRegistryBootstrap<LootTable> {
    private final Set<ResourceKey<LootTable>> requiredTables;
    private final List<LootTableProvider.SubProviderEntry> subProviders;

    public LootTableProvider(Set<ResourceKey<LootTable>> requiredTables, List<LootTableProvider.SubProviderEntry> subProviders) {
        this.subProviders = subProviders;
        this.requiredTables = requiredTables;
    }

    @Override
    public void run(BootstrapContext<LootTable> context) {
        // RandomSequence.seedForKey uses both halves of this UTF-8 digest.
        Map<HashCode, Identifier> randomSequenceSeeds = new Object2ObjectOpenHashMap<>();
        HolderGetter<LootTable> lootTables = context.lookup(Registries.LOOT_TABLE);
        this.requiredTables.forEach(lootTables::get);
        this.subProviders.forEach(subProvider -> subProvider.bootstrap().create(new LootTableSubProvider.Context() {
            @Override
            public Holder.Reference<LootTable> accept(ResourceKey<LootTable> key, LootTable.Builder lootTable) {
                Identifier sequenceId = LootTableProvider.sequenceIdForLootTable(key);
                var seed = Hashing.md5().hashString(sequenceId.toString(), StandardCharsets.UTF_8);
                Identifier previous = randomSequenceSeeds.put(seed, sequenceId);
                if (previous != null) {
                    System.getLogger(LootTableProvider.class.getName()).log(System.Logger.Level.ERROR, "Loot table random sequence seed collision on " + previous + " and " + key.identifier());
                }

                LootTable table = lootTable.setRandomSequence(sequenceId).setParamSet(subProvider.paramSet).build();
                return context.register(key, table, lootTable.buildConditions().toArray(ICondition[]::new));
            }

            @Override
            public <S> HolderGetter<S> lookup(ResourceKey<? extends Registry<? extends S>> key) {
                return context.lookup(key);
            }

            @Deprecated
            @Override
            public <S> Stream<Holder.Reference<S>> listContextElements(ResourceKey<? extends Registry<? extends S>> key) {
                return context.listContextElements(key);
            }
        }).run());
    }

    private static Identifier sequenceIdForLootTable(ResourceKey<LootTable> id) {
        return id.identifier();
    }

    public record SubProviderEntry(LootTableSubProvider.Factory bootstrap, ContextKeySet paramSet) {
    }
}
