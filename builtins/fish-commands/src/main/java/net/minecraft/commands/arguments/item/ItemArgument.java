package net.minecraft.commands.arguments.item;

import com.mojang.brigadier.LiteralMessage;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Item;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class ItemArgument implements SerializableArgument<ItemInput> {
    public static final ResourceKey<Registry<Item>> ITEM_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("item"));
    public static final ItemArgument INSTANCE = new ItemArgument();
    public static final SerializableArgument.Type<ItemArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_UNKNOWN_ITEM =
            new DynamicCommandExceptionType(id -> new LiteralMessage("Unknown item '" + id + "'"));
    private static final List<String> EXAMPLES = List.of("stick", "minecraft:iron_ingot", "mite:mithril_ingot");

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
        if (reader.canRead() && reader.peek() == '[') {
            reader.skip();
            meta = reader.readInt();
            reader.expect(']');
        }
        var registryOpt = context.registries().lookupRegistry(ITEM_REGISTRY);
        if (registryOpt.isPresent()) {
            var holder = registryOpt.get().getHolder(id);
            if (holder.isPresent()) {
                return new ItemInput(holder.get(), meta);
            }
        }
        reader.setCursor(start);
        throw ERROR_UNKNOWN_ITEM.createWithContext(reader, id);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return context.getSource().suggestRegistryElements(context, ITEM_REGISTRY, builder, item -> true);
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
