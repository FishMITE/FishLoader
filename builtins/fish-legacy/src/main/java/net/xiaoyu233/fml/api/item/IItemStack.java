package net.xiaoyu233.fml.api.item;

import net.xiaoyu233.fml.api.INamespaced;

public interface IItemStack extends INamespaced {
    /** @deprecated Use {@code BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace()} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default String getNamespace(){throw new AssertionError();}
}
