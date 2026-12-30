package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

public record ResourceOrTagKeyArgument<T>(ResourceKey<? extends Registry<T>> registryKey)
        implements SerializableArgument<ResourceOrTagKeyArgument.Result<T>> {
    private static final Dynamic2CommandExceptionType ERROR_INVALID_REGISTRY =
            new Dynamic2CommandExceptionType((value, registry) -> TranslatableMessage.of(
                    "argument.resource.invalid_key_or_tag",
                    "'" + value + "' does not belong to registry '" + registry + "'",
                    value,
                    registry
            ));
    private static final List<String> EXAMPLES = List.of("foo", "foo:bar", "#foo:bar");

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final SerializableArgument.Type<ResourceOrTagKeyArgument<?>> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Identifier.CODEC.fieldOf("registry").forGetter(arg -> arg.registryKey().identifier())
            ).apply(i, id -> new ResourceOrTagKeyArgument(ResourceKey.createRegistryKey(id)))),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeUTF(arg.registryKey().identifier().toString()),
                    in -> new ResourceOrTagKeyArgument(ResourceKey.createRegistryKey(Identifier.parse(in.readUTF())))
            )
    );

    public sealed interface Result<T> extends Predicate<Holder<T>> permits ResourceResult, TagResult {
        Either<ResourceKey<T>, TagKey<T>> unwrap();

        String asPrintable();
    }

    public record ResourceResult<T>(ResourceKey<T> key) implements Result<T> {
        @Override
        public Either<ResourceKey<T>, TagKey<T>> unwrap() {
            return Either.left(this.key);
        }

        @Override
        public boolean test(Holder<T> holder) {
            return holder.unwrapKey().map(this.key::equals).orElse(false);
        }

        @Override
        public String asPrintable() {
            return this.key.identifier().toString();
        }
    }

    public record TagResult<T>(TagKey<T> key) implements Result<T> {
        @Override
        public Either<ResourceKey<T>, TagKey<T>> unwrap() {
            return Either.right(this.key);
        }

        @Override
        public boolean test(Holder<T> holder) {
            return holder.is(this.key);
        }

        @Override
        public String asPrintable() {
            return "#" + this.key.location();
        }
    }

    public static <T> ArgumentType<Result<T>> resourceOrTagKey(ResourceKey<? extends Registry<T>> registryKey) {
        return new ResourceOrTagKeyArgument<>(registryKey).toBrigadier();
    }

    @SuppressWarnings("unchecked")
    public static <T> Result<T> getResourceOrTagKey(
            CommandContext<?> context,
            String name,
            ResourceKey<? extends Registry<T>> expectedRegistry
    ) throws CommandSyntaxException {
        Result<?> result = context.getArgument(name, Result.class);
        boolean matches = switch (result) {
            case ResourceResult<?> res -> res.key().isFor(expectedRegistry);
            case TagResult<?> tag -> tag.key().registry().equals(expectedRegistry);
        };
        if (!matches) {
            throw ERROR_INVALID_REGISTRY.create(result.asPrintable(), expectedRegistry.identifier());
        }
        return (Result<T>) result;
    }

    @Override
    public Result<T> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '#') {
            reader.skip();
            Identifier tagId = IdentifierArgument.INSTANCE.parse(reader);
            return new TagResult<>(TagKey.create(this.registryKey, tagId));
        }
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        return new ResourceResult<>(ResourceKey.create(this.registryKey, id));
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        var registryOpt = context.getSource().registries().lookupRegistry(this.registryKey);
        if (registryOpt.isEmpty()) {
            return Suggestions.empty();
        }
        Registry<T> registry = registryOpt.get();
        String remaining = builder.getRemainingLowerCase();
        if (remaining.startsWith("#")) {
            String tagRemaining = remaining.substring(1);
            for (TagKey<T> tagKey : registry.listTagIds().toList()) {
                if (SuggestionContext.matchesIdentifier(tagRemaining, tagKey.location())) {
                    builder.suggest("#" + tagKey.location());
                }
            }
            return builder.buildFuture();
        }
        for (TagKey<T> tagKey : registry.listTagIds().toList()) {
            if (SuggestionContext.matchesIdentifier(remaining, tagKey.location())) {
                builder.suggest("#" + tagKey.location());
            }
        }
        context.getSource().suggestRegistryElements(registry, builder, v -> true);
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public SerializableArgument.Type<? extends SerializableArgument<Result<T>>> type() {
        return (SerializableArgument.Type) TYPE;
    }
}
