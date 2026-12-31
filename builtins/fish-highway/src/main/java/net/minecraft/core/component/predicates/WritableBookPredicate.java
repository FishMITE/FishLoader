package net.minecraft.core.component.predicates;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.advancements.predicates.*;
import net.minecraft.advancements.predicates.entity.*;
import net.minecraft.advancements.predicates.MinMaxBounds.*;
import net.minecraft.core.component.*;
import net.minecraft.world.item.component.*;

public record WritableBookPredicate(Optional<CollectionPredicate<String>> pages) implements SingleComponentItemPredicate<WritableBookContent> {
    public static final Codec<WritableBookPredicate> CODEC = PredicateCodecs.fields(RecordCodecBuilder.mapCodec(i -> i.group(
            CollectionPredicate.codec(Codec.STRING).optionalFieldOf("pages").forGetter(WritableBookPredicate::pages)
    ).apply(i, WritableBookPredicate::new)));

    @Override public DataComponentType<WritableBookContent> componentType() { return DataComponents.WRITABLE_BOOK_CONTENT; }

    public boolean matches(WritableBookContent value) {
        return (pages.isEmpty() || pages.get().test(value.pages().stream().map(net.minecraft.server.network.Filterable::raw).toList(), Objects::equals));
    }
}
