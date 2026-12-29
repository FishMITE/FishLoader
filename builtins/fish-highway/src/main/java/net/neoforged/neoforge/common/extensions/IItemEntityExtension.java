package net.neoforged.neoforge.common.extensions;

/** Optional server-side attribution of a dropped stack. An absent name is represented by null. */
public interface IItemEntityExtension {
    String getThrowerName();
    void setThrowerName(String name);
}
