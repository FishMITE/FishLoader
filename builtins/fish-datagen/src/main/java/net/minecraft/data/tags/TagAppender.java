package net.minecraft.data.tags;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagFile;
import net.minecraft.tags.TagKey;

public final class TagAppender<T> {
    private final TagKey<T> key;
    private final List<TagFile.TagEntry> entries = new ArrayList<>();
    private boolean replace;

    TagAppender(TagKey<T> key) { this.key = key; }

    public TagAppender<T> replace(boolean value) { replace = value; return this; }
    public TagAppender<T> add(Identifier id) { return entry(id, false, true); }
    public TagAppender<T> addOptional(Identifier id) { return entry(id, false, false); }
    public TagAppender<T> add(ResourceKey<T> value) {
        if (!value.isFor(key.registry())) throw new IllegalArgumentException("Foreign entry " + value);
        return add(value.identifier());
    }
    public TagAppender<T> addTag(TagKey<T> tag) { return nested(tag, true); }
    public TagAppender<T> addOptionalTag(TagKey<T> tag) { return nested(tag, false); }

    private TagAppender<T> nested(TagKey<T> tag, boolean required) {
        if (!tag.isFor(key.registry())) throw new IllegalArgumentException("Foreign tag " + tag);
        return entry(tag.identifier(), true, required);
    }

    private TagAppender<T> entry(Identifier id, boolean nested, boolean required) {
        entries.add(new TagFile.TagEntry(id, nested, required));
        return this;
    }

    TagFile build() { return new TagFile(entries, replace); }

    void copyTo(TagAppender<?> target, Function<Identifier, Identifier> items,
                Function<Identifier, Identifier> tags) {
        for (var entry : entries) {
            var mapped = (entry.nested() ? tags : items).apply(entry.id());
            if (mapped == null) {
                if (entry.required()) throw new IllegalArgumentException("No item mapping for " + entry.id() + " in " + key);
            } else target.entry(mapped, entry.nested(), entry.required());
        }
    }
}
