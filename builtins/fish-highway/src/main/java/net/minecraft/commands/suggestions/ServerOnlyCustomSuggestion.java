package net.minecraft.commands.suggestions;

@FunctionalInterface
public non-sealed interface ServerOnlyCustomSuggestion extends CustomSuggestion {
    @Override
    default SerializableCustomSuggestion serializable() {
        return AskServer.INSTANCE;
    }
}
