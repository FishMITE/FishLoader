package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.util.*;

/** Raw immutable levels. Missing world definitions must survive both persistence and synchronization. */
public record ItemEnchantments(Map<Identifier, Integer> levels) {
    public static final int LIMIT = 256;
    public static final ItemEnchantments EMPTY = new ItemEnchantments(Map.of());
    public static final Codec<ItemEnchantments> CODEC = Codec.unboundedMap(Identifier.CODEC, Codec.intRange(1, Short.MAX_VALUE))
            .validate(map -> map.size() <= LIMIT ? DataResult.success(map) : DataResult.error(() -> "Too many enchantments"))
            .xmap(ItemEnchantments::new, ItemEnchantments::levels);
    public static final StreamCodec<StreamCodec.IO, ItemEnchantments> STREAM_CODEC = StreamCodec.ofChecked((io, value) -> {
        ByteBufCodecs.IO_VAR_INT.encode(io, value.levels.size());
        for (var entry : value.levels.entrySet()) {
            Identifier.IO_CODEC.encode(io, entry.getKey());
            ByteBufCodecs.IO_VAR_INT.encode(io, entry.getValue());
        }
    }, io -> {
        int count = ByteBufCodecs.IO_VAR_INT.decode(io);
        if (count < 0 || count > LIMIT) throw new IOException("Invalid enchantment count " + count);
        var levels = new HashMap<Identifier, Integer>();
        for (int i = 0; i < count; i++) {
            var id = Identifier.IO_CODEC.decode(io);
            int level = ByteBufCodecs.IO_VAR_INT.decode(io);
            if (level < 1 || level > Short.MAX_VALUE || levels.put(id, level) != null)
                throw new IOException("Invalid or duplicate enchantment " + id);
        }
        return new ItemEnchantments(levels);
    });

    public ItemEnchantments {
        if (levels.size() > LIMIT || levels.values().stream().anyMatch(v -> v < 1 || v > Short.MAX_VALUE))
            throw new IllegalArgumentException("Invalid enchantment levels");
        levels = Collections.unmodifiableMap(new TreeMap<>(levels));
    }

    public int level(Identifier id) { return levels.getOrDefault(id, 0); }

    public ItemEnchantments with(Identifier id, int level) {
        var result = new TreeMap<>(levels);
        if (level == 0) result.remove(id);
        else result.put(id, level);
        return result.isEmpty() ? EMPTY : new ItemEnchantments(result);
    }
}
