/*
 * Copyright (c) Forge Development LLC and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.loot;

import com.google.common.collect.BiMap;
import com.google.common.collect.ImmutableBiMap;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.Identifier;

/** Immutable per reload so a failed R196 resource transaction leaves the live chain intact. */
public class LootModifierManager {
    private final BiMap<Identifier, IGlobalLootModifier> registeredLootModifiers;
    private final List<IGlobalLootModifier> sortedModifiers;

    public LootModifierManager() {
        this(Map.of());
    }

    public LootModifierManager(Map<Identifier, IGlobalLootModifier> modifiers) {
        this.registeredLootModifiers = ImmutableBiMap.copyOf(modifiers);
        this.sortedModifiers = registeredLootModifiers.values().stream()
                .sorted(Comparator.comparingInt(IGlobalLootModifier::priority).reversed())
                .toList();
    }

    public Iterable<IGlobalLootModifier> getSortedModifiers() {
        return sortedModifiers;
    }

    /**
     * Returns the ID of the given loot modifier, or null if it is not registered.
     */
    public Identifier getId(IGlobalLootModifier modifier) {
        return this.registeredLootModifiers.inverse().get(modifier);
    }

    public IGlobalLootModifier getModifier(Identifier id) {
        return this.registeredLootModifiers.get(id);
    }
}
