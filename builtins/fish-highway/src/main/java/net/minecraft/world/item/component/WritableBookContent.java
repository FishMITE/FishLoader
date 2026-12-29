package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record WritableBookContent(List<String> pages) {
    public static final Codec<WritableBookContent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.string(0, 256).listOf(0, 100).fieldOf("pages").forGetter(WritableBookContent::pages)
    ).apply(i, WritableBookContent::new));

    public WritableBookContent {
        pages = List.copyOf(pages);
        if (pages.size() > 100 || pages.stream().anyMatch(s -> s.length() > 256))
            throw new IllegalArgumentException("Invalid editable book");
    }
}
