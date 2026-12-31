package net.minecraft.commands.suggestions;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import org.moddedmite.fishloader.builtin.highway.game.reload.TimelineReload;

public final class ClockTimeMarkerSuggestions implements SerializableCustomSuggestion {
    public static final ClockTimeMarkerSuggestions INSTANCE = new ClockTimeMarkerSuggestions();
    public static final Type<ClockTimeMarkerSuggestions> TYPE = SerializableCustomSuggestion.singletonType(INSTANCE);

    private ClockTimeMarkerSuggestions() {}

    @Override
    public CompletableFuture<Suggestions> generate(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        var source = context.getSource();
        var timelines = source.registries().lookupRegistry(Registries.TIMELINE);
        if (timelines.isEmpty()) {
            return builder.buildFuture();
        }
        Identifier clockFilter = null;
        if (hasArgument(context, "clock")) {
            ResourceKey<?> key = context.getArgument("clock", ResourceKey.class);
            clockFilter = key.identifier();
        } else if (source.level() instanceof TimelineReload.Access access) {
            clockFilter = access.highway$timelines().defaultClock().orElse(null);
        }
        Identifier filter = clockFilter;
        var candidates = new TreeSet<String>();
        for (var timeline : timelines.get()) {
            timeline.registerTimeMarkers((markerKey, marker) -> {
                if (!marker.showInCommands()) return;
                if (filter != null && marker.clock().unwrapKey().map(k -> !k.identifier().equals(filter)).orElse(true)) {
                    return;
                }
                var id = markerKey.identifier();
                candidates.add("minecraft".equals(id.getNamespace()) ? id.getPath() : id.toString());
            });
        }
        return SuggestionContext.suggest(candidates, builder);
    }

    private static boolean hasArgument(CommandContext<?> context, String name) {
        for (var node : context.getNodes()) {
            if (name.equals(node.getNode().getName())) return true;
        }
        return false;
    }

    @Override
    public Type<ClockTimeMarkerSuggestions> type() {
        return TYPE;
    }
}
