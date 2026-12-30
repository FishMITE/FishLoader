package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import java.util.Collection;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class PatternArgument implements SerializableArgument.ContextFree<Pattern> {
    public static final PatternArgument INSTANCE = new PatternArgument();
    public static final SerializableArgument.Type<PatternArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_INVALID_PATTERN =
            new DynamicCommandExceptionType(msg -> TranslatableMessage.of("argument.pattern.invalid", "Invalid regex pattern: " + msg, msg));
    private static final List<String> EXAMPLES = List.of("foo.*", "^[a-z]+$", "\"[0-9]{1,3}\"");

    private PatternArgument() {}

    public static ArgumentType<Pattern> pattern() {
        return INSTANCE.toBrigadier();
    }

    public static Pattern getPattern(CommandContext<?> context, String name) {
        return context.getArgument(name, Pattern.class);
    }

    @Override
    public Pattern parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String raw = reader.readString();
        try {
            return Pattern.compile(raw);
        } catch (PatternSyntaxException e) {
            reader.setCursor(start);
            throw ERROR_INVALID_PATTERN.createWithContext(reader, e.getDescription());
        }
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<PatternArgument> type() {
        return TYPE;
    }
}
