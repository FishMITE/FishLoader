package net.minecraft.commands.arguments;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class UuidArgument implements SerializableArgument.ContextFree<UUID> {
    public static final UuidArgument INSTANCE = new UuidArgument();
    public static final SerializableArgument.Type<UuidArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final SimpleCommandExceptionType ERROR_INVALID_UUID =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.uuid.invalid", "Invalid UUID"));
    private static final Pattern ALLOWED_CHARACTERS =
            Pattern.compile("^([-A-Fa-f0-9]+)");
    private static final Pattern VALID_UUID =
            Pattern.compile("^[0-9a-fA-F]{1,8}-[0-9a-fA-F]{1,4}-[0-9a-fA-F]{1,4}-[0-9a-fA-F]{1,4}-[0-9a-fA-F]{1,12}$");
    private static final List<String> EXAMPLES = List.of("dd12be42-52a9-4a91-a8a1-11c01849e498");

    private UuidArgument() {}

    public static ArgumentType<UUID> uuid() {
        return INSTANCE.toBrigadier();
    }

    public static UUID getUuid(CommandContext<?> context, String name) {
        return context.getArgument(name, UUID.class);
    }

    @Override
    public UUID parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String remaining = reader.getRemaining();
        Matcher matcher = ALLOWED_CHARACTERS.matcher(remaining);
        if (matcher.find()) {
            String candidate = matcher.group(1);
            if (VALID_UUID.matcher(candidate).matches()) {
                try {
                    UUID result = UUID.fromString(candidate);
                    reader.setCursor(start + candidate.length());
                    return result;
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
        throw ERROR_INVALID_UUID.createWithContext(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<UuidArgument> type() {
        return TYPE;
    }
}
