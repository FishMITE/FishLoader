package net.minecraft.network.codec;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.UnaryOperator;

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

    @FunctionalInterface
    interface CodecOperation<B, S, T> {
        StreamCodec<B, T> apply(StreamCodec<B, S> codec);
    }

    default <O> StreamCodec<B, O> apply(CodecOperation<B, V, O> operation) {
        return operation.apply(this);
    }

    @SuppressWarnings("unchecked")
    default <O extends B> StreamCodec<O, V> cast() {
        return (StreamCodec<O, V>) this;
    }

    static <B, V> StreamCodec<B, V> unit(V expectedValue) {
        return of((buf, value) -> {
            if (!Objects.equals(value, expectedValue)) {
                throw new IOException("Can't encode '" + value + "', expected '" + expectedValue + "'");
            }
        }, buf -> expectedValue);
    }

    static <B, V> StreamCodec<B, V> recursive(UnaryOperator<StreamCodec<B, V>> factory) {
        Objects.requireNonNull(factory);
        return new StreamCodec<>() {
            private volatile StreamCodec<B, V> delegate;

            private StreamCodec<B, V> get() {
                StreamCodec<B, V> current = delegate;
                if (current == null) {
                    synchronized (this) {
                        current = delegate;
                        if (current == null) {
                            current = Objects.requireNonNull(factory.apply(this));
                            delegate = current;
                        }
                    }
                }
                return current;
            }

            @Override
            public V decode(B buffer) throws IOException {
                return get().decode(buffer);
            }

            @Override
            public void encode(B buffer, V value) throws IOException {
                get().encode(buffer, value);
            }
        };
    }

    default <U> StreamCodec<B, U> dispatch(
            Function<? super U, ? extends V> type,
            Function<? super V, ? extends StreamCodec<? super B, ? extends U>> codec) {
        Objects.requireNonNull(type);
        Objects.requireNonNull(codec);
        return new StreamCodec<>() {
            @Override
            @SuppressWarnings("unchecked")
            public void encode(B buffer, U value) throws IOException {
                V key = type.apply(value);
                StreamCodec<? super B, U> sub = (StreamCodec<? super B, U>) codec.apply(key);
                if (sub == null) {
                    throw new IOException("Unknown dispatch key: " + key);
                }
                StreamCodec.this.encode(buffer, key);
                sub.encode(buffer, value);
            }

            @Override
            public U decode(B buffer) throws IOException {
                V key = StreamCodec.this.decode(buffer);
                StreamCodec<? super B, ? extends U> sub = codec.apply(key);
                if (sub == null) {
                    throw new IOException("Unknown dispatch key: " + key);
                }
                return sub.decode(buffer);
            }
        };
    }


    @FunctionalInterface
    interface MemberEncoder<B, V> {
        void encode(V value, B buffer) throws IOException;
    }

    static <B, V> StreamCodec<B, V> ofMember(MemberEncoder<B, V> writer, Decoder<B, V> reader) {
        return of((buf, value) -> writer.encode(value, buf), reader);
    }

    static <B, V, T1> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            Function<T1, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
        }, buf -> make.apply(c1.decode(buf)));
    }

    static <B, V, T1, T2> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            java.util.function.BiFunction<T1, T2, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf)));
    }

    interface Constructor3<T1, T2, T3, V> { V apply(T1 v1, T2 v2, T3 v3); }

    static <B, V, T1, T2, T3> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            Constructor3<T1, T2, T3, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf)));
    }

    interface Constructor4<T1, T2, T3, T4, V> { V apply(T1 v1, T2 v2, T3 v3, T4 v4); }

    static <B, V, T1, T2, T3, T4> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            Constructor4<T1, T2, T3, T4, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf)));
    }

    interface Constructor5<T1, T2, T3, T4, T5, V> { V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5); }

    static <B, V, T1, T2, T3, T4, T5> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            Constructor5<T1, T2, T3, T4, T5, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf)));
    }

    interface Constructor6<T1, T2, T3, T4, T5, T6, V> { V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6); }

    static <B, V, T1, T2, T3, T4, T5, T6> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            Constructor6<T1, T2, T3, T4, T5, T6, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf), c6.decode(buf)));
    }

    interface Constructor7<T1, T2, T3, T4, T5, T6, T7, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            Constructor7<T1, T2, T3, T4, T5, T6, T7, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf)));
    }

    interface Constructor8<T1, T2, T3, T4, T5, T6, T7, T8, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7, T8> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            Constructor8<T1, T2, T3, T4, T5, T6, T7, T8, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
            c8.encode(buf, get8.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf), c8.decode(buf)));
    }

    interface Constructor9<T1, T2, T3, T4, T5, T6, T7, T8, T9, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8, T9 v9);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            Constructor9<T1, T2, T3, T4, T5, T6, T7, T8, T9, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
            c8.encode(buf, get8.apply(value));
            c9.encode(buf, get9.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf), c8.decode(buf), c9.decode(buf)));
    }

    interface Constructor10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8, T9 v9, T10 v10);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            Constructor10<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
            c8.encode(buf, get8.apply(value));
            c9.encode(buf, get9.apply(value));
            c10.encode(buf, get10.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf), c8.decode(buf), c9.decode(buf), c10.decode(buf)));
    }

    interface Constructor11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8, T9 v9, T10 v10, T11 v11);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            StreamCodec<? super B, T11> c11, Function<V, T11> get11,
            Constructor11<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
            c8.encode(buf, get8.apply(value));
            c9.encode(buf, get9.apply(value));
            c10.encode(buf, get10.apply(value));
            c11.encode(buf, get11.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf), c8.decode(buf), c9.decode(buf), c10.decode(buf), c11.decode(buf)));
    }

    interface Constructor12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, V> {
        V apply(T1 v1, T2 v2, T3 v3, T4 v4, T5 v5, T6 v6, T7 v7, T8 v8, T9 v9, T10 v10, T11 v11, T12 v12);
    }

    static <B, V, T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12> StreamCodec<B, V> composite(
            StreamCodec<? super B, T1> c1, Function<V, T1> get1,
            StreamCodec<? super B, T2> c2, Function<V, T2> get2,
            StreamCodec<? super B, T3> c3, Function<V, T3> get3,
            StreamCodec<? super B, T4> c4, Function<V, T4> get4,
            StreamCodec<? super B, T5> c5, Function<V, T5> get5,
            StreamCodec<? super B, T6> c6, Function<V, T6> get6,
            StreamCodec<? super B, T7> c7, Function<V, T7> get7,
            StreamCodec<? super B, T8> c8, Function<V, T8> get8,
            StreamCodec<? super B, T9> c9, Function<V, T9> get9,
            StreamCodec<? super B, T10> c10, Function<V, T10> get10,
            StreamCodec<? super B, T11> c11, Function<V, T11> get11,
            StreamCodec<? super B, T12> c12, Function<V, T12> get12,
            Constructor12<T1, T2, T3, T4, T5, T6, T7, T8, T9, T10, T11, T12, V> make) {
        return of((buf, value) -> {
            c1.encode(buf, get1.apply(value));
            c2.encode(buf, get2.apply(value));
            c3.encode(buf, get3.apply(value));
            c4.encode(buf, get4.apply(value));
            c5.encode(buf, get5.apply(value));
            c6.encode(buf, get6.apply(value));
            c7.encode(buf, get7.apply(value));
            c8.encode(buf, get8.apply(value));
            c9.encode(buf, get9.apply(value));
            c10.encode(buf, get10.apply(value));
            c11.encode(buf, get11.apply(value));
            c12.encode(buf, get12.apply(value));
        }, buf -> make.apply(c1.decode(buf), c2.decode(buf), c3.decode(buf), c4.decode(buf), c5.decode(buf),
                c6.decode(buf), c7.decode(buf), c8.decode(buf), c9.decode(buf), c10.decode(buf), c11.decode(buf),
                c12.decode(buf)));
    }

    /** Adapter for the separate input and output interfaces of legacy packets. */
    class IO {
        private final DataInput input;
        private final DataOutput output;

        public DataInput input() { return input; }
        public DataOutput output() { return output; }

        public IO(DataInput input, DataOutput output) {
            this.input = input;
            this.output = output;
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
