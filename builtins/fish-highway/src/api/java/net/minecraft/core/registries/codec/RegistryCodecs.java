package net.minecraft.core.registries.codec;

import net.minecraft.core.HolderSet;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.holdersets.*;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.List;

public final class RegistryCodecs {
    private RegistryCodecs() {}

    public static <T> Codec<HolderSet<T>> homogeneousList(ResourceKey<? extends Registry<T>> key) {
        return RegistryFixedCodec.scoped(key, RegistryCodecs::holderSet);
    }

    private static <T> Codec<HolderSet<T>> holderSet(Registry<T> registry) {
        var nested = homogeneousList(registry.key());
        Codec<ICustomHolderSet<T>> custom = NeoForgeRegistries.HOLDER_SET_TYPES.byNameCodec()
                .dispatch("type", ICustomHolderSet::type, type -> type.makeCodec(registry, nested));
        return Codec.either(custom, simpleSet(registry)).flatXmap(
                either -> DataResult.success(either.map(set -> set, set -> set)),
                set -> {
                    if (set instanceof AnyHolderSet<T> any && any.registry() != registry
                            || set instanceof NotHolderSet<T> not && not.registry() != registry)
                        return DataResult.error(() -> "Foreign registry in holder set");
                    return DataResult.success(set instanceof ICustomHolderSet<T> object
                            ? Either.left(object) : Either.right(set));
                });
    }

    private static <T> Codec<HolderSet<T>> simpleSet(Registry<T> registry) {
        Codec<List<Identifier>> names = Codec.either(Identifier.CODEC, Identifier.CODEC.listOf()).xmap(
                either -> either.map(List::of, list -> list),
                list -> list.size() == 1 ? Either.left(list.getFirst()) : Either.right(list));
        Codec<List<Holder<T>>> entries = names.flatXmap(ids -> {
            var members = new ArrayList<Holder<T>>(ids.size());
            for (var id : ids) {
                var ref = registry.getHolder(id);
                if (ref.isEmpty()) {
                    return DataResult.error(() -> "[" + members.size() + "] Unknown " + id + " in " + registry.key());
                }
                members.add(ref.get());
            }
            return DataResult.success(members);
        }, members -> {
            var ids = new ArrayList<Identifier>(members.size());
            for (var member : members) {
                var key = member.unwrapKey().filter(k -> registry.getHolder(k).orElse(null) == member.getDelegate());
                if (key.isEmpty()) {
                    return DataResult.error(() -> "[" + ids.size() + "] Direct or foreign holder in " + registry.key());
                }
                ids.add(registry.resolve(key.get()).identifier());
            }
            return DataResult.success(ids);
        });
        return Codec.either(TagKey.hashedCodec(registry.key()), entries).flatXmap(
                either -> either.map(tag -> registry.getTag(tag).<DataResult<HolderSet<T>>>map(DataResult::success)
                                .orElseGet(() -> DataResult.error(() -> "Unknown tag " + tag)),
                        list -> DataResult.success(HolderSet.direct(list))),
                set -> {
                    if (set instanceof HolderSet.Named<T> named) {
                        if (!named.belongsTo(registry) || registry.getTag(named.key()).isEmpty()) {
                            return DataResult.error(() -> "Foreign tag set " + named.key());
                        }
                        return DataResult.success(Either.left(named.key()));
                    }
                    return DataResult.success(Either.right(set.contents()));
                });
    }
}
