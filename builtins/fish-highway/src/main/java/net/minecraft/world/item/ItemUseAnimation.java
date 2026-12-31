package net.minecraft.world.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Locale;

public enum ItemUseAnimation {
    NONE, EAT, DRINK, BLOCK, BOW, TRIDENT, CROSSBOW, SPYGLASS, TOOT_HORN, BRUSH, BUNDLE, SPEAR;

    public static final Codec<ItemUseAnimation> CODEC = Codec.STRING.comapFlatMap(name -> {
        for (var animation : values())
            if (animation.name().toLowerCase(Locale.ROOT).equals(name)) return DataResult.success(animation);
        return DataResult.error(() -> "Unknown animation " + name);
    }, animation -> animation.name().toLowerCase(Locale.ROOT));
}
