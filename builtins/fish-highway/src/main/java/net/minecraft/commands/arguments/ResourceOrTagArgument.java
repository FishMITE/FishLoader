package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.Dynamic3CommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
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

public class ResourceOrTagArgument implements SerializableArgument<ResourceOrTagArgument.Result<?>> {
    private static final MapCodec<ResourceOrTagArgument> MAP_CODEC = RecordCodecBuilder.mapCodec(
        i -> i.group(ResourceKey.REGISTRY_CODEC.fieldOf("registry").forGetter(o -> o.registryKey)).apply(i, ResourceOrTagArgument::new)
    );
    private static final StreamCodec<StreamCodec.IO, ResourceOrTagArgument> STREAM_CODEC =
        Identifier.IO_CODEC.map(id -> new ResourceOrTagArgument(ResourceKey.createRegistryKey(id)), arg -> arg.registryKey.identifier());
    private static final Dynamic2CommandExceptionType ERROR_UNKNOWN_RESOURCE =
        new Dynamic2CommandExceptionType((id, registry) -> TranslatableMessage.of("argument.resource.not_found",
                "Unknown element '" + id + "' in " + registry, id, registry));
    private static final Dynamic3CommandExceptionType ERROR_INVALID_RESOURCE_TYPE =
        new Dynamic3CommandExceptionType((id, actual, expected) -> TranslatableMessage.of("argument.resource.invalid_type",
                "Element " + id + " belongs to " + actual + ", expected " + expected, id, actual, expected));
    public static final SerializableArgument.Type<ResourceOrTagArgument> TYPE = new SerializableArgument.Type<>(MAP_CODEC, STREAM_CODEC);
    private static final Collection<String> EXAMPLES = List.of("foo", "foo:bar", "012", "#skeletons", "#minecraft:skeletons");
    private static final Dynamic2CommandExceptionType ERROR_UNKNOWN_TAG = new Dynamic2CommandExceptionType(
        (id, registry) -> TranslatableMessage.of("argument.resource_tag.not_found",
                "Unknown tag #" + id + " in " + registry, id, registry)
    );
    private static final Dynamic3CommandExceptionType ERROR_INVALID_TAG_TYPE = new Dynamic3CommandExceptionType(
        (id, actualRegistry, expectedRegistry) -> TranslatableMessage.of("argument.resource_tag.invalid_type",
                "Tag #" + id + " belongs to " + actualRegistry + ", expected " + expectedRegistry, id, actualRegistry, expectedRegistry)
    );
    private final ResourceKey<? extends Registry<?>> registryKey;

    public ResourceOrTagArgument(ResourceKey<? extends Registry<?>> registryKey) {
        this.registryKey = registryKey;
    }

    @Override
    public SerializableArgument.Type<ResourceOrTagArgument> type() {
        return TYPE;
    }

    public static ArgumentType<ResourceOrTagArgument.Result<?>> resourceOrTag(ResourceKey<? extends Registry<?>> key) {
        return new ResourceOrTagArgument(key).toBrigadier();
    }

    public static <T> ResourceOrTagArgument.Result<T> getResourceOrTag(CommandContext<?> context, String name, ResourceKey<Registry<T>> registryKey) throws CommandSyntaxException {
        ResourceOrTagArgument.Result<?> argument = context.getArgument(name, ResourceOrTagArgument.Result.class);
        Optional<ResourceOrTagArgument.Result<T>> value = argument.cast(registryKey);
        return value.orElseThrow(() -> argument.unwrap().map(element -> {
            ResourceKey<?> elementKey = element.key();
            return ERROR_INVALID_RESOURCE_TYPE.create(elementKey.identifier(), elementKey.registry(), registryKey.identifier());
        }, tag -> {
            TagKey<?> tagKey = tag.key();
            return ERROR_INVALID_TAG_TYPE.create(tagKey.location(), tagKey.registry(), registryKey.identifier());
        }));
    }

    public ResourceOrTagArgument.Result<?> parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        if (reader.canRead() && reader.peek() == '#') {
            int cursor = reader.getCursor();

            try {
                reader.skip();
                Identifier tagId = IdentifierArgument.INSTANCE.parse(reader);
                HolderSet.Named<?> holderSet = context.registries()
                    .get(TagKey.create(this.registryKey, tagId))
                    .orElseThrow(() -> ERROR_UNKNOWN_TAG.createWithContext(reader, tagId, this.registryKey.identifier()));
                return new ResourceOrTagArgument.TagResult<>(holderSet);
            } catch (CommandSyntaxException e) {
                reader.setCursor(cursor);
                throw e;
            }
        } else {
            Identifier resourceId = IdentifierArgument.INSTANCE.parse(reader);
            Holder.Reference<?> holder = context.registries()
                .get(ResourceKey.create(this.registryKey, resourceId))
                .orElseThrow(() -> ERROR_UNKNOWN_RESOURCE.createWithContext(reader, resourceId, this.registryKey.identifier()));
            return new ResourceOrTagArgument.ResourceResult<>(holder);
        }
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        var lookup = context.getSource().registries().lookup(this.registryKey);
        if (lookup.isEmpty()) return Suggestions.empty();
        var prefix = builder.getRemainingLowerCase();
        var tagPrefix = prefix.startsWith("#") ? prefix.substring(1) : prefix;
        lookup.get().listTagIds().map(TagKey::location).filter(id -> SuggestionContext.matchesIdentifier(tagPrefix, id))
                .forEach(id -> builder.suggest("#" + id));
        if (!prefix.startsWith("#")) lookup.get().listElementIds().map(ResourceKey::identifier)
                .filter(id -> SuggestionContext.matchesIdentifier(prefix, id)).forEach(id -> builder.suggest(id.toString()));
        return builder.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    private record ResourceResult<T>(Holder.Reference<T> value) implements ResourceOrTagArgument.Result<T> {
        @Override
        public Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap() {
            return Either.left(this.value);
        }

        @Override
        public <E> Optional<ResourceOrTagArgument.Result<E>> cast(ResourceKey<? extends Registry<E>> registryKey) {
            return this.value.key().isFor(registryKey) ? Optional.of((ResourceOrTagArgument.Result<E>)this) : Optional.empty();
        }

        public boolean test(Holder<T> holder) {
            return holder.equals(this.value);
        }

        @Override
        public String asPrintable() {
            return this.value.key().identifier().toString();
        }
    }

    public interface Result<T> extends Predicate<Holder<T>> {
        Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap();

        <E> Optional<ResourceOrTagArgument.Result<E>> cast(final ResourceKey<? extends Registry<E>> registryKey);

        String asPrintable();
    }

    private record TagResult<T>(HolderSet.Named<T> tag) implements ResourceOrTagArgument.Result<T> {
        @Override
        public Either<Holder.Reference<T>, HolderSet.Named<T>> unwrap() {
            return Either.right(this.tag);
        }

        @Override
        public <E> Optional<ResourceOrTagArgument.Result<E>> cast(ResourceKey<? extends Registry<E>> registryKey) {
            return this.tag.key().isFor(registryKey) ? Optional.of((ResourceOrTagArgument.Result<E>)this) : Optional.empty();
        }

        public boolean test(Holder<T> holder) {
            return this.tag.contains(holder);
        }

        @Override
        public String asPrintable() {
            return "#" + this.tag.key().location();
        }
    }
}
