package net.neoforged.neoforge.capabilities;

import java.util.Objects;
import net.minecraft.resources.Identifier;

public abstract class BaseCapability<T, C> {
    private final Identifier name;
    private final Class<T> type;
    private final Class<C> context;

    protected BaseCapability(Identifier name, Class<T> type, Class<C> context) {
        this.name = Objects.requireNonNull(name);
        this.type = Objects.requireNonNull(type);
        this.context = Objects.requireNonNull(context);
    }

    public final Identifier name() { return name; }
    public final Class<T> typeClass() { return type; }
    public final Class<C> contextClass() { return context; }

    final IllegalStateException providerFailure(Object provider, Object target, RuntimeException cause) {
        return new IllegalStateException("Capability " + name + " failed for " + target
                + " in " + provider.getClass().getName(), cause);
    }
}
