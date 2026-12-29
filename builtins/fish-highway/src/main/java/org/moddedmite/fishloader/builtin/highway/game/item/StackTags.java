package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.NBTTagCompound;
import net.minecraft.world.item.component.CustomData;

/** R196 callers may edit nested tags in place. Keep display.Name out of general custom data. */
public final class StackTags {
    private StackTags() {}

    public static String name(NBTTagCompound tag) {
        if (tag == null || !tag.hasKey("display")) return null;
        var display = tag.getCompoundTag("display");
        return display.hasKey("Name") ? display.getString("Name") : null;
    }

    public static CustomData data(NBTTagCompound tag) {
        if (tag == null) return null;
        if (name(tag) != null) {
            tag = (NBTTagCompound) tag.copy();
            var display = tag.getCompoundTag("display");
            display.removeTag("Name");
            if (display.hasNoTags()) tag.removeTag("display");
        }
        return tag.hasNoTags() ? null : CustomData.of(tag);
    }

    public static NBTTagCompound compose(CustomData data, String name) {
        var tag = data == null ? new NBTTagCompound() : data.copyTag();
        if (name != null) {
            var display = tag.getCompoundTag("display");
            display.setString("Name", name);
            tag.setCompoundTag("display", display);
        }
        tag.setName("tag");
        return tag.hasNoTags() ? null : tag;
    }
}
