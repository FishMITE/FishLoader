package net.minecraft.server;

import java.util.Collection;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.storage.loot.LootTable;

/** Reloadable loot/predicate/item_modifier registry holder aligned with NeoForge 26.4. */
public final class ReloadableRegistries {
    private ReloadableRegistries() {}

    public static final class Holder {
        public static final Holder EMPTY = new Holder(HolderLookup.Provider.EMPTY);
        private final HolderLookup.Provider registries;

        public Holder(HolderLookup.Provider registries) {
            this.registries = Objects.requireNonNull(registries, "registries");
        }

        public HolderLookup.Provider lookup() {
            return registries;
        }

        public LootTable getLootTable(ResourceKey<LootTable> key) {
            if (key == null) return LootTable.EMPTY;
            return registries.lookupRegistry(Registries.LOOT_TABLE)
                    .map(r -> r.getValue(key.identifier()))
                    .orElse(LootTable.EMPTY);
        }

        @SuppressWarnings("unchecked")
        public Collection<Identifier> getKeys(ResourceKey<? extends Registry<?>> registryKey) {
            var key = (ResourceKey<Registry<Object>>) (ResourceKey<?>) registryKey;
            return registries.lookupRegistry(key)
                    .map(Registry::keySet)
                    .orElse(Set.of());
        }
    }
}
