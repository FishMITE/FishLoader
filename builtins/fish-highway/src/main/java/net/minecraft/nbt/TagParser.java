package net.minecraft.nbt;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagByte;
import net.minecraft.NBTTagByteArray;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagDouble;
import net.minecraft.NBTTagFloat;
import net.minecraft.NBTTagInt;
import net.minecraft.NBTTagIntArray;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagLong;
import net.minecraft.NBTTagShort;
import net.minecraft.NBTTagString;

/** Cursor-accurate SNBT parser operating directly on Brigadier's {@link StringReader}. */
public final class TagParser {
    private static final SimpleCommandExceptionType ERROR_EXPECTED_KEY =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.nbt.expected.key", "Expected key"));
    private static final SimpleCommandExceptionType ERROR_EXPECTED_VALUE =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.nbt.expected.value", "Expected value"));
    private static final SimpleCommandExceptionType ERROR_UNTERMINATED_STRING =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.nbt.unterminated.string", "Unterminated quoted string"));
    private static final SimpleCommandExceptionType ERROR_TRAILING =
            new SimpleCommandExceptionType(TranslatableMessage.of("argument.nbt.trailing", "Unexpected trailing data"));
    private static final DynamicCommandExceptionType ERROR_EXPECTED_ARRAY_VALUE =
            new DynamicCommandExceptionType(type -> TranslatableMessage.of(
                    "argument.nbt.array.invalid",
                    "Invalid value for " + type + " array",
                    type
            ));
    private static final DynamicCommandExceptionType ERROR_MIXED_LIST =
            new DynamicCommandExceptionType(msg -> TranslatableMessage.of(
                    "argument.nbt.list.mixed",
                    "Invalid list element: " + msg,
                    msg
            ));

    private TagParser() {}

    public static NBTTagCompound parseCompound(String snbt) throws CommandSyntaxException {
        StringReader reader = new StringReader(snbt);
        NBTTagCompound compound = parseCompound(reader);
        reader.skipWhitespace();
        if (reader.canRead()) {
            throw ERROR_TRAILING.createWithContext(reader);
        }
        return compound;
    }

    public static NBTTagCompound parseCompound(StringReader reader) throws CommandSyntaxException {
        reader.skipWhitespace();
        reader.expect('{');
        NBTTagCompound compound = new NBTTagCompound();
        reader.skipWhitespace();
        while (reader.canRead() && reader.peek() != '}') {
            int keyStart = reader.getCursor();
            String key = readStringOrUnquoted(reader);
            if (key.isEmpty()) {
                reader.setCursor(keyStart);
                throw ERROR_EXPECTED_KEY.createWithContext(reader);
            }
            reader.skipWhitespace();
            reader.expect(':');
            NBTBase value = parseTag(reader);
            value.setName(key);
            compound.setTag(key, value);
            reader.skipWhitespace();
            if (!reader.canRead()) {
                break;
            }
            if (reader.peek() == ',') {
                reader.skip();
                reader.skipWhitespace();
            } else {
                break;
            }
        }
        reader.expect('}');
        return compound;
    }

    public static NBTBase parseTag(StringReader reader) throws CommandSyntaxException {
        reader.skipWhitespace();
        if (!reader.canRead()) {
            throw ERROR_EXPECTED_VALUE.createWithContext(reader);
        }
        char c = reader.peek();
        if (c == '{') {
            return parseCompound(reader);
        }
        if (c == '[') {
            return parseListOrArray(reader);
        }
        if (c == '"' || c == '\'') {
            return new NBTTagString("", readQuoted(reader));
        }
        return parsePrimitive(reader);
    }

