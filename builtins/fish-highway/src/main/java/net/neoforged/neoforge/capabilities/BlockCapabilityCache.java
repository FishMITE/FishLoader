package net.neoforged.neoforge.capabilities;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import net.minecraft.WorldServer;
import net.minecraft.core.BlockPos;

/** Server-thread cache. Keep a strong reference to this cache while using it. */
public final class BlockCapabilityCache<T, C> {
    private final BlockCapability<T, C> capability;
    private final WorldServer level;
    private final BlockPos pos;
    private final C context;
    private final BooleanSupplier isValid;
    private final Runnable callback;
    private final ICapabilityInvalidationListener listener = this::invalidate;
    private boolean cached, busy, removed;
    private T value;

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability,
            WorldServer level, BlockPos pos, C context) {
        return create(capability, level, pos, context, () -> true, () -> {});
    }

    public static <T, C> BlockCapabilityCache<T, C> create(BlockCapability<T, C> capability,
            WorldServer level, BlockPos pos, C context, BooleanSupplier isValid, Runnable callback) {
        return new BlockCapabilityCache<>(capability, level, pos, context, isValid, callback);
    }

    private BlockCapabilityCache(BlockCapability<T, C> capability, WorldServer level, BlockPos pos,
            C context, BooleanSupplier isValid, Runnable callback) {
        this.capability = Objects.requireNonNull(capability);
        this.level = Objects.requireNonNull(level);
        this.pos = Objects.requireNonNull(pos);
        this.context = context;
        this.isValid = Objects.requireNonNull(isValid);
        this.callback = Objects.requireNonNull(callback);
        CapabilityListenerHolder.of(level).addListener(pos, listener);
    }

    public WorldServer level() { return level; }
    public BlockPos pos() { return pos; }
    public C context() { return context; }

    private boolean invalidate() {
        boolean notify = cached;
        cached = false;
        value = null;
        if (busy) return true;
        busy = true;
        try {
            removed = !isValid.getAsBoolean();
            if (!removed && notify) callback.run();
            return !removed;
        } finally {
            busy = false;
        }
    }

    public T getCapability() {
        if (busy || removed || CapabilityListenerHolder.of(level).isClosed())
            throw new IllegalStateException("Invalid or recursive capability cache query " + capability.name() + " at " + pos);
        if (cached) return value;
        busy = true;
        try {
            cached = true;
            T result = capability.getCapability(level, pos, null, null, context);
            // A provider can trigger a block update while resolving the query.
            if (cached) value = result;
            return result;
        } catch (RuntimeException | Error failure) {
            cached = false;
            throw failure;
        } finally {
            busy = false;
        }
    }
}
