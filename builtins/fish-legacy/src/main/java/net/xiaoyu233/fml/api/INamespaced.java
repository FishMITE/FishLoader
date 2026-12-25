package net.xiaoyu233.fml.api;

/** @deprecated For blocks and items, read the Identifier from BuiltInRegistries. */
@Deprecated(since = "4.1.1", forRemoval = false)
public interface INamespaced {
    default String getNamespace(){throw new AssertionError();}

    default void setNamespace(String namespace){throw new AssertionError();};

    default boolean hasNamespaceSet(){throw new AssertionError();}
}
