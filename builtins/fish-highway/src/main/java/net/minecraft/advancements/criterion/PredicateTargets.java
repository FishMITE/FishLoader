package net.minecraft.advancements.criterion;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;

/** Headless-safe holder set representation: single ID, list of IDs, or #tag. */
public record PredicateTargets(List<Identifier> ids, Optional<Identifier> tag) {
    public static final PredicateTargets EMPTY = new PredicateTargets(List.of(), Optional.empty());

    public PredicateTargets {
        ids = List.copyOf(ids);
        if (tag.isPresent() && !ids.isEmpty()) throw new IllegalArgumentException("Expected ids or a tag, not both");
    }

    public static final Codec<PredicateTargets> CODEC = Codec.either(Codec.STRING, Identifier.CODEC.listOf()).xmap(
            e -> e.map(PredicateTargets::parse, PredicateTargets::ofIds),
            t -> t.tag.isPresent() ? Either.left("#" + t.tag.get())
                    : t.ids.size() == 1 ? Either.left(t.ids.getFirst().toString()) : Either.right(t.ids)
    );

    public static PredicateTargets parse(String s) {
        if (s.startsWith("#")) return ofTag(Identifier.parse(s.substring(1)));
        return ofId(Identifier.parse(s));
    }

    public static PredicateTargets ofId(Identifier id) { return new PredicateTargets(List.of(Objects.requireNonNull(id)), Optional.empty()); }
    public static PredicateTargets ofIds(Identifier... ids) { return new PredicateTargets(List.of(ids), Optional.empty()); }
    public static PredicateTargets ofIds(Collection<Identifier> ids) { return new PredicateTargets(List.copyOf(ids), Optional.empty()); }
    public static PredicateTargets ofTag(Identifier tag) { return new PredicateTargets(List.of(), Optional.of(Objects.requireNonNull(tag))); }
    public static PredicateTargets ofTag(TagKey<?> tag) { return ofTag(tag.identifier()); }

    public boolean isEmpty() { return tag.isEmpty() && ids.isEmpty(); }

    public <T> boolean matches(Registry<T> registry, Identifier id) {
        if (id == null) return false;
        if (tag.isPresent()) {
            return registry.getHolder(id).map(h -> h.is(TagKey.create(registry.key(), tag.get()))).orElse(false);
        }
        return ids.contains(id);
    }

    public boolean matchesId(Identifier id) {
        return id != null && tag.isEmpty() && ids.contains(id);
    }
}
