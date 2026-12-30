package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.annotation.Nullable;
import net.minecraft.Entity;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.ParseContext;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;

public interface SuggestionContext extends ParseContext {
    Collection<String> onlinePlayerNames();

    default Collection<String> customTabSuggestions() {
        return this.onlinePlayerNames();
    }

    default Collection<String> allTeams() {
        return Collections.emptyList();
    }

    default Collection<String> objectiveNames() {
        return Collections.emptyList();
    }

    default Collection<Identifier> availableSoundEvents() {
        return this.registries().lookupRegistry(Registries.SOUND_EVENT)
                .map(Registry::keySet)
                .orElse(Collections.emptySet());
    }

    default Collection<Identifier> summonableEntities() {
        return this.registries().lookupRegistry(Registries.ENTITY_TYPE)
                .map(Registry::keySet)
                .orElse(Collections.emptySet());
    }

    default Collection<Identifier> postEffects() {
        return Collections.emptyList();
    }

    default Collection<Identifier> dimensionIds() {
        return List.of(
                Identifier.withDefaultNamespace("overworld"),
                Identifier.withDefaultNamespace("the_nether"),
                Identifier.withDefaultNamespace("the_end"),
                Identifier.parse("mite:underworld")
        );
    }

    default Collection<TextCoordinates> relevantCoordinates() {
        return Collections.singleton(TextCoordinates.DEFAULT_GLOBAL);
    }

    default Collection<TextCoordinates> absoluteCoordinates() {
        return Collections.singleton(TextCoordinates.DEFAULT_GLOBAL);
    }

    record TextCoordinates(String x, String y, String z) {
        public static final TextCoordinates DEFAULT_LOCAL = new TextCoordinates("^", "^", "^");
        public static final TextCoordinates DEFAULT_GLOBAL = new TextCoordinates("~", "~", "~");
    }

    static CompletableFuture<Suggestions> suggestCoordinates(
            String remaining,
            Collection<TextCoordinates> coordinates,
            SuggestionsBuilder builder
    ) {
        if (remaining.isEmpty()) {
            for (TextCoordinates c : coordinates) {
                builder.suggest(c.x);
                builder.suggest(c.x + " " + c.y);
                builder.suggest(c.x + " " + c.y + " " + c.z);
            }
            return builder.buildFuture();
        }
        String[] parts = remaining.split(" ", -1);
        if (parts.length == 1) {
            for (TextCoordinates c : coordinates) {
                if (c.x.startsWith(parts[0])) {
                    builder.suggest(c.x);
                    builder.suggest(c.x + " " + c.y);
                    builder.suggest(c.x + " " + c.y + " " + c.z);
                }
            }
        } else if (parts.length == 2) {
            for (TextCoordinates c : coordinates) {
                if (c.y.startsWith(parts[1])) {
                    builder.suggest(parts[0] + " " + c.y);
                    builder.suggest(parts[0] + " " + c.y + " " + c.z);
                }
            }
        } else if (parts.length == 3) {
            for (TextCoordinates c : coordinates) {
                if (c.z.startsWith(parts[2])) {
                    builder.suggest(parts[0] + " " + parts[1] + " " + c.z);
                }
            }
        }
        return builder.buildFuture();
    }

    static CompletableFuture<Suggestions> suggest2DCoordinates(
            String remaining,
            Collection<TextCoordinates> coordinates,
            SuggestionsBuilder builder
    ) {
        if (remaining.isEmpty()) {
            for (TextCoordinates c : coordinates) {
                builder.suggest(c.x);
                builder.suggest(c.x + " " + c.z);
            }
            return builder.buildFuture();
        }
        String[] parts = remaining.split(" ", -1);
        if (parts.length == 1) {
            for (TextCoordinates c : coordinates) {
                if (c.x.startsWith(parts[0])) {
                    builder.suggest(c.x);
                    builder.suggest(c.x + " " + c.z);
                }
            }
        } else if (parts.length == 2) {
            for (TextCoordinates c : coordinates) {
                if (c.z.startsWith(parts[1])) {
                    builder.suggest(parts[0] + " " + c.z);
                }
            }
        }
        return builder.buildFuture();
    }

