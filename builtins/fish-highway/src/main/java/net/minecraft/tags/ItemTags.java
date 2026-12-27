package net.minecraft.tags;

import net.minecraft.Item;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;

public final class ItemTags {
    public static final TagKey<Item> BEACON_PAYMENT_ITEMS =
            TagKey.create(Registries.ITEM, Identifier.withDefaultNamespace("beacon_payment_items"));

    private ItemTags() {}
}
