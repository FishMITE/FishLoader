package net.minecraft.tags;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.datafixers.util.Pair;
import net.minecraft.resources.Identifier;

import java.util.List;

/** Unresolved names only. A later pack may replace a definition before references are checked. */
public record TagFile(List<TagEntry> values, boolean replace) {
    public TagFile { values = List.copyOf(values); }

    public record TagEntry(Identifier id, boolean nested, boolean required) {
        public TagEntry {
            if (id.getPath().isEmpty()) throw new IllegalArgumentException("Empty tag entry " + id);
        }

        private static final Codec<TagEntry> NAME = Codec.STRING.comapFlatMap(name -> {
            boolean nested = name.startsWith("#");
            var id = Identifier.tryParse(nested ? name.substring(1) : name);
            return id == null || id.getPath().isEmpty()
                    ? DataResult.error(() -> "Invalid reference " + name)
                    : DataResult.success(new TagEntry(id, nested, true));
        }, entry -> (entry.nested ? "#" : "") + entry.id);

        private static final Codec<TagEntry> OBJECT = Codec.mapPair(
                NAME.fieldOf("id"), Codec.BOOL.optionalFieldOf("required", true)).codec().xmap(
                pair -> new TagEntry(pair.getFirst().id, pair.getFirst().nested, pair.getSecond()),
                entry -> Pair.of(entry, entry.required));

        public static final Codec<TagEntry> CODEC = Codec.either(NAME, OBJECT).xmap(
                either -> either.map(entry -> entry, entry -> entry),
                entry -> entry.required ? Either.left(entry) : Either.right(entry));
    }

    public static final Codec<TagFile> CODEC = Codec.mapPair(
            TagEntry.CODEC.listOf().fieldOf("values"), Codec.BOOL.optionalFieldOf("replace", false)).codec().xmap(
            pair -> new TagFile(pair.getFirst(), pair.getSecond()), file -> Pair.of(file.values, file.replace));
}
