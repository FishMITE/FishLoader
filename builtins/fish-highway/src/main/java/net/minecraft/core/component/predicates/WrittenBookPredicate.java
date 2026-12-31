package net.minecraft.core.component.predicates;

import net.minecraft.network.chat.Component;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record WrittenBookPredicate(Optional<CollectionPredicate<Component>> pages,
        Optional<String> author,
        Optional<String> title,
        Ints generation,
        Optional<Boolean> resolved) implements SingleComponentItemPredicate<WrittenBookContent> {
    public static final Codec<WrittenBookPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Component.CODEC).optionalFieldOf("pages").forGetter(WrittenBookPredicate::pages),
            Codec.STRING.optionalFieldOf("author").forGetter(WrittenBookPredicate::author),
            Codec.STRING.optionalFieldOf("title").forGetter(WrittenBookPredicate::title),
            Ints.CODEC.optionalFieldOf("generation", Ints.ANY).forGetter(WrittenBookPredicate::generation),
            Codec.BOOL.optionalFieldOf("resolved").forGetter(WrittenBookPredicate::resolved)
    ).apply(i, WrittenBookPredicate::new)));

    @Override public DataComponentType<WrittenBookContent> componentType() { return DataComponents.WRITTEN_BOOK_CONTENT; }

    public boolean matches(WrittenBookContent value) {
        return (pages.isEmpty() || pages.get().test(value.pages().stream().map(net.minecraft.server.network.Filterable::raw).toList(), Objects::equals))
                && (author.isEmpty() || author.get().equals(value.author()))
                && (title.isEmpty() || title.get().equals(value.title().raw()))
                && generation.matches(value.generation())
                && (resolved.isEmpty() || resolved.get().equals(value.resolved()));
    }
}
