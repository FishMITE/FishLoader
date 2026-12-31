package net.minecraft.commands.suggestions;

import com.mojang.serialization.Codec;
import java.io.IOException;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.WritableRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;

public final class SerializableSuggestionTypes {
    public static final ResourceKey<Registry<SerializableCustomSuggestion.Type<?>>> REGISTRY_KEY =
            Registries.COMMAND_SUGGESTION_TYPE;

    public static final WritableRegistry<SerializableCustomSuggestion.Type<?>> REGISTRY = new MappedRegistry<>(REGISTRY_KEY);

    public static final Codec<SerializableCustomSuggestion> CODEC = REGISTRY.byNameCodec()
            .dispatch(SerializableCustomSuggestion::type, SerializableCustomSuggestion.Type::codec);

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final StreamCodec<StreamCodec.IO, SerializableCustomSuggestion> STREAM_CODEC = StreamCodec.ofIO(
            (out, suggestion) -> {
                SerializableCustomSuggestion.Type type = suggestion.type();
                int id = REGISTRY.getIdOrThrow(type);
                out.writeInt(id);
                type.streamCodec().encode(StreamCodec.IO.writing(out), suggestion);
            },
            in -> {
                int id = in.readInt();
                SerializableCustomSuggestion.Type<?> type = REGISTRY.byIdOrThrow(id);
                if (type == null) {
                    throw new IOException("Unknown command suggestion type id: " + id);
                }
                return type.streamCodec().decode(StreamCodec.IO.reading(in));
            }
    );

    static {
        Registry.register(REGISTRY, "ask_server", AskServer.TYPE);
        Registry.register(REGISTRY, "available_sounds", AvailableSounds.TYPE);
        Registry.register(REGISTRY, "summonable_entities", SummonableEntities.TYPE);
        Registry.register(REGISTRY, "post_effects", PostEffects.TYPE);
        Registry.register(REGISTRY, "literal", SuggestLiteralString.TYPE);
        Registry.register(REGISTRY, net.minecraft.resources.Identifier.fromNamespaceAndPath("fish", "clock_time_markers"),
                ClockTimeMarkerSuggestions.TYPE);
    }

    public static void bootstrap() {}

    private SerializableSuggestionTypes() {}
}
