package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record WrittenBookContent(String title, String author, int generation, List<String> pages, boolean resolved) {
    public static final Codec<WrittenBookContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, 16).fieldOf("title").forGetter(WrittenBookContent::title),
            Codec.string(0, 64).fieldOf("author").forGetter(WrittenBookContent::author),
            Codec.intRange(0, 3).optionalFieldOf("generation", 0).forGetter(WrittenBookContent::generation),
            Codec.string(0, 256).listOf(0, 100).fieldOf("pages").forGetter(WrittenBookContent::pages),
            Codec.BOOL.optionalFieldOf("resolved", false).forGetter(WrittenBookContent::resolved)
    ).apply(i, WrittenBookContent::new));

    public WrittenBookContent {
        pages = new WritableBookContent(pages).pages();
        if (title.length() > 16 || author.length() > 64 || generation < 0 || generation > 3)
            throw new IllegalArgumentException("Invalid signed book");
    }
    public Optional<WrittenBookContent> tryCraftCopy() {
        return generation >= 2 ? Optional.empty() : Optional.of(new WrittenBookContent(title, author, generation + 1, pages, resolved));
    }
}
