package net.neoforged.neoforge.attachment;

import java.util.Optional;
import java.util.function.Supplier;

public interface IAttachmentHolder {
    interface Delegate extends IAttachmentHolder {
        IAttachmentHolder attachmentDelegate();
    }

    default boolean hasAttachments() {
        return ((Delegate) this).attachmentDelegate().hasAttachments();
    }

    default boolean hasData(AttachmentType<?> type) {
        return ((Delegate) this).attachmentDelegate().hasData(type);
    }

    default <T> boolean hasData(Supplier<AttachmentType<T>> type) {
        return hasData(type.get());
    }

    default <T> T getData(AttachmentType<T> type) {
        return ((Delegate) this).attachmentDelegate().getData(type);
    }

    default <T> T getData(Supplier<AttachmentType<T>> type) {
        return getData(type.get());
    }

    default <T> T getExistingDataOrNull(AttachmentType<T> type) {
        return ((Delegate) this).attachmentDelegate().getExistingDataOrNull(type);
    }

    default <T> T getExistingDataOrNull(Supplier<AttachmentType<T>> type) {
        return getExistingDataOrNull(type.get());
    }

    default <T> Optional<T> getExistingData(AttachmentType<T> type) { return Optional.ofNullable(getExistingDataOrNull(type)); }

    default <T> Optional<T> getExistingData(Supplier<AttachmentType<T>> type) {
        return getExistingData(type.get());
    }

    default <T> T setData(AttachmentType<T> type, T value) {
        return ((Delegate) this).attachmentDelegate().setData(type, value);
    }

    default <T> T setData(Supplier<AttachmentType<T>> type, T value) {
        return setData(type.get(), value);
    }

    default <T> T removeData(AttachmentType<T> type) {
        return ((Delegate) this).attachmentDelegate().removeData(type);
    }

    default <T> T removeData(Supplier<AttachmentType<T>> type) {
        return removeData(type.get());
    }

    default void syncData(AttachmentType<?> type) {}

    default void syncData(Supplier<? extends AttachmentType<?>> type) {
        syncData(type.get());
    }
}
