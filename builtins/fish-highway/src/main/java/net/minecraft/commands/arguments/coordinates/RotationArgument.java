package net.minecraft.commands.arguments.coordinates;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.SerializableArgument;

public final class RotationArgument implements SerializableArgument.ContextFree<Coordinates> {
    public static final RotationArgument INSTANCE = new RotationArgument();
    public static final SerializableArgument.Type<RotationArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    public static final SimpleCommandExceptionType ERROR_NOT_COMPLETE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.rotation.incomplete", "Incomplete (expected 2 rotation angles)"));
    private static final List<String> EXAMPLES = List.of("0 0", "~ ~", "~-5 ~5");

    private RotationArgument() {}

    public static ArgumentType<Coordinates> rotation() {
        return INSTANCE.toBrigadier();
    }

    public static Coordinates getRotation(CommandContext<CommandSourceStack> context, String name) {
        return context.getArgument(name, Coordinates.class);
    }

    @Override
    public Coordinates parse(StringReader reader) throws CommandSyntaxException {
        return WorldCoordinates.parseRotation(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<RotationArgument> type() {
        return TYPE;
    }
}
