package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import java.util.*;
import net.minecraft.resources.Identifier;
import java.util.function.Function;

public final class InlineTypes<T> {
    private final String label;
    private final String discriminator;
    private final Set<String> builtins;
    private final Function<T,MapCodec<? extends T>> key;

    public InlineTypes(String label, Set<String> builtins, Function<T,MapCodec<? extends T>> key) {
        this(label,builtins,key,"type");
    }

    public InlineTypes(String label, Set<String> builtins, Function<T,MapCodec<? extends T>> key, String discriminator) {
        this.discriminator = discriminator;
        this.label = label;
        this.builtins = builtins;
        this.key = key;
    }

    private final Map<String,MapCodec<? extends T>> byName = new HashMap<>();
    private final Map<MapCodec<? extends T>,String> names = new IdentityHashMap<>();
    private Codec<T> frozen;

    public synchronized void register(Identifier id, MapCodec<? extends T> codec) {
        if (frozen != null) throw new IllegalStateException(label+" types frozen: "+id);
        String name = id.toString();
        Objects.requireNonNull(codec);
        if (builtins.contains(name) || byName.containsKey(name))
            throw new IllegalArgumentException("Duplicate "+label+" "+name);
        if (names.containsKey(codec))
            throw new IllegalArgumentException("Codec already registered as "+names.get(codec));
        byName.put(name,codec);
        names.put(codec,name);
    }

    public synchronized boolean supports(Identifier id) {
        String name = id.toString();
        return builtins.contains(name) || byName.containsKey(name);
    }

    public synchronized Codec<T> freeze() {
        if (frozen == null) {
            Codec<MapCodec<? extends T>> types = Codec.STRING.flatXmap(
                    name -> Optional.ofNullable(byName.get(name)).map(DataResult::success)
                            .orElseGet(() -> DataResult.error(() -> "Unknown "+label+" "+name)),
                    codec -> Optional.ofNullable(names.get(codec)).map(DataResult::success)
                            .orElseGet(() -> DataResult.error(() -> "Unregistered "+label+" codec "+codec)));
            frozen = types.dispatch(discriminator,key,codec -> codec);
        }
        return frozen;
    }
}
