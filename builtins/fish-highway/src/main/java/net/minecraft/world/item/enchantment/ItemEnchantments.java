package net.minecraft.world.item.enchantment;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.Enchantment;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import java.io.IOException;
import java.util.*;
import java.util.function.Predicate;

/** Raw immutable levels. Missing world definitions must survive both persistence and synchronization. */
public record ItemEnchantments(Map<Identifier, Integer> levels) {
    public static final int LIMIT = 256;
    public static final ItemEnchantments EMPTY = new ItemEnchantments(Map.of());
    public static final Codec<ItemEnchantments> CODEC = Codec.unboundedMap(Identifier.CODEC, Codec.intRange(1, Short.MAX_VALUE))
            .validate(map -> map.size() <= LIMIT ? DataResult.success(map) : DataResult.error(() -> "Too many enchantments"))
            .xmap(ItemEnchantments::new, ItemEnchantments::levels);
    public static final StreamCodec<StreamCodec.IO, ItemEnchantments> STREAM_CODEC = StreamCodec.of((io, value) -> {
        ByteBufCodecs.VAR_INT.encode(io, value.levels.size());
        for (var entry : value.levels.entrySet()) {
            Identifier.STREAM_CODEC.encode(io, entry.getKey());
            ByteBufCodecs.VAR_INT.encode(io, entry.getValue());
        }
    }, io -> {
        int count = ByteBufCodecs.VAR_INT.decode(io);
        if (count < 0 || count > LIMIT) throw new IOException("Invalid enchantment count " + count);
        var levels = new HashMap<Identifier, Integer>();
        for (int i = 0; i < count; i++) {
            var id = Identifier.STREAM_CODEC.decode(io);
            int level = ByteBufCodecs.VAR_INT.decode(io);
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

    public int size() { return levels.size(); }

    public boolean isEmpty() { return levels.isEmpty(); }

    public int level(Identifier id) { return levels.getOrDefault(id, 0); }

    public ItemEnchantments with(Identifier id, int level) {
        var result = new TreeMap<>(levels);
        if (level == 0) result.remove(id);
        else result.put(id, level);
        return result.isEmpty() ? EMPTY : new ItemEnchantments(result);
    }

    public int getLevel(Holder<Enchantment> enchantment) {
        return enchantment.unwrapKey().map(key -> level(key.identifier())).orElse(0);
    }

    public static class Mutable {
        private final Object2IntOpenHashMap<Holder<Enchantment>> enchantments = new Object2IntOpenHashMap<>();

        // R196 also stores unresolved and datapack-only entries in this component.
        private final Map<Identifier, Integer> unresolved = new TreeMap<>();

        public Mutable(ItemEnchantments enchantments) {
            enchantments.levels().forEach((id, level) -> {
                var holder = BuiltInRegistries.ENCHANTMENT.get(id);
                if (holder.isPresent()) this.enchantments.put(holder.get(), level.intValue());
                else unresolved.put(id, level);
            });
        }

        public void set(Holder<Enchantment> enchantment, int level) {
            if (level <= 0) {
                this.enchantments.removeInt(enchantment);
            } else {
                this.enchantments.put(enchantment, Math.min(level, 255));
            }
        }

        public void upgrade(Holder<Enchantment> enchantment, int level) {
            if (level > 0) {
                this.enchantments.merge(enchantment, Math.min(level, 255), Integer::max);
            }
        }

        public void removeIf(Predicate<Holder<Enchantment>> predicate) {
            this.enchantments.keySet().removeIf(predicate);
        }

        public int getLevel(Holder<Enchantment> enchantment) {
            return this.enchantments.getOrDefault(enchantment, 0);
        }

        public Set<Holder<Enchantment>> keySet() {
            return this.enchantments.keySet();
        }

        public ItemEnchantments toImmutable() {
            var levels = new TreeMap<>(unresolved);
            enchantments.forEach((holder, level) -> levels.put(holder.unwrapKey().orElseThrow().identifier(), level));
            return new ItemEnchantments(levels);
        }
    }
}
