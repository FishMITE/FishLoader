package net.neoforged.neoforge.common;

import com.mojang.serialization.Codec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import java.util.Collection;
import java.util.Collections;
import java.util.concurrent.ConcurrentHashMap;

/** Interned action names. Mods should use namespaced names. */
public final class ItemAbility {
    private static final ConcurrentHashMap<String, ItemAbility> ACTIONS = new ConcurrentHashMap<>();
    public static final Codec<ItemAbility> CODEC = Codec.STRING.xmap(ItemAbility::get, ItemAbility::name);
    public static final StreamCodec<StreamCodec.IO, ItemAbility> STREAM_CODEC =
            ByteBufCodecs.STRING_UTF8.map(ItemAbility::get, ItemAbility::name);
    private final String name;

    private ItemAbility(String name) { this.name = name; }

    public static ItemAbility get(String name) {
        if (name.isBlank()) throw new IllegalArgumentException("Blank item ability");
        return ACTIONS.computeIfAbsent(name, ItemAbility::new);
    }

    public static Collection<ItemAbility> getActions() {
        return Collections.unmodifiableCollection(ACTIONS.values());
    }

    public String name() { return name; }
    @Override public String toString() { return "ItemAbility[" + name + "]"; }
}
