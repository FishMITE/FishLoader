package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.Locale;
import net.minecraft.network.codec.StreamCodec;

public record StringArgument(StringArgumentType.StringType mode) implements SerializableArgument.ContextFree<String> {
    public static final StringArgument WORD = new StringArgument(StringArgumentType.StringType.SINGLE_WORD);
    public static final StringArgument QUOTABLE_PHRASE = new StringArgument(StringArgumentType.StringType.QUOTABLE_PHRASE);
    public static final StringArgument GREEDY_PHRASE = new StringArgument(StringArgumentType.StringType.GREEDY_PHRASE);

    private static final StringArgumentType DELEGATE_WORD = StringArgumentType.word();
    private static final StringArgumentType DELEGATE_QUOTED = StringArgumentType.string();
    private static final StringArgumentType DELEGATE_GREEDY = StringArgumentType.greedyString();

    private static final Codec<StringArgumentType.StringType> MODE_CODEC = Codec.STRING.comapFlatMap(
            name -> switch (name.toLowerCase(Locale.ROOT)) {
                case "single_word", "word" -> DataResult.success(StringArgumentType.StringType.SINGLE_WORD);
                case "quotable_phrase", "string" -> DataResult.success(StringArgumentType.StringType.QUOTABLE_PHRASE);
                case "greedy_phrase", "greedy_string" -> DataResult.success(StringArgumentType.StringType.GREEDY_PHRASE);
                default -> DataResult.error(() -> "Unknown string argument mode: " + name);
            },
            mode -> switch (mode) {
                case SINGLE_WORD -> "single_word";
                case QUOTABLE_PHRASE -> "quotable_phrase";
                case GREEDY_PHRASE -> "greedy_phrase";
            }
    );

    public static final SerializableArgument.Type<StringArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    MODE_CODEC.fieldOf("mode").forGetter(StringArgument::mode)
            ).apply(i, StringArgument::of)),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeByte(switch (arg.mode) {
                        case SINGLE_WORD -> 0;
                        case QUOTABLE_PHRASE -> 1;
                        case GREEDY_PHRASE -> 2;
                    }),
                    in -> switch (in.readByte()) {
                        case 0 -> WORD;
                        case 1 -> QUOTABLE_PHRASE;
                        case 2 -> GREEDY_PHRASE;
                        default -> throw new java.io.IOException("Invalid string argument mode byte");
                    }
            )
    );

    public static StringArgument of(StringArgumentType.StringType mode) {
        return switch (mode) {
            case SINGLE_WORD -> WORD;
            case QUOTABLE_PHRASE -> QUOTABLE_PHRASE;
            case GREEDY_PHRASE -> GREEDY_PHRASE;
        };
    }

    public static ArgumentType<String> word() {
        return WORD.toBrigadier();
    }

    public static ArgumentType<String> string() {
        return QUOTABLE_PHRASE.toBrigadier();
    }

    public static ArgumentType<String> greedyString() {
        return GREEDY_PHRASE.toBrigadier();
    }

    public static String getString(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    private StringArgumentType delegate() {
        return switch (this.mode) {
            case SINGLE_WORD -> DELEGATE_WORD;
            case QUOTABLE_PHRASE -> DELEGATE_QUOTED;
            case GREEDY_PHRASE -> DELEGATE_GREEDY;
        };
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        return this.delegate().parse(reader);
    }

    @Override
    public Collection<String> getExamples() {
        return this.delegate().getExamples();
    }

    @Override
    public SerializableArgument.Type<StringArgument> type() {
        return TYPE;
    }
}
