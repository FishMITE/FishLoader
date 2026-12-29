package net.neoforged.neoforge.registries.holdersets;

import net.minecraft.core.*;
import java.util.*;

public abstract class CompositeHolderSet<T> implements ICustomHolderSet<T> {
    private final List<HolderSet<T>> values;
    protected CompositeHolderSet(List<HolderSet<T>> values) { this.values = List.copyOf(values); }
    public final List<HolderSet<T>> values() { return values; }

    // Resolve against the active tag snapshot, including staged reloads which may be rolled back.
    protected final List<Holder<T>> combine(boolean intersection) {
        var result = new LinkedHashSet<Holder<T>>();
        boolean first = true;
        for (var set : values) {
            var members = new LinkedHashSet<Holder<T>>();
            for (var holder : set) members.add(holder.getDelegate());
            if (first || !intersection) result.addAll(members);
            else result.retainAll(members);
            if (intersection && result.isEmpty()) break;
            first = false;
        }
        return List.copyOf(result);
    }
}
