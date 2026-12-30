package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import net.minecraft.EnumChatFormatting;
import net.minecraft.commands.suggestions.SuggestionContext;

public final class ColorArgument implements SerializableArgument.ContextFree<EnumChatFormatting> {
    public static final ColorArgument INSTANCE = new ColorArgument();
    public static final SerializableArgument.Type<ColorArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_INVALID_VALUE =
            new DynamicCommandExceptionType(name -> TranslatableMessage.of("argument.color.invalid", "Unknown color '" + name + "'", name));
    private static final List<String> EXAMPLES = List.of("red", "green");
    private static final Map<String, EnumChatFormatting> COLORS = createColors();

    private static Map<String, EnumChatFormatting> createColors() {
        Map<String, EnumChatFormatting> map = new LinkedHashMap<>();
        map.put("black", EnumChatFormatting.BLACK);
        map.put("dark_blue", EnumChatFormatting.DARK_BLUE);
        map.put("dark_green", EnumChatFormatting.DARK_GREEN);
        map.put("dark_aqua", EnumChatFormatting.DARK_AQUA);
        map.put("dark_red", EnumChatFormatting.DARK_RED);
        map.put("dark_purple", EnumChatFormatting.DARK_PURPLE);
        map.put("gold", EnumChatFormatting.GOLD);
        map.put("gray", EnumChatFormatting.GRAY);
        map.put("dark_gray", EnumChatFormatting.DARK_GRAY);
        map.put("blue", EnumChatFormatting.BLUE);
        map.put("green", EnumChatFormatting.GREEN);
        map.put("aqua", EnumChatFormatting.AQUA);
        map.put("red", EnumChatFormatting.RED);
        map.put("light_purple", EnumChatFormatting.LIGHT_PURPLE);
        map.put("yellow", EnumChatFormatting.YELLOW);
        map.put("white", EnumChatFormatting.WHITE);
        map.put("reset", EnumChatFormatting.RESET);
        return Map.copyOf(map);
    }

    private ColorArgument() {}

    public static ArgumentType<EnumChatFormatting> color() {
        return INSTANCE.toBrigadier();
    }

    public static EnumChatFormatting getColor(CommandContext<?> context, String name) {
        return context.getArgument(name, EnumChatFormatting.class);
    }

    @Override
    public EnumChatFormatting parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String raw = reader.readUnquotedString().toLowerCase(Locale.ROOT);
        EnumChatFormatting color = COLORS.get(raw);
        if (color == null) {
            reader.setCursor(start);
            throw ERROR_INVALID_VALUE.createWithContext(reader, raw);
        }
        return color;
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return SuggestionContext.suggest(COLORS.keySet(), builder);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<ColorArgument> type() {
        return TYPE;
    }
}
