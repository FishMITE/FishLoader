/*
 * Copyright (c) NeoForged and contributors
 * SPDX-License-Identifier: LGPL-2.1-only
 */

package net.neoforged.neoforge.common.crafting;

import com.mojang.serialization.MapCodec;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.display.SlotDisplay;
import net.minecraft.Block;

/**
 * {@link Ingredient} that matches {@link ItemStack}s of {@link Block}s from a {@link TagKey<Block>}, useful in cases
 * like {@code "minecraft:convertable_to_mud"} where there isn't an accompanying item tag
 * <p>
 * Notice: This should not be used as a replacement for the normal item tag ingredient.
 * This should only be used when there is no way an item tag can be used in your use case
 */
public class BlockTagIngredient implements ICustomIngredient {
    public static final MapCodec<BlockTagIngredient> CODEC = TagKey.codec(Registries.BLOCK)
            .xmap(BlockTagIngredient::new, BlockTagIngredient::getTag).fieldOf("tag");

    public static final IngredientType<BlockTagIngredient> TYPE = new IngredientType<>(CODEC);
    protected final TagKey<Block> tag;

    protected HolderSet<Item> items;

    public BlockTagIngredient(TagKey<Block> tag) {
        this.tag = tag;
    }

    protected HolderSet<Item> dissolve() {
        if (items == null) {
            List<Holder<Item>> list = new ArrayList<>();
            for (Holder<Block> block : BuiltInRegistries.BLOCK.getTagOrEmpty(tag)) {
                var item = Item.itemsList[org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext.formId(block.value())];
                if (item != null && item.itemID != 0) {
                    list.add(BuiltInRegistries.ITEM.wrapAsHolder(item));
                }
            }

            items = HolderSet.direct(list);
        }
        return items;
    }

    @Override
    public Stream<Holder<Item>> items() {
        return dissolve().stream();
    }

    @Override
    public boolean test(ItemStack stack) {
        if (stack == null)
            return false;

        return dissolve().contains(BuiltInRegistries.ITEM.wrapAsHolder(stack.getItem()));
    }

    public TagKey<Block> getTag() {
        return tag;
    }

    @Override
    public boolean isSimple() {
        return true;
    }

    @Override
    public IngredientType<BlockTagIngredient> getType() {
        return TYPE;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof BlockTagIngredient that)) return false;
        return tag.equals(that.tag);
    }

    @Override
    public int hashCode() {
        return tag.hashCode();
    }
}
