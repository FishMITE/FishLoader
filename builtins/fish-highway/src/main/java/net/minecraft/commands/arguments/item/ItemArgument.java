package net.minecraft.commands.arguments.item;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.Dynamic2CommandExceptionType;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Item;
import net.minecraft.NBTBase;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;

public final class ItemArgument implements SerializableArgument<ItemInput> {
    public static final ResourceKey<Registry<Item>> ITEM_REGISTRY = Registries.ITEM;
    public static final ItemArgument INSTANCE = new ItemArgument();
    public static final SerializableArgument.Type<ItemArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_UNKNOWN_ITEM =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of("argument.item.id.invalid", "Unknown item '" + id + "'", id));
    private static final DynamicCommandExceptionType ERROR_UNKNOWN_COMPONENT =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of("argument.item.component.unknown", "Unknown component '" + id + "'", id));
    private static final DynamicCommandExceptionType ERROR_TRANSIENT_COMPONENT =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of(
                    "argument.item.component.transient",
                    "Component '" + id + "' is transient and cannot be specified in commands",
                    id
            ));
    private static final DynamicCommandExceptionType ERROR_DUPLICATE_COMPONENT =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of("argument.item.component.duplicate", "Duplicate component '" + id + "'", id));
    private static final Dynamic2CommandExceptionType ERROR_INVALID_COMPONENT =
            new Dynamic2CommandExceptionType((id, error) -> TranslatableMessage.of(
                    "argument.item.component.malformed",
                    "Invalid value for component '" + id + "': " + error,
                    id,
                    error
            ));
    private static final List<String> EXAMPLES = List.of(
            "stick",
            "minecraft:iron_ingot",
            "minecraft:planks[1]",
            "minecraft:iron_sword[minecraft:damage=10]",
            "mite:mithril_ingot"
    );

    private ItemArgument() {}

    public static ArgumentType<ItemInput> item() {
        return INSTANCE.toBrigadier();
    }

    public static ItemInput getItem(CommandContext<?> context, String name) {
        return context.getArgument(name, ItemInput.class);
    }

    @Override
    public ItemInput parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        int start = reader.getCursor();
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        int meta = 0;
        DataComponentPatch components = DataComponentPatch.EMPTY;
        if (reader.canRead() && reader.peek() == '[') {
            reader.skip();
            reader.skipWhitespace();
            Integer legacyMeta = tryReadLegacyMeta(reader);
            if (legacyMeta != null) {
                meta = legacyMeta;
            } else {
                components = parseComponents(reader, context);
            }
        }
        var registryOpt = context.registries().lookupRegistry(ITEM_REGISTRY);
        if (registryOpt.isPresent()) {
            var holder = registryOpt.get().getHolder(id);
            if (holder.isPresent()) {
                return new ItemInput(holder.get(), meta, components);
            }
        }
        reader.setCursor(start);
        throw ERROR_UNKNOWN_ITEM.createWithContext(reader, id);
    }

    private static Integer tryReadLegacyMeta(StringReader reader) {
        int saved = reader.getCursor();
        try {
            int value = reader.readInt();
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ']') {
                reader.skip();
                return value;
            }
        } catch (CommandSyntaxException ignored) {
        }
        reader.setCursor(saved);
        return null;
    }

    private static DataComponentPatch parseComponents(StringReader reader, ParseContext context) throws CommandSyntaxException {
        var componentRegistryOpt = context.registries().lookupRegistry(Registries.DATA_COMPONENT_TYPE);
        DataComponentPatch.Builder builder = DataComponentPatch.builder();
        Set<DataComponentType<?>> seen = new HashSet<>();
        NbtOps ops = NbtOps.withRegistries(RegistryOps.forLookup(context.registries()));

        while (reader.canRead() && reader.peek() != ']') {
            reader.skipWhitespace();
            boolean remove = false;
            if (reader.canRead() && reader.peek() == '!') {
                remove = true;
                reader.skip();
                reader.skipWhitespace();
            }
            int idStart = reader.getCursor();
            Identifier componentId = IdentifierArgument.INSTANCE.parse(reader);
            if (componentRegistryOpt.isEmpty()) {
                reader.setCursor(idStart);
                throw ERROR_UNKNOWN_COMPONENT.createWithContext(reader, componentId);
            }
            DataComponentType<?> type = componentRegistryOpt.get().getValue(componentId);
            if (type == null) {
                reader.setCursor(idStart);
                throw ERROR_UNKNOWN_COMPONENT.createWithContext(reader, componentId);
            }
            if (type.isTransient()) {
                reader.setCursor(idStart);
                throw ERROR_TRANSIENT_COMPONENT.createWithContext(reader, componentId);
            }
            if (!seen.add(type)) {
                reader.setCursor(idStart);
                throw ERROR_DUPLICATE_COMPONENT.createWithContext(reader, componentId);
            }
            if (remove) {
                builder.remove(type);
            } else {
                reader.skipWhitespace();
                reader.expect('=');
                reader.skipWhitespace();
                int valueStart = reader.getCursor();
                NBTBase rawTag = TagParser.parseTag(reader);
                decodeAndSet(builder, type, ops, rawTag, componentId, reader, valueStart);
            }
            reader.skipWhitespace();
            if (reader.canRead() && reader.peek() == ',') {
                reader.skip();
                reader.skipWhitespace();
            } else {
                break;
            }
        }
        reader.expect(']');
        return builder.build();
    }

    private static <T> void decodeAndSet(
            DataComponentPatch.Builder builder,
            DataComponentType<T> type,
            NbtOps ops,
            NBTBase rawTag,
            Identifier componentId,
            StringReader reader,
            int valueStart
    ) throws CommandSyntaxException {
        var result = type.codec().parse(ops, rawTag);
        if (result.error().isPresent()) {
            reader.setCursor(valueStart);
            throw ERROR_INVALID_COMPONENT.createWithContext(reader, componentId, result.error().get().message());
        }
        builder.set(type, result.result().orElseThrow());
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        String remaining = builder.getRemaining();
        int openBracket = remaining.indexOf('[');
        int closeBracket = remaining.lastIndexOf(']');
        if (openBracket < 0 || closeBracket > openBracket) {
            return context.getSource().suggestRegistryElements(context, ITEM_REGISTRY, builder, item -> true);
        }
        int lastComma = remaining.lastIndexOf(',');
        int tokenStart = Math.max(openBracket, lastComma) + 1;
        while (tokenStart < remaining.length() && Character.isWhitespace(remaining.charAt(tokenStart))) {
            tokenStart++;
        }
        boolean isRemoval = tokenStart < remaining.length() && remaining.charAt(tokenStart) == '!';
        if (isRemoval) {
            tokenStart++;
        }
        String token = remaining.substring(tokenStart);
        if (token.indexOf('=') >= 0) {
            return Suggestions.empty();
        }
        var registryOpt = context.getSource().registries().lookupRegistry(Registries.DATA_COMPONENT_TYPE);
        if (registryOpt.isEmpty()) {
            return Suggestions.empty();
        }
        Registry<DataComponentType<?>> registry = registryOpt.get();
        SuggestionsBuilder sub = builder.createOffset(builder.getStart() + tokenStart);
        String lower = sub.getRemainingLowerCase();
        for (Identifier id : registry.keySet()) {
            DataComponentType<?> type = registry.getValue(id);
            if (type != null && !type.isTransient() && SuggestionContext.matchesIdentifier(lower, id)) {
                sub.suggest(isRemoval ? id.toString() : id + "=");
            }
        }
        return sub.buildFuture();
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<ItemArgument> type() {
        return TYPE;
    }
}
