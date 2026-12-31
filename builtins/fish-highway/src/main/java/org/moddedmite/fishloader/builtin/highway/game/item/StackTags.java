package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.network.chat.Component;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import static net.minecraft.core.component.DataComponents.*;
import static net.minecraft.core.registries.BuiltInRegistries.NATIVE_ENCHANTMENT;
import net.minecraft.world.item.component.CustomData;

/** R196 callers may edit nested tags in place. Keep display.Name out of general custom data. */
public final class StackTags {
    private StackTags() {}

    public static Component name(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("display")) return null;
        var display = tag.getCompoundTag("display");
        return display.hasKey("Name") ? Component.literal(display.getString("Name")) : null;
    }

    public static Component name(NBTTagCompound tag, Component current) {
        var nativeName = name(tag);
        return current != null && nativeName != null && current.getString().equals(nativeName.getString()) ? current : nativeName;
    }

    public static ItemEnchantments read(NBTTagCompound tag, String key, ItemEnchantments current) {
        var levels = new java.util.TreeMap<>(current.levels());
        levels.keySet().removeIf(id -> NATIVE_ENCHANTMENT.getValue(id) != null);
        if (tag != null && tag.hasKey(key)) {
            var list = tag.getTagList(key);
            for (int i = 0; i < list.tagCount(); i++) {
                var entry = (NBTTagCompound) list.tagAt(i);
                var nativeType = NATIVE_ENCHANTMENT.byId(entry.getShort("id"));
                int level = entry.getShort("lvl");
                if (nativeType != null && level > 0)
                    levels.merge(NATIVE_ENCHANTMENT.getKey(nativeType), Math.min(255, level), Math::max);
            }
        }
        return levels.equals(current.levels()) ? current : new ItemEnchantments(levels);
    }

    private static void project(NBTTagCompound tag, String key, ItemEnchantments levels) {
        var list = tag.getTagList(key);
        levels.levels().forEach((id, level) -> {
            var enchantment = NATIVE_ENCHANTMENT.getValue(id);
            if (enchantment == null) return;
            var entry = new NBTTagCompound();
            entry.setShort("id", (short) enchantment.effectId);
            entry.setShort("lvl", level.shortValue());
            list.appendTag(entry);
        });
        if (list.tagCount() > 0) tag.setTag(key, list);
    }

    public static void stripNative(NBTTagCompound tag, String key) {
        if (!tag.hasKey(key)) return;
        var list = tag.getTagList(key);
        for (int i = list.tagCount() - 1; i >= 0; i--) {
            var entry = (NBTTagCompound) list.tagAt(i);
            if (NATIVE_ENCHANTMENT.byId(entry.getShort("id")) != null && entry.getShort("lvl") > 0)
                list.removeTag(i);
        }
        if (list.tagCount() == 0) tag.removeTag(key);
    }

    public static CustomData data(NBTTagCompound tag) {
        if (tag == null) return null;
        tag = (NBTTagCompound) tag.copy();
        StackPayloads.strip(tag);
        if (tag.hasKey("ench") || tag.hasKey("StoredEnchantments")) {
            stripNative(tag, "ench");
            stripNative(tag, "StoredEnchantments");
        }
        if (name(tag) != null) {
            var display = tag.getCompoundTag("display");
            display.removeTag("Name");
            if (display.hasNoTags()) tag.removeTag("display");
        }
        return tag.hasNoTags() ? null : CustomData.of(tag);
    }

    public static NBTTagCompound compose(DataComponentMap map, int potionSubtype, net.minecraft.Item item) {
        var data = map.get(CUSTOM_DATA);
        var name = map.get(CUSTOM_NAME);
        var tag = data == null ? new NBTTagCompound() : data.copyTag();
        if (name != null) {
            var display = tag.getCompoundTag("display");
            display.setString("Name", name.getString());
            tag.setCompoundTag("display", display);
        }
        project(tag, "ench", map.getOrDefault(ENCHANTMENTS, ItemEnchantments.EMPTY));
        project(tag, "StoredEnchantments", map.getOrDefault(STORED_ENCHANTMENTS, ItemEnchantments.EMPTY));
        StackPayloads.write(tag, map, potionSubtype, item);
        tag.setName("tag");
        return tag.hasNoTags() ? null : tag;
    }
}
