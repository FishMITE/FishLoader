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

public record Vec2Argument(boolean centerCorrect) implements SerializableArgument.ContextFree<Coordinates> {
    public static final SimpleCommandExceptionType ERROR_NOT_COMPLETE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.pos2d.incomplete", "Incomplete (expected 2 coordinates)"));
    private static final List<String> EXAMPLES = List.of("0 0", "~ ~", "0.1 -0.5", "~1 ~-2");

    public static final SerializableArgument.Type<Vec2Argument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.BOOL.optionalFieldOf("center_correct", true).forGetter(Vec2Argument::centerCorrect)
            ).apply(i, Vec2Argument::new)),
            StreamCodec.ofIO((out, v) -> out.writeBoolean(v.centerCorrect), in -> new Vec2Argument(in.readBoolean()))
    );

    public static ArgumentType<Coordinates> vec2() {
        return new Vec2Argument(true).toBrigadier();
    }

    public static ArgumentType<Coordinates> vec2(boolean centerCorrect) {
        return new Vec2Argument(centerCorrect).toBrigadier();
    }

    public static double[] getVec2(CommandContext<CommandSourceStack> context, String name) {
        Vec3 pos = context.getArgument(name, Coordinates.class).getPosition(context.getSource());
        return new double[]{pos.xCoord, pos.zCoord};
    }

    @Override
    public Coordinates parse(StringReader reader) throws CommandSyntaxException {
        return WorldCoordinates.parseVec2(reader, this.centerCorrect);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        Collection<SuggestionContext.TextCoordinates> coords = context.getSource().absoluteCoordinates();
        return SuggestionContext.suggest2DCoordinates(remaining, coords, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<Vec2Argument> type() {
        return TYPE;
    }
}
