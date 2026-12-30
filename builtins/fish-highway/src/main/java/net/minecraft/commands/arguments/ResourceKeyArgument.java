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
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public record ResourceKeyArgument<T>(ResourceKey<? extends Registry<T>> registryKey)
        implements SerializableArgument<ResourceKey<T>> {
    private static final Dynamic2CommandExceptionType ERROR_INVALID_REGISTRY =
            new Dynamic2CommandExceptionType((id, registry) -> TranslatableMessage.of(
                    "argument.resource.invalid_key",
                    "Key '" + id + "' does not belong to registry '" + registry + "'",
                    id,
                    registry
            ));
    private static final List<String> EXAMPLES = List.of("foo", "foo:bar", "012");

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final SerializableArgument.Type<ResourceKeyArgument<?>> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Identifier.CODEC.fieldOf("registry").forGetter(arg -> arg.registryKey().identifier())
            ).apply(i, id -> new ResourceKeyArgument(ResourceKey.createRegistryKey(id)))),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeUTF(arg.registryKey().identifier().toString()),
                    in -> new ResourceKeyArgument(ResourceKey.createRegistryKey(Identifier.parse(in.readUTF())))
            )
    );

    public static <T> ArgumentType<ResourceKey<T>> key(ResourceKey<? extends Registry<T>> registryKey) {
        return new ResourceKeyArgument<>(registryKey).toBrigadier();
    }

    @SuppressWarnings("unchecked")
    public static <T> ResourceKey<T> getRegistryKey(
            CommandContext<?> context,
            String name,
            ResourceKey<? extends Registry<T>> expectedRegistry
    ) throws CommandSyntaxException {
        ResourceKey<?> key = context.getArgument(name, ResourceKey.class);
        if (!key.isFor(expectedRegistry)) {
            throw ERROR_INVALID_REGISTRY.create(key.identifier(), expectedRegistry.identifier());
        }
        return (ResourceKey<T>) key;
    }

    @Override
    public ResourceKey<T> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        return ResourceKey.create(this.registryKey, id);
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
    public SerializableArgument.Type<? extends SerializableArgument<ResourceKey<T>>> type() {
        return (SerializableArgument.Type) TYPE;
    }
}
