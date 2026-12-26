package net.minecraft.commands.arguments;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Entity;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.arguments.selector.EntitySelectorParser;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.codec.StreamCodec;

public record EntityArgument(boolean single, boolean playersOnly) implements SerializableArgument<EntitySelector> {
    private static final int FLAG_SINGLE = 1;
    private static final int FLAG_PLAYERS_ONLY = 2;
    private static final List<String> EXAMPLES = List.of("Player", "0123", "@e", "@e[type=Zombie]", "@p", "@s");

    public static final SerializableArgument.Type<EntityArgument> TYPE = new SerializableArgument.Type<>(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.BOOL.fieldOf("single").forGetter(EntityArgument::single),
                    Codec.BOOL.fieldOf("players_only").forGetter(EntityArgument::playersOnly)
            ).apply(i, EntityArgument::new)),
            StreamCodec.ofIO((out, v) -> {
                int flags = (v.single ? FLAG_SINGLE : 0) | (v.playersOnly ? FLAG_PLAYERS_ONLY : 0);
                out.writeByte(flags);
            }, in -> {
                int flags = in.readByte();
                return new EntityArgument((flags & FLAG_SINGLE) != 0, (flags & FLAG_PLAYERS_ONLY) != 0);
            })
    );

    public static ArgumentType<EntitySelector> entity() {
        return new EntityArgument(true, false).toBrigadier();
    }

    public static ArgumentType<EntitySelector> entities() {
        return new EntityArgument(false, false).toBrigadier();
    }

    public static ArgumentType<EntitySelector> player() {
        return new EntityArgument(true, true).toBrigadier();
    }

    public static ArgumentType<EntitySelector> players() {
        return new EntityArgument(false, true).toBrigadier();
    }

    public static Entity getEntity(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, EntitySelector.class).findSingleEntity(context.getSource());
    }

    public static Collection<? extends Entity> getEntities(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        Collection<? extends Entity> entities = getOptionalEntities(context, name);
        if (entities.isEmpty()) {
            throw EntitySelector.NO_ENTITIES_FOUND.create();
        }
        return entities;
    }

    public static Collection<? extends Entity> getOptionalEntities(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, EntitySelector.class).findEntities(context.getSource());
    }

    public static ServerPlayer getPlayer(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, EntitySelector.class).findSinglePlayer(context.getSource());
    }

    public static Collection<ServerPlayer> getPlayers(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        Collection<ServerPlayer> players = getOptionalPlayers(context, name);
        if (players.isEmpty()) {
            throw EntitySelector.NO_PLAYERS_FOUND.create();
        }
        return players;
    }

    public static Collection<ServerPlayer> getOptionalPlayers(CommandContext<CommandSourceStack> context, String name) throws CommandSyntaxException {
        return context.getArgument(name, EntitySelector.class).findPlayers(context.getSource());
    }

    @Override
    public EntitySelector parse(StringReader reader, ParseContext context) throws CommandSyntaxException {
        EntitySelectorParser parser = new EntitySelectorParser(reader, context.allowsSelectors());
        EntitySelector selector = parser.parse();
        if (selector.getMaxResults() > 1 && this.single) {
            throw (this.playersOnly ? EntitySelector.ERROR_NOT_SINGLE_PLAYER : EntitySelector.ERROR_NOT_SINGLE_ENTITY).createWithContext(reader);
        }
        if (selector.includesEntities() && this.playersOnly && !selector.isSelfSelector()) {
            throw EntitySelector.ERROR_ONLY_PLAYERS_ALLOWED.createWithContext(reader);
        }
        return selector;
    }

    @Override
    public CompletableFuture<Suggestions> listSuggestions(CommandContext<? extends SuggestionContext> context, SuggestionsBuilder builder) {
        StringReader reader = new StringReader(builder.getInput());
        reader.setCursor(builder.getStart());
        SuggestionContext sugCtx = context.getSource();
        EntitySelectorParser parser = new EntitySelectorParser(reader, sugCtx.allowsSelectors());
        try {
            parser.parse();
        } catch (CommandSyntaxException ignored) {
        }
        return parser.fillSuggestions(builder, sugCtx);
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }

    @Override
    public SerializableArgument.Type<EntityArgument> type() {
        return TYPE;
    }
}
