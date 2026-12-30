package net.minecraft.commands.arguments.blocks;

import org.moddedmite.fishloader.builtin.highway.game.commands.TranslatableMessage;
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
import net.minecraft.Block;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.IdentifierArgument;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;

public final class BlockStateArgument implements SerializableArgument<BlockInput> {
    public static final ResourceKey<Registry<Block>> BLOCK_REGISTRY =
            ResourceKey.createRegistryKey(Identifier.withDefaultNamespace("block"));
    public static final BlockStateArgument INSTANCE = new BlockStateArgument();
    public static final SerializableArgument.Type<BlockStateArgument> TYPE = SerializableArgument.singletonType(INSTANCE);
    private static final DynamicCommandExceptionType ERROR_UNKNOWN_BLOCK =
            new DynamicCommandExceptionType(id -> TranslatableMessage.of("argument.block.id.invalid", "Unknown block '" + id + "'", id));
    private static final List<String> EXAMPLES = List.of("stone", "minecraft:stone", "minecraft:planks[1]");

    private BlockStateArgument() {}

    public static ArgumentType<BlockInput> block() {
        return INSTANCE.toBrigadier();
    }

    public static BlockInput getBlock(CommandContext<?> context, String name) {
        return context.getArgument(name, BlockInput.class);
    }

    @Override
    public BlockInput parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        int start = reader.getCursor();
        Identifier id = IdentifierArgument.INSTANCE.parse(reader);
        int meta = 0;
        if (reader.canRead() && reader.peek() == '[') {
            reader.skip();
            meta = reader.readInt();
            reader.expect(']');
        }
        var registryOpt = context.registries().lookupRegistry(BLOCK_REGISTRY);
        if (registryOpt.isPresent()) {
            var holder = registryOpt.get().getHolder(id);
            if (holder.isPresent()) {
                return new BlockInput(holder.get(), meta);
            }
        }
        reader.setCursor(start);
        throw ERROR_UNKNOWN_BLOCK.createWithContext(reader, id);
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        return context.getSource().suggestRegistryElements(context, BLOCK_REGISTRY, builder, block -> true);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<BlockStateArgument> type() {
        return TYPE;
    }
}
