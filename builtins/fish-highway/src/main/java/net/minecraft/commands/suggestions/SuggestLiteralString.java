package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.network.codec.StreamCodec;

public record SuggestLiteralString(List<String> values) implements SerializableCustomSuggestion {
    public static final Type<SuggestLiteralString> TYPE = new Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.STRING.listOf().fieldOf("values").forGetter(SuggestLiteralString::values)
            ).apply(i, SuggestLiteralString::new)),
            StreamCodec.ofIO((out, v) -> {
                out.writeInt(v.values.size());
                for (String value : v.values) {
                    out.writeUTF(value);
                }
            }, in -> {
                int size = in.readInt();
                List<String> list = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    list.add(in.readUTF());
                }
                return new SuggestLiteralString(List.copyOf(list));
            })
    );

    public SuggestLiteralString {
        values = List.copyOf(values);
    }

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(this.values, builder);
    }

    @Override
    public Type<SuggestLiteralString> type() {
        return TYPE;
    }
}
