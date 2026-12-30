/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.event;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Map;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.Item;
import net.minecraft.world.level.ItemLike;
import net.neoforged.bus.api.Event;
import net.neoforged.fml.event.IModBusEvent;

public final class ModifyDefaultComponentsEvent extends Event implements IModBusEvent {
    private final Map<Item, Initializer> modifiersByItem;
    private final List<Pair<ItemWithComponentsPredicate, Initializer>> modifiersByPredicate;

    public ModifyDefaultComponentsEvent(Map<Item, Initializer> modifiersByItem,
            List<Pair<ItemWithComponentsPredicate, Initializer>> modifiersByPredicate) {
        this.modifiersByItem = modifiersByItem;
        this.modifiersByPredicate = modifiersByPredicate;
    }

    /// Patches the default components of the given item.
    ///
    /// @param item  the item to modify the default components for
    /// @param patch the patch to apply
    public void modify(ItemLike item, Initializer patch) {
        modifiersByItem.merge(item.asItem(), patch, Initializer::andThen);
    }

    /// Patches the default components of all items matching the given predicate
    /// based on item and/or its currently applied default components.
    ///
    /// If this method is used to modify components based on the item's current default components, the
    /// event listener should use the lowest priority so that [other mods' modifications][#modify(ItemLike, Initializer)] are
    /// already applied.
    ///
    /// @param predicate the item and its current default components filter
    /// @param patch     the patch to apply
    public void modifyMatching(ItemWithComponentsPredicate predicate, Initializer patch) {
        modifiersByPredicate.add(Pair.of(predicate, patch));
    }

    /// Evaluates a condition on an `Item`
    /// and its associated `DataComponentGetter` prior to binding components.
    @FunctionalInterface
    public interface ItemWithComponentsPredicate {
        /// Evaluates a condition on the given `Item` and its associated
        /// `DataComponentGetter` prior to binding components.
        ///
        /// @param item       the item to evaluate
        /// @param components the data component getter for components to be bound
        /// @return Whether the condition is satisfied
        boolean test(Item item, DataComponentGetter components);
    }

    /// A alternate version of [DataComponentInitializers.Initializer] which receives the item whose components being initialized.
    @FunctionalInterface
    public interface Initializer {
        /// Initializes or modifies the default components of a given item.
        ///
        /// @param components the default components of the item
        /// @param context    the registry context
        /// @param item       the item
        void run(DataComponentMap.Builder components, HolderLookup.Provider context, Item item);

        /// {@return a composed initializer that first runs this initializer, and then runs the given initializer}
        ///
        /// @param other the initializer to apply after this initializer is run
        default Initializer andThen(Initializer other) {
            return (components, context, key) -> {
                this.run(components, context, key);
                other.run(components, context, key);
            };
        }
    }
}
