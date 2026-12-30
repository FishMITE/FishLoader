package net.minecraft.core;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.Arrays;
import java.util.UUID;
import java.util.function.Function;
import net.minecraft.network.codec.StreamCodec;

/** UUID binary and codec utilities aligned with Minecraft 26.4. */
public final class UUIDUtil {
    public static final StreamCodec<StreamCodec.IO, UUID> STREAM_CODEC = StreamCodec.ofIO(
            (out, uuid) -> {
                out.writeLong(uuid.getMostSignificantBits());
                out.writeLong(uuid.getLeastSignificantBits());
            },
            in -> new UUID(in.readLong(), in.readLong()));

    public static final Codec<UUID> CODEC = Codec.INT_STREAM.comapFlatMap(
            stream -> {
                int[] bits = stream.limit(5).toArray();
                if (bits.length != 4) {
                    return DataResult.error(() -> "UUID array must have length 4, got " + bits.length);
                }
                return DataResult.success(uuidFromIntArray(bits));
            },
            uuid -> Arrays.stream(uuidToIntArray(uuid)));

    public static final Codec<UUID> STRING_CODEC = Codec.STRING.comapFlatMap(value -> {
        try {
            UUID parsed = UUID.fromString(value);
            if (!parsed.toString().equals(value)) {
                return DataResult.error(() -> "Non-canonical UUID: " + value);
            }
            return DataResult.success(parsed);
        } catch (IllegalArgumentException ex) {
            return DataResult.error(() -> "Invalid UUID " + value + ": " + ex.getMessage());
        }
    }, UUID::toString);

    public static final Codec<UUID> LENIENT_CODEC = Codec.either(CODEC, STRING_CODEC)
            .xmap(e -> e.map(Function.identity(), Function.identity()), Either::left);

    private UUIDUtil() {}

    public static UUID uuidFromIntArray(int[] bits) {
        if (bits == null || bits.length != 4) {
            throw new IllegalArgumentException("UUID int array must have length 4");
        }
        return new UUID(
                (long) bits[0] << 32 | ((long) bits[1] & 0xFFFFFFFFL),
                (long) bits[2] << 32 | ((long) bits[3] & 0xFFFFFFFFL));
    }

    public static int[] uuidToIntArray(UUID uuid) {
        long msb = uuid.getMostSignificantBits();
        long lsb = uuid.getLeastSignificantBits();
        return new int[]{
                (int) (msb >> 32),
                (int) msb,
                (int) (lsb >> 32),
                (int) lsb
        };
    }
}
