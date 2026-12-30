package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public record ResourceArgument<T>(ResourceKey<? extends Registry<T>> registryKey) implements SerializableArgument<Holder.Reference<T>> {
    private static final Dynamic2CommandExceptionType ERROR_UNKNOWN_RESOURCE =
            new Dynamic2CommandExceptionType((id, registry) -> TranslatableMessage.of(
                    "argument.resource.not_found",
                    "Unknown element '" + id + "' for registry '" + registry + "'",
                    id,
                    registry
            ));
    private static final List<String> EXAMPLES = List.of("foo", "foo:bar", "012");

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final SerializableArgument.Type<ResourceArgument<?>> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Identifier.CODEC.fieldOf("registry").forGetter(arg -> arg.registryKey().identifier())
            ).apply(i, id -> new ResourceArgument(ResourceKey.createRegistryKey(id)))),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeUTF(arg.registryKey().identifier().toString()),
                    in -> new ResourceArgument(ResourceKey.createRegistryKey(Identifier.parse(in.readUTF())))
            )
    );

    public static <T> ArgumentType<Holder.Reference<T>> resource(ResourceKey<? extends Registry<T>> registryKey) {
        return new ResourceArgument<>(registryKey).toBrigadier();
    }

    @SuppressWarnings("unchecked")
    public static <T> Holder.Reference<T> getResource(CommandContext<?> context, String name, ResourceKey<? extends Registry<T>> expectedRegistry)
            throws CommandSyntaxException {
        Holder.Reference<?> holder = context.getArgument(name, Holder.Reference.class);
        if (!holder.key().isFor(expectedRegistry)) {
            throw ERROR_UNKNOWN_RESOURCE.create(holder.key().identifier(), expectedRegistry.identifier());
        }
        return (Holder.Reference<T>) holder;
    }

    @Override
    public Holder.Reference<T> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        int start = reader.getCursor();
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        var registryOpt = context.registries().lookupRegistry(this.registryKey);
        if (registryOpt.isPresent()) {
            var holder = registryOpt.get().getHolder(id);
            if (holder.isPresent()) {
                return holder.get();
            }
        }
        reader.setCursor(start);
        throw ERROR_UNKNOWN_RESOURCE.createWithContext(reader, id, this.registryKey.identifier());
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return context.getSource().suggestRegistryElements(context, this.registryKey, builder, value -> true);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public SerializableArgument.Type<? extends SerializableArgument<Holder.Reference<T>>> type() {
        return (SerializableArgument.Type) TYPE;
    }
}
