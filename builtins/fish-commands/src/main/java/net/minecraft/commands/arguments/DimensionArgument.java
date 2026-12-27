package net.minecraft.commands.arguments;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.WorldServer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;

public final class DimensionArgument implements SerializableArgument.ContextFree<Identifier> {
    public static final DimensionArgument INSTANCE = new DimensionArgument();
    public static final SerializableArgument.Type<DimensionArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    public static final Identifier OVERWORLD = Identifier.withDefaultNamespace("overworld");
    public static final Identifier THE_NETHER = Identifier.withDefaultNamespace("the_nether");
    public static final Identifier THE_END = Identifier.withDefaultNamespace("the_end");
    public static final Identifier UNDERWORLD = Identifier.parse("mite:underworld");
    private static final String NUMERIC_NAMESPACE = "fish_dimension";
    private static final DynamicCommandExceptionType ERROR_INVALID_VALUE =
            new DynamicCommandExceptionType(id -> new LiteralMessage("Unknown dimension '" + id + "'"));
    private static final List<String> EXAMPLES = List.of("minecraft:overworld", "minecraft:the_nether", "minecraft:the_end", "mite:underworld");

    private DimensionArgument() {}

    public static ArgumentType<Identifier> dimension() {
        return INSTANCE.toBrigadier();
    }

    public static Identifier getDimensionId(CommandContext<?> context, String name) {
        return context.getArgument(name, Identifier.class);
    }

    public static WorldServer getDimension(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        Identifier id = getDimensionId(context, name);
        MinecraftServer server = context.getSource().getServer();
        if (server == null) {
            throw ERROR_INVALID_VALUE.create(id);
        }
        Integer dimId = toNumericDimensionId(id);
        if (dimId != null) {
            WorldServer world = server.worldServerForDimension(dimId);
            if (world != null) {
                return world;
            }
        }
        throw ERROR_INVALID_VALUE.create(id);
    }

    public static Integer toNumericDimensionId(Identifier id) {
        if (OVERWORLD.equals(id)) return 0;
        if (THE_NETHER.equals(id)) return -1;
        if (THE_END.equals(id)) return 1;
        if (UNDERWORLD.equals(id)) return -2;
        if (NUMERIC_NAMESPACE.equals(id.getNamespace())) {
            try {
                return Integer.parseInt(id.getPath());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    public static Identifier fromNumericDimensionId(int dimId) {
        return switch (dimId) {
            case 0 -> OVERWORLD;
            case -1 -> THE_NETHER;
            case 1 -> THE_END;
            case -2 -> UNDERWORLD;
            default -> Identifier.fromNamespaceAndPath(NUMERIC_NAMESPACE, Integer.toString(dimId));
        };
    }

    @Override
    public Identifier parse(StringReader reader) throws CommandSyntaxException {
        return IdentifierArgument.INSTANCE.parse(reader);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggestResource(context.getSource().dimensionIds(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<DimensionArgument> type() {
        return TYPE;
    }
}