    private static NBTBase parseListOrArray(StringReader reader) throws CommandSyntaxException {
        reader.expect('[');
        reader.skipWhitespace();
        if (reader.canRead(2) && reader.peek(1) == ';') {
            char prefix = reader.peek();
            if (prefix == 'B' || prefix == 'I') {
                reader.skip();
                reader.skip();
                return prefix == 'B' ? readByteArray(reader) : readIntArray(reader);
            }
        }
        NBTTagList list = new NBTTagList("");
        int expectedType = -1;
        while (reader.canRead() && reader.peek() != ']') {
            int elementStart = reader.getCursor();
            NBTBase value = parseTag(reader);
            value.setName("");
            if (expectedType == -1) {
                expectedType = value.getId();
            } else if (expectedType != value.getId()) {
                reader.setCursor(elementStart);
                throw ERROR_MIXED_LIST.createWithContext(reader, "expected tag type " + expectedType + " but got " + value.getId());
            }
            list.appendTag(value);
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                reader.skip();
                reader.skipWhitespace();
            } else {
                break;
            }
        }
        reader.expect(']');
        return list;
    }

    private static NBTTagByteArray readByteArray(StringReader reader) throws CommandSyntaxException {
        List<Byte> values = new ArrayList<>();
        reader.skipWhitespace();
        while (reader.canRead() && reader.peek() != ']') {
            int start = reader.getCursor();
            NBTBase tag = parseTag(reader);
            if (!(tag instanceof NBTTagByte b)) {
                reader.setCursor(start);
                throw ERROR_EXPECTED_ARRAY_VALUE.createWithContext(reader, "byte");
            }
            values.add(b.data);
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                reader.skip();
                reader.skipWhitespace();
            } else {
                break;
            }
        }
        reader.expect(']');
        byte[] result = new byte[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i);
        }
        return new NBTTagByteArray("", result);
    }

    private static NBTTagIntArray readIntArray(StringReader reader) throws CommandSyntaxException {
        List<Integer> values = new ArrayList<>();
        reader.skipWhitespace();
        while (reader.canRead() && reader.peek() != ']') {
            int start = reader.getCursor();
            NBTBase tag = parseTag(reader);
            if (!(tag instanceof NBTTagInt n)) {
                reader.setCursor(start);
                throw ERROR_EXPECTED_ARRAY_VALUE.createWithContext(reader, "int");
            }
            values.add(n.data);
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                reader.skip();
                reader.skipWhitespace();
            } else {
                break;
            }
        }
        reader.expect(']');
        int[] result = new int[values.size()];
        for (int i = 0; i < values.size(); i++) {
            result[i] = values.get(i);
        }
        return new NBTTagIntArray("", result);
    }

    private static NBTBase parsePrimitive(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        String token = readUnquoted(reader);
        if (token.isEmpty()) {
            reader.setCursor(start);
            throw ERROR_EXPECTED_VALUE.createWithContext(reader);
        }
        if (token.equalsIgnoreCase("true")) return new NBTTagByte("", (byte) 1);
        if (token.equalsIgnoreCase("false")) return new NBTTagByte("", (byte) 0);
        if (token.length() > 1) {
            char suffix = Character.toLowerCase(token.charAt(token.length() - 1));
            String number = token.substring(0, token.length() - 1);
            try {
                switch (suffix) {
                    case 'b' -> { return new NBTTagByte("", Byte.parseByte(number)); }
                    case 's' -> { return new NBTTagShort("", Short.parseShort(number)); }
                    case 'l' -> { return new NBTTagLong("", Long.parseLong(number)); }
                    case 'f' -> { return new NBTTagFloat("", Float.parseFloat(number)); }
                    case 'd' -> { return new NBTTagDouble("", Double.parseDouble(number)); }
                    default -> {}
                }
            } catch (NumberFormatException ignored) {
            }
        }
        try {
            return new NBTTagInt("", Integer.parseInt(token));
        } catch (NumberFormatException ignored) {
        }
        try {
            return new NBTTagDouble("", Double.parseDouble(token));
        } catch (NumberFormatException ignored) {
        }
        return new NBTTagString("", token);
    }

    private static String readStringOrUnquoted(StringReader reader) throws CommandSyntaxException {
        reader.skipWhitespace();
        if (reader.canRead() && (reader.peek() == '"' || reader.peek() == '\'')) {
            return readQuoted(reader);
        }
        return readUnquoted(reader);
    }

    private static String readQuoted(StringReader reader) throws CommandSyntaxException {
        int start = reader.getCursor();
        char quote = reader.read();
        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        while (reader.canRead()) {
            char c = reader.read();
            if (escaped) {
                sb.append(c);
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == quote) {
                return sb.toString();
            } else {
                sb.append(c);
            }
        }
        reader.setCursor(start);
        throw ERROR_UNTERMINATED_STRING.createWithContext(reader);
    }

    private static String readUnquoted(StringReader reader) {
        int start = reader.getCursor();
        while (reader.canRead()) {
            char c = reader.peek();
            if (Character.isWhitespace(c)
                    || c == ','
                    || c == '}'
                    || c == ']'
                    || c == ':'
                    || c == '='
                    || c == '{'
                    || c == '[') {
                break;
            }
            reader.skip();
        }
        return reader.getString().substring(start, reader.getCursor());
    }
}
