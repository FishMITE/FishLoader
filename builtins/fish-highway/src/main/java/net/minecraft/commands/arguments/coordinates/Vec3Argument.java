package net.minecraft.commands.arguments.coordinates;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.codec.StreamCodec;

public record Vec3Argument(boolean centerCorrect) implements SerializableArgument.ContextFree<Coordinates> {
    public static final SimpleCommandExceptionType ERROR_NOT_COMPLETE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos.incomplete", "Incomplete (expected 3 coordinates)"));
    public static final SimpleCommandExceptionType ERROR_MIXED_TYPE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos.mixed", "Cannot mix world & local coordinates"));
    private static final List<String> EXAMPLES = List.of("0 0 0", "~ ~ ~", "^ ^ ^", "^1 ^ ^-5", "0.1 -0.5 .9");

    public static final SerializableArgument.Type<Vec3Argument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.BOOL.optionalFieldOf("center_correct", true).forGetter(Vec3Argument::centerCorrect)
            ).apply(i, Vec3Argument::new)),
            StreamCodec.ofIO((out, v) -> out.writeBoolean(v.centerCorrect), in -> new Vec3Argument(in.readBoolean()))
    );

    public static ArgumentType<Coordinates> vec3() {
        return new Vec3Argument(true).toBrigadier();
    }

    public static ArgumentType<Coordinates> vec3(boolean centerCorrect) {
        return new Vec3Argument(centerCorrect).toBrigadier();
    }

    public static Vec3 getVec3(CommandContext<CommandSourceStack> context, String name) {
        return context.getArgument(name, Coordinates.class).getPosition(context.getSource());
    }

    public static Coordinates getCoordinates(CommandContext<CommandSourceStack> context, String name) {
        return context.getArgument(name, Coordinates.class);
    }

    @Override
    public Coordinates parse(StringReader reader) throws CommandSyntaxException {
        return reader.canRead() && reader.peek() == '^'
                ? LocalCoordinates.parse(reader)
                : WorldCoordinates.parseDouble(reader, this.centerCorrect);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        Collection<SuggestionContext.TextCoordinates> coords = !remaining.isEmpty() && remaining.charAt(0) == '^'
                ? List.of(SuggestionContext.TextCoordinates.DEFAULT_LOCAL)
                : context.getSource().absoluteCoordinates();
        return SuggestionContext.suggestCoordinates(remaining, coords, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<Vec3Argument> type() {
        return TYPE;
    }
}
