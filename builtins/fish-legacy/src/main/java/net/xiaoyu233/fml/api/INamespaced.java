package net.xiaoyu233.fml.api;

/** @deprecated For blocks and items, read the Identifier from BuiltInRegistries. */
@Deprecated(since = "4.1.1", forRemoval = false)
public interface INamespaced {
    /** @deprecated Use {@code BuiltInRegistries} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default String getNamespace(){throw new AssertionError();}

    /** @deprecated Use {@code Highway registration keys} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default void setNamespace(String namespace){throw new AssertionError();};

    /** @deprecated Use {@code Registry.getResourceKey(value)} for registered blocks and items. */
    @Deprecated(since = "4.1.2", forRemoval = false)
    default boolean hasNamespaceSet(){throw new AssertionError();}
}
