package net.xiaoyu233.fml.api.item;

import net.minecraft.Item;
import net.xiaoyu233.fml.api.INamespaced;

public interface IItem extends INamespaced {
    /** @deprecated Use {@code Item.Properties.texture(Identifier)} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default Item setItemTextureName(String location){throw new AssertionError();};
    /** @deprecated Use {@code Identifier.withPrefix(String)} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default String getTexturePrefix(){throw new AssertionError();};
}