    default CompletableFuture<Suggestions> customSuggestion(CommandContext<?> context) {
        return Suggestions.empty();
    }

    default <E> CompletableFuture<Suggestions> suggestRegistryElements(
            CommandContext<?> context,
            ResourceKey<? extends Registry<E>> key,
            SuggestionsBuilder builder,
            Predicate<E> filter
    ) {
        return this.registries().lookupRegistry(key).map(registry -> {
            suggestRegistryElements(registry, builder, filter);
            return builder.buildFuture();
        }).orElseGet(Suggestions::empty);
    }

    default <E> void suggestRegistryElements(Registry<E> registry, SuggestionsBuilder builder, Predicate<E> filter) {
        for (Identifier id : registry.keySet()) {
            E value = registry.getValue(id);
            if (value != null && filter.test(value)) {
                if (matchesIdentifier(builder.getRemainingLowerCase(), id)) {
                    builder.suggest(id.toString());
                }
            }
        }
    }

    @Nullable
    MinecraftServer server();

    @Nullable
    World level();

    @Nullable
    Entity entity();

    default Vec3 position() {
        Entity e = this.entity();
        return e != null ? Vec3.createVectorHelper(e.posX, e.posY, e.posZ) : Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
    }

    static boolean matchesSubStr(String remaining, String candidate) {
        int i = 0;
        while (!candidate.startsWith(remaining, i)) {
            int next = candidate.indexOf('_', i);
            if (next < 0) {
                return false;
            }
            i = next + 1;
        }
        return true;
    }

    static boolean matchesIdentifier(String remainingLower, Identifier id) {
        boolean hasColon = remainingLower.indexOf(':') > -1;
        if (hasColon) {
            return matchesSubStr(remainingLower, id.toString().toLowerCase(Locale.ROOT));
        }
        return matchesSubStr(remainingLower, id.getNamespace().toLowerCase(Locale.ROOT))
                || (Identifier.DEFAULT_NAMESPACE.equals(id.getNamespace())
                && matchesSubStr(remainingLower, id.getPath().toLowerCase(Locale.ROOT)));
    }

    static <T> void filterResources(Iterable<T> resources, String remaining, Function<T, Identifier> idExtractor, Consumer<T> consumer) {
        String lower = remaining.toLowerCase(Locale.ROOT);
        for (T resource : resources) {
            Identifier id = idExtractor.apply(resource);
            if (matchesIdentifier(lower, id)) {
                consumer.accept(resource);
            }
        }
    }

    static CompletableFuture<Suggestions> suggestResource(Iterable<Identifier> resources, SuggestionsBuilder builder) {
        filterResources(resources, builder.getRemaining(), Function.identity(), id -> builder.suggest(id.toString()));
        return builder.buildFuture();
    }

    static CompletableFuture<Suggestions> suggestResource(Stream<Identifier> resources, SuggestionsBuilder builder) {
        return suggestResource(resources::iterator, builder);
    }

    static CompletableFuture<Suggestions> suggest(Iterable<String> candidates, SuggestionsBuilder builder) {
        String lower = builder.getRemaining().toLowerCase(Locale.ROOT);
        for (String candidate : candidates) {
            if (matchesSubStr(lower, candidate.toLowerCase(Locale.ROOT))) {
                builder.suggest(candidate);
            }
        }
        return builder.buildFuture();
    }

    static CompletableFuture<Suggestions> suggest(Stream<String> candidates, SuggestionsBuilder builder) {
        String lower = builder.getRemaining().toLowerCase(Locale.ROOT);
        candidates.filter(s -> matchesSubStr(lower, s.toLowerCase(Locale.ROOT))).forEach(builder::suggest);
        return builder.buildFuture();
    }
}
