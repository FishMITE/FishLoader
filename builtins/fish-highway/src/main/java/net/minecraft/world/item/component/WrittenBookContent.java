package net.minecraft.world.item.component;

import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record WrittenBookContent(Filterable<String> title, String author, int generation, List<Filterable<Component>> pages, boolean resolved) {
    private static final Codec<Component> PAGE = Component.CODEC.validate(page -> valid(page)
            ? com.mojang.serialization.DataResult.success(page)
            : com.mojang.serialization.DataResult.error(() -> "Written page exceeds 32767 characters"));

    private static boolean valid(Component page) { return page.toString().length() <= 32767; }

    public static final Codec<WrittenBookContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Filterable.codec(Codec.string(0, 32)).fieldOf("title").forGetter(WrittenBookContent::title),
            Codec.STRING.fieldOf("author").forGetter(WrittenBookContent::author),
            Codec.intRange(0, 3).optionalFieldOf("generation", 0).forGetter(WrittenBookContent::generation),
            Filterable.codec(PAGE).listOf().optionalFieldOf("pages", List.of()).forGetter(WrittenBookContent::pages),
            Codec.BOOL.optionalFieldOf("resolved", false).forGetter(WrittenBookContent::resolved)
    ).apply(i, WrittenBookContent::new));

    public WrittenBookContent {
        pages = List.copyOf(pages);
        if (title.raw().length() > 32 || title.get(true).length() > 32
                || pages.stream().anyMatch(page -> !valid(page.raw()) || !valid(page.get(true))) || generation < 0 || generation > 3)
            throw new IllegalArgumentException("Invalid signed book");
    }
    public Optional<WrittenBookContent> tryCraftCopy() {
        return generation >= 2 ? Optional.empty() : Optional.of(new WrittenBookContent(title, author, generation + 1, pages, resolved));
    }
}
