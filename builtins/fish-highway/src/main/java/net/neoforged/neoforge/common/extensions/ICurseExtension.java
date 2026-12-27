package net.neoforged.neoforge.common.extensions;

import net.minecraft.Curse;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.TagKey;

public interface ICurseExtension {
    default Curse definition() {
        var self = (Curse) (Object) this;
        return self.id > 0 && self.id < Curse.cursesList.length && Curse.cursesList[self.id] != null
                ? Curse.cursesList[self.id] : self;
    }

    default boolean is(TagKey<Curse> tag) {
        var def = definition();
        return BuiltInRegistries.CURSE.getKey(def) != null
                && BuiltInRegistries.CURSE.wrapAsHolder(def).is(tag);
    }

    default boolean isRandomlySelectable() {
        return true;
    }

    default Curse setRandomlySelectable(boolean selectable) {
        throw new AssertionError();
    }
}
