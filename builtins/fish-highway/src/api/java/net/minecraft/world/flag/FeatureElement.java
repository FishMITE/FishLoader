package net.minecraft.world.flag;

import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public interface FeatureElement {
    Set<ResourceKey<? extends Registry<? extends FeatureElement>>> FILTERED_REGISTRIES = Set.of(
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("entity_type")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("game_rule")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("menu")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("potion")),
        ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("mob_effect"))
    );

    FeatureFlagSet requiredFeatures();

    default boolean isEnabled(FeatureFlagSet enabledFeatures) {
        return this.requiredFeatures().isSubsetOf(enabledFeatures);
    }
}
