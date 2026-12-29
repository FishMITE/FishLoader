package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;
import net.minecraft.tags.TagKey;

public interface ICustomHolderSet<T> extends HolderSet<T> {
    HolderSetType type();
    default Optional<TagKey<T>> unwrapKey() { return Optional.empty(); }
}
