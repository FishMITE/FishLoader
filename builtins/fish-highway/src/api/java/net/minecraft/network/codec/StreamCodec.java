package net.minecraft.network.codec;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;

/** A typed wire field. MITE streams propagate checked I/O failures to the packet reader. */
public interface StreamCodec<B, V> {
    V decode(B buffer) throws IOException;
    void encode(B buffer, V value) throws IOException;

    @FunctionalInterface
    interface Encoder<B, V> {
        void encode(B buffer, V value) throws IOException;
    }

    @FunctionalInterface
    interface Decoder<B, V> {
        V decode(B buffer) throws IOException;
    }

    static <B, V> StreamCodec<B, V> of(Encoder<B, V> encoder, Decoder<B, V> decoder) {
        return new StreamCodec<>() {
            public V decode(B buffer) throws IOException { return decoder.decode(buffer); }
            public void encode(B buffer, V value) throws IOException { encoder.encode(buffer, value); }
        };
    }

    default <U> StreamCodec<B, U> map(Function<? super V, ? extends U> read,
                                      Function<? super U, ? extends V> write) {
        return of((buffer, value) -> encode(buffer, write.apply(value)), buffer -> read.apply(decode(buffer)));
    }

    /** Adapter for the separate input and output interfaces of legacy packets. */
    record IO(DataInput input, DataOutput output) {
        public IO {
            if ((input == null) == (output == null)) throw new IllegalArgumentException("Expected one stream");
        }

        public static IO reading(DataInput input) { return new IO(Objects.requireNonNull(input), null); }
        public static IO writing(DataOutput output) { return new IO(null, Objects.requireNonNull(output)); }
    }

    static <V> StreamCodec<IO, V> ofIO(Encoder<DataOutput, V> encoder, Decoder<DataInput, V> decoder) {
        return of((io, value) -> {
            if (io.output == null) throw new IOException("Read-only packet stream");
            encoder.encode(io.output, value);
        }, io -> {
            if (io.input == null) throw new IOException("Write-only packet stream");
            return decoder.decode(io.input);
        });
    }
}
