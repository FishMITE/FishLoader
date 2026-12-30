package net.minecraft.commands.arguments.coordinates;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.ChunkCoordinates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;

public final class BlockPosArgument implements SerializableArgument.ContextFree<Coordinates> {
    public static final BlockPosArgument INSTANCE = new BlockPosArgument();
    public static final SerializableArgument.Type<BlockPosArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    public static final SimpleCommandExceptionType ERROR_NOT_LOADED =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos.unloaded", "That position is not loaded"));
    private static final List<String> EXAMPLES = List.of("0 0 0", "~ ~ ~", "^ ^ ^", "^1 ^ ^-5", "~0.5 ~1 ~-5");

    private BlockPosArgument() {}

    public static ArgumentType<Coordinates> blockPos() {
        return INSTANCE.toBrigadier();
    }

    public static ChunkCoordinates getBlockPos(CommandContext<CommandSourceStack> context, String name) {
        return context.getArgument(name, Coordinates.class).getBlockPos(context.getSource());
    }

    public static ChunkCoordinates getLoadedBlockPos(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        ChunkCoordinates pos = getBlockPos(context, name);
        var level = context.getSource().getLevel();
        if (level != null && !level.blockExists(pos.posX, pos.posY, pos.posZ)) {
            throw ERROR_NOT_LOADED.create();
        }
        return pos;
    }

    @Override
    public Coordinates parse(StringReader reader) throws CommandSyntaxException {
        return reader.canRead() && reader.peek() == '^'
                ? LocalCoordinates.parse(reader)
                : WorldCoordinates.parseInt(reader);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        Collection<SuggestionContext.TextCoordinates> coords = !remaining.isEmpty() && remaining.charAt(0) == '^'
                ? List.of(SuggestionContext.TextCoordinates.DEFAULT_LOCAL)
                : context.getSource().relevantCoordinates();
        return SuggestionContext.suggestCoordinates(remaining, coords, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<BlockPosArgument> type() {
        return TYPE;
    }
}
