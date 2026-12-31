package net.neoforged.neoforge.attachment;

import java.util.IdentityHashMap;
import java.util.Objects;
import org.moddedmite.fishloader.builtin.highway.api.SharedRegistries;

/** Confined to the thread owning the game object. */
@SuppressWarnings("unchecked")
public abstract class AttachmentHolder implements IAttachmentHolder {
    public static final String ATTACHMENTS_NBT_KEY = "neoforge:attachments";
    private IdentityHashMap<AttachmentType<?>, Object> values;

    private static void validate(AttachmentType<?> type) {
        if (SharedRegistries.ATTACHMENT_TYPES.getKey(Objects.requireNonNull(type)) == null)
            throw new IllegalArgumentException("Unregistered attachment type");
    }

    IAttachmentHolder owner() { return this; }

    public final boolean hasAttachments() { return values != null && !values.isEmpty(); }

    public final boolean hasData(AttachmentType<?> type) {
        return getExistingDataOrNull(type) != null;
    }

    public final <T> T getExistingDataOrNull(AttachmentType<T> type) {
        validate(type);
        return values == null ? null : (T) values.get(type);
    }

    public final <T> T getData(AttachmentType<T> type) {
        T value = getExistingDataOrNull(type);
        if (value == null) {
            value = type.factory.apply(owner());
            put(type, value);
        }
        return value;
    }

    public <T> T setData(AttachmentType<T> type, T value) {
        validate(type);
        return put(type, value);
    }

    private <T> T put(AttachmentType<T> type, T value) {
        Objects.requireNonNull(value);
        if (values == null) values = new IdentityHashMap<>(4);
        T previous = (T) values.put(type, value);
        syncData(type);
        return previous;
    }

    public <T> T removeData(AttachmentType<T> type) {
        validate(type);
        if (values == null) return null;
        T previous = (T) values.remove(type);
        if (values.isEmpty()) values = null;
        if (previous != null) syncData(type);
        return previous;
    }

    protected final void restore(AttachmentType<?> type, Object value) {
        if (values == null) values = new IdentityHashMap<>(4);
        values.put(type, Objects.requireNonNull(value));
    }

    protected final void visit(java.util.function.BiConsumer<AttachmentType<?>, Object> visitor) {
        if (values != null) values.forEach(visitor);
    }

    public static class AsField extends AttachmentHolder {
        private final IAttachmentHolder holder;

        public AsField(IAttachmentHolder holder) { this.holder = Objects.requireNonNull(holder); }
        @Override IAttachmentHolder owner() { return holder; }
        @Override public void syncData(AttachmentType<?> type) { holder.syncData(type); }
    }
}
