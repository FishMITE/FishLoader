package net.neoforged.neoforge.server.command;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.StringRepresentable;

public record EnumArgument<T extends Enum<T>>(Class<T> enumClass) implements SerializableArgument.ContextFree<T> {
    private static final Dynamic2CommandExceptionType ERROR_INVALID =
            new Dynamic2CommandExceptionType((value, valid) -> TranslatableMessage.of(
                    "argument.enum.invalid",
                    "Invalid enum value '" + value + "', expected one of: " + valid,
                    value,
                    valid
            ));

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static final SerializableArgument.Type<EnumArgument<?>> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.STRING.fieldOf("class").forGetter(arg -> arg.enumClass().getName())
            ).apply(i, EnumArgument::fromClassName)),
            StreamCodec.ofIO(
                    (out, arg) -> out.writeUTF(arg.enumClass().getName()),
                    in -> {
                        try {
                            return fromClassName(in.readUTF());
                        } catch (IllegalArgumentException e) {
                            throw new IOException(e.getMessage(), e);
                        }
                    }
            )
    );

    public EnumArgument {
        if (enumClass == null || !enumClass.isEnum()) {
            throw new IllegalArgumentException("Expected enum class, got: " + enumClass);
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static EnumArgument<?> fromClassName(String name) {
        try {
            Class<?> raw = Class.forName(name);
            if (!raw.isEnum()) {
                throw new IllegalArgumentException("Not an enum class: " + name);
            }
            return new EnumArgument(raw);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Unknown enum class: " + name, e);
        }
    }

    public static <R extends Enum<R>> ArgumentType<R> enumArgument(Class<R> enumClass) {
        return new EnumArgument<>(enumClass).toBrigadier();
    }

    public static <R extends Enum<R>> R getEnum(CommandContext<?> context, String name, Class<R> enumClass) {
        return context.getArgument(name, enumClass);
    }

    private static String displayName(Enum<?> value) {
        if (value instanceof StringRepresentable sr) {
            return sr.getSerializedName();
        }
        return value.name().toLowerCase(Locale.ROOT);
    }

    @Override
    public T parse(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String input = reader.readUnquotedString();
        T[] constants = this.enumClass.getEnumConstants();
        for (T constant : constants) {
            if (constant.name().equals(input)
                    || (constant instanceof StringRepresentable sr && sr.getSerializedName().equals(input))) {
                return constant;
            }
        }
        for (T constant : constants) {
            if (constant.name().equalsIgnoreCase(input)
                    || (constant instanceof StringRepresentable sr && sr.getSerializedName().equalsIgnoreCase(input))) {
                return constant;
            }
        }
        reader.setCursor(start);
        throw ERROR_INVALID.createWithContext(reader, input, String.join(", ", getExamples()));
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        Stream<String> names = Arrays.stream(this.enumClass.getEnumConstants()).map(EnumArgument::displayName);
        return SuggestionContext.suggest(names, builder);
    }

    @Override
    public Collection<String> getExamples() {
        return Arrays.stream(this.enumClass.getEnumConstants()).map(EnumArgument::displayName).toList();
    }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public SerializableArgument.Type<? extends SerializableArgument.ContextFree<T>> type() {
        return (SerializableArgument.Type) TYPE;
    }
}
