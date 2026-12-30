package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import java.util.Collection;
import java.util.List;
import net.minecraft.resources.Identifier;

public final class IdentifierArgument implements SerializableArgument.ContextFree<Identifier> {
    public static final IdentifierArgument INSTANCE = new IdentifierArgument();
    public static final SerializableArgument.Type<IdentifierArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final SimpleCommandExceptionType ERROR_INVALID =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.id.invalid", "Invalid identifier"));
    private static final List<String> EXAMPLES = List.of("foo", "foo:bar", "012");

    private IdentifierArgument() {}

    public static ArgumentType<Identifier> id() {
        return INSTANCE.toBrigadier();
    }

    public static Identifier getId(CommandContext<?> context, String name) {
        return context.getArgument(name, Identifier.class);
    }

    @Override
    public Identifier parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        while (reader.canRead() && isAllowedInIdentifier(reader.peek())) {
            reader.skip();
        }
        String raw = reader.getString().substring(start, reader.getCursor());
        try {
            return Identifier.parse(raw);
        } catch (IllegalArgumentException e) {
            reader.setCursor(start);
            throw ERROR_INVALID.createWithContext(reader);
        }
    }

    private static boolean isAllowedInIdentifier(char c) {
        return (c >= '0' && c <= '9')
                || (c >= 'a' && c <= 'z')
                || c == '_'
                || c == ':'
                || c == '/'
                || c == '.'
                || c == '-';
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<IdentifierArgument> type() {
        return TYPE;
    }
}
