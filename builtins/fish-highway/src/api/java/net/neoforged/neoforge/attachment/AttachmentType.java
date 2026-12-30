package net.neoforged.neoforge.attachment;

import com.mojang.serialization.MapCodec;
import java.util.Objects;
import net.neoforged.neoforge.common.util.ValueIOSerializable;
import java.io.IOException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import java.util.function.*;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public final class AttachmentType<T> {
    final Function<IAttachmentHolder, T> factory;
    final IAttachmentSerializer<T> serializer;
    final IAttachmentCopyHandler<T> copyHandler;
    final boolean copyOnDeath;
    private final AttachmentSyncHandler<T> sync;
    public AttachmentSyncHandler<T> syncHandler() { return sync; }

    private AttachmentType(Builder<T> builder) {
        factory = builder.factory;
        sync = builder.sync;
        serializer = builder.serializer;
        copyHandler = builder.copyHandler;
        copyOnDeath = builder.copyOnDeath;
    }

    public static <T extends ValueIOSerializable> Builder<T> serializable(Supplier<T> factory) {
        Objects.requireNonNull(factory);
        return serializable(holder -> factory.get());
    }

    public static <T extends ValueIOSerializable> Builder<T> serializable(Function<IAttachmentHolder, T> factory) {
        return builder(factory).serialize(new IAttachmentSerializer<T>() {
            public T read(IAttachmentHolder holder, ValueInput input) {
                T value = Objects.requireNonNull(factory.apply(holder));
                value.deserialize(input);
                return value;
            }
            public boolean write(T value, ValueOutput output) {
                value.serialize(output);
                return true;
            }
        });
    }

    public static <T> Builder<T> builder(Supplier<T> factory) {
        Objects.requireNonNull(factory);
        return builder(holder -> factory.get());
    }

    public static <T> Builder<T> builder(Function<IAttachmentHolder, T> factory) {
        return new Builder<>(factory);
    }

    public IAttachmentSerializer<T> serializer() { return serializer; }
    public IAttachmentCopyHandler<T> copyHandler() { return copyHandler; }
    public boolean copiesOnDeath() { return copyOnDeath; }

    public static final class Builder<T> {
        private final Function<IAttachmentHolder, T> factory;
        private IAttachmentSerializer<T> serializer;
        private IAttachmentCopyHandler<T> copyHandler;
        private boolean copyOnDeath;
        private AttachmentSyncHandler<T> sync;

        public Builder<T> sync(AttachmentSyncHandler<T> handler) {
            sync = Objects.requireNonNull(handler);
            return this;
        }

        public Builder<T> sync(StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            return sync((holder, player) -> true, codec);
        }

        public Builder<T> sync(BiPredicate<IAttachmentHolder, IAttachmentHolder> filter,
                               StreamCodec<? super RegistryFriendlyByteBuf, T> codec) {
            Objects.requireNonNull(filter);
            Objects.requireNonNull(codec);
            return sync(new AttachmentSyncHandler<T>() {
                public boolean sendToPlayer(IAttachmentHolder holder, IAttachmentHolder player) {
                    return filter.test(holder, player);
                }
                public void write(RegistryFriendlyByteBuf buffer, T value, boolean initial) throws IOException {
                    codec.encode(buffer, value);
                }
                public T read(IAttachmentHolder holder, RegistryFriendlyByteBuf buffer, T previous) throws IOException {
                    return codec.decode(buffer);
                }
            });
        }

        private Builder(Function<IAttachmentHolder, T> factory) {
            this.factory = Objects.requireNonNull(factory);
        }

        public Builder<T> serialize(IAttachmentSerializer<T> serializer) {
            if (this.serializer != null) throw new IllegalStateException("Serializer already set");
            this.serializer = Objects.requireNonNull(serializer);
            return this;
        }

        public Builder<T> serialize(MapCodec<T> codec) {
            return serialize(codec, value -> true);
        }

        public Builder<T> serialize(MapCodec<T> codec, Predicate<? super T> shouldSerialize) {
            Objects.requireNonNull(codec);
            Objects.requireNonNull(shouldSerialize);
            return serialize(new IAttachmentSerializer<T>() {
                public T read(IAttachmentHolder holder, ValueInput input) {
                    return input.read(codec).orElseThrow(() -> new IllegalStateException("Invalid attachment data"));
                }

                public boolean write(T value, ValueOutput output) {
                    if (!shouldSerialize.test(value)) return false;
                    output.store(codec, value);
                    return true;
                }
            });
        }

        public Builder<T> copyOnDeath() {
            if (serializer == null) throw new IllegalStateException("copyOnDeath requires serialization");
            copyOnDeath = true;
            return this;
        }

        public Builder<T> copyHandler(IAttachmentCopyHandler<T> handler) {
            if (serializer == null) throw new IllegalStateException("copyHandler requires serialization");
            copyHandler = Objects.requireNonNull(handler);
            return this;
        }

        public AttachmentType<T> build() { return new AttachmentType<>(this); }
    }
}
