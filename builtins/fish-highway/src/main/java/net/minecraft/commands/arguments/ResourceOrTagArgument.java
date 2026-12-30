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
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;

public record ResourceOrTagArgument<T>(ResourceKey<? extends Registry<T>> registryKey)
        implements SerializableArgument<ResourceOrTagArgument.Result<T>> {
    private static final Dynamic2CommandExceptionType ERROR_UNKNOWN_TAG =
            new Dynamic2CommandExceptionType((id, registry) -> TranslatableMessage.of(
                    "argument.resource_tag.not_found",
                    "Unknown tag '#" + id + "' for registry '" + registry + "'",
                    id,
                    registry
            ));
    private static final Dynamic2CommandExceptionType ERROR_UNKNOWN_RESOURCE =
            new Dynamic2CommandExceptionType((id, registry) -> TranslatableMessage.of(
                    "argument.resource.not_found",
                    "Unknown element '" + id + "' for registry '" + registry + "'",
                    id,
                    registry
            ));
    private static final List<String> EXAMPLES = List.of("foo", "foo:bar", "#foo:bar");

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final SerializableArgument.Type<ResourceOrTagArgument<?>> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Identifier.CODEC.fieldOf("registry").forGetter(arg -> arg.registryKey().identifier())
            ).apply(i, id -> new ResourceOrTagArgument(ResourceKey.createRegistryKey(id)))),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeUTF(arg.registryKey().identifier().toString()),
                    in -> new ResourceOrTagArgument(ResourceKey.createRegistryKey(Identifier.parse(in.readUTF())))
            )
    );

    public sealed interface Result<T> extends Predicate<Holder<T>> permits ResourceResult, TagResult {
        Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap();

        String asPrintable();
    }

    public record ResourceResult<T>(Holder.Reference<T> value) implements Result<T> {
        @Override
        public Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap() {
            return Either.left(this.value);
        }

        @Override
        public boolean test(Holder<T> holder) {
            return holder.equals(this.value);
        }

        @Override
        public String asPrintable() {
            return this.value.key().identifier().toString();
        }
    }

    public record TagResult<T>(HolderSet.Named<T> tag) implements Result<T> {
        @Override
        public Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap() {
            return Either.right(this.tag);
        }

        @Override
        public boolean test(Holder<T> holder) {
            return this.tag.contains(holder);
        }

        @Override
        public String asPrintable() {
            return "#" + this.tag.key().identifier();
        }
    }

    public static <T> ArgumentType<Result<T>> resourceOrTag(ResourceKey<? extends Registry<T>> registryKey) {
        return new ResourceOrTagArgument<>(registryKey).toBrigadier();
    }

    @SuppressWarnings("unchecked")
    public static <T> Result<T> getResourceOrTag(CommandContext<?> context, String name) {
        return context.getArgument(name, Result.class);
    }

    @Override
    public Result<T> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        int start = reader.getCursor();
        var registryOpt = context.registries().lookupRegistry(this.registryKey);
        if (reader.canRead() && reader.peek() == '#') {
            reader.skip();
            Identifier tagId = IdentifierArgument.INSTANCE.parse(reader);
            if (registryOpt.isPresent()) {
                TagKey<T> key = TagKey.create(this.registryKey, tagId);
                var named = registryOpt.get().getTag(key);
                if (named.isPresent()) {
                    return new TagResult<>(named.get());
                }
            }
            reader.setCursor(start);
            throw ERROR_UNKNOWN_TAG.createWithContext(reader, tagId, this.registryKey.identifier());
        }
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        if (registryOpt.isPresent()) {
            var holder = registryOpt.get().getHolder(id);
            if (holder.isPresent()) {
                return new ResourceResult<>(holder.get());
            }
        }
        reader.setCursor(start);
        throw ERROR_UNKNOWN_RESOURCE.createWithContext(reader, id, this.registryKey.identifier());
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
            for (TagKey<T> tagKey : registry.getTagNames()) {
                if (SuggestionContext.matchesIdentifier(tagRemaining, tagKey.identifier())) {
                    builder.suggest("#" + tagKey.identifier());
                }
            }
            return builder.buildFuture();
        }
        for (TagKey<T> tagKey : registry.getTagNames()) {
            if (SuggestionContext.matchesIdentifier(remaining, tagKey.identifier())) {
                builder.suggest("#" + tagKey.identifier());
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
