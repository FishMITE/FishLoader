package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.server.network.Filterable;

public record WritableBookContent(List<Filterable<String>> pages) {
    public static final Codec<WritableBookContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Filterable.codec(Codec.string(0, 1024)).listOf(0, 100).optionalFieldOf("pages", List.of()).forGetter(WritableBookContent::pages)
    ).apply(i, WritableBookContent::new));

    public WritableBookContent {
        pages = List.copyOf(pages);
        if (pages.size() > 100 || pages.stream().anyMatch(s -> s.raw().length() > 1024 || s.get(true).length() > 1024))
            throw new IllegalArgumentException("Invalid editable book");
    }
}
