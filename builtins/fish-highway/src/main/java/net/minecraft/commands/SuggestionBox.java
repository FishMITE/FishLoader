package net.minecraft.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.RedirectModifier;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.server.permissions.PermissionSetSupplier;
import net.neoforged.neoforge.server.command.CommandHelper;

public class SuggestionBox extends CommandBox<SuggestionContext> {
    public static final Permission RESTRICTED_COMMAND = Permission.Atom.create("client/commands/restricted");
    public static final PermissionCheck RESTRICTED_COMMAND_CHECK = new PermissionCheck.Require(RESTRICTED_COMMAND);
    public static final PermissionSet ALLOW_RESTRICTED_COMMANDS = permission -> permission.equals(RESTRICTED_COMMAND);
    public static final SuggestionBox EMPTY = new SuggestionBox(new CommandDispatcher<>());

    public static final ClientboundCommandsPacket.NodeInspector<PermissionSetSupplier> COMMAND_NODE_INSPECTOR =
            new ClientboundCommandsPacket.NodeInspector<>() {
                private final PermissionSetSupplier noPermissionSource = () -> PermissionSet.NO_PERMISSIONS;

                @Override
                public boolean isExecutable(CommandNode<? extends PermissionSetSupplier> node) {
                    return node.getCommand() != null;
                }

                @Override
                public boolean isRestricted(CommandNode<? extends PermissionSetSupplier> node) {
                    return !CommandBox.canNodeRun(node, this.noPermissionSource);
                }
            };

    public static final ClientboundCommandsPacket.NodeBuilder<SuggestionContext> COMMAND_NODE_BUILDER =
            new ClientboundCommandsPacket.NodeBuilder<>() {
                @Override
                public ArgumentBuilder<SuggestionContext, ?> createLiteral(String id) {
                    return LiteralArgumentBuilder.literal(id);
                }

                @Override
                public ArgumentBuilder<SuggestionContext, ?> createArgument(
                        String id,
                        ArgumentType<?> argumentType,
                        @Nullable CustomSuggestion suggestion
                ) {
                    RequiredArgumentBuilder<SuggestionContext, ?> builder = RequiredArgumentBuilder.argument(id, argumentType);
                    if (suggestion != null) {
                        builder.suggests(suggestion.toBrigadier());
                    }
                    return builder;
                }

                @Override
                public ArgumentBuilder<SuggestionContext, ?> configure(
                        ArgumentBuilder<SuggestionContext, ?> builder,
                        boolean executable,
                        boolean restricted
                ) {
                    if (executable) {
                        builder.executes(ctx -> 0);
                    }
                    if (restricted) {
                        builder.requires(Commands.hasPermission(RESTRICTED_COMMAND_CHECK));
                    }
                    return builder;
                }
            };

    public SuggestionBox(CommandDispatcher<SuggestionContext> dispatcher) {
        super(dispatcher);
    }

    public static SuggestionBox fromFullTree(CommandDispatcher<CommandSourceStack> dispatcher) {
        return new SuggestionBox(new SuggestionNodeConverter().convert(dispatcher));
    }

    public static SuggestionBox fromPacket(ClientboundCommandsPacket packet) {
        return new SuggestionBox(new CommandDispatcher<>(packet.getRoot(COMMAND_NODE_BUILDER)));
    }

    public ClientboundCommandsPacket toPacket(SuggestionContext context) {
        return new ClientboundCommandsPacket(this.filteredRoot(context), COMMAND_NODE_INSPECTOR);
    }

    public RootCommandNode<SuggestionContext> filteredRoot(SuggestionContext context) {
        Map<CommandNode<SuggestionContext>, CommandNode<SuggestionContext>> copied = new IdentityHashMap<>();
        RootCommandNode<SuggestionContext> root = new RootCommandNode<>();
        CommandHelper.mergeCommandNode(this.dispatcher.getRoot(), root, copied, context, ctx -> 0, suggest -> suggest);
        return root;
    }

    public Result parse(StringReader commandReader, SuggestionContext context) {
        return new Result(this.parseWithContext(commandReader, context));
    }

    public Result parse(String commandString, SuggestionContext context) {
        return new Result(this.parseWithContext(commandString, context));
    }

    public class Result {
        private final ParseResults<SuggestionContext> parseResults;

        private Result(ParseResults<SuggestionContext> parseResults) {
            this.parseResults = parseResults;
        }

        public CompletableFuture<Suggestions> computeSuggestions(int cursorPosition) {
            return SuggestionBox.this.dispatcher.getCompletionSuggestions(this.parseResults, cursorPosition);
        }

        public CompletableFuture<Suggestions> computeSuggestions() {
            return SuggestionBox.this.dispatcher.getCompletionSuggestions(this.parseResults);
        }

        public ParseResults<SuggestionContext> parseResults() {
            return this.parseResults;
        }
    }

    private static class SuggestionNodeConverter extends CommandBox.NodeConverter<CommandSourceStack, SuggestionContext> {
        private final Command<SuggestionContext> commandPlaceholder = ctx -> {
            throw new IllegalStateException("Can't execute commands in suggestion mode");
        };
        private final RedirectModifier<SuggestionContext> redirectPlaceholder = ctx -> {
            throw new IllegalStateException("Can't execute redirections in suggestion mode");
        };

        @Override
        protected Predicate<SuggestionContext> convert(Predicate<CommandSourceStack> requirement) {
            return CommandBox.convertNodePermissionCheck(requirement);
        }

        @Override
        protected Command<SuggestionContext> convert(Command<CommandSourceStack> command) {
            return this.commandPlaceholder;
        }

        @Override
        protected RedirectModifier<SuggestionContext> convert(RedirectModifier<CommandSourceStack> redirectModifier) {
            return this.redirectPlaceholder;
        }

        @Override
        protected SuggestionProvider<SuggestionContext> convert(SuggestionProvider<CommandSourceStack> customSuggestions) {
            return CustomSuggestion.castOrThrow(customSuggestions).cast();
        }

        @Override
        protected ArgumentType<?> convert(ArgumentType<?> type) {
            return SerializableArgument.castOrThrow(type);
        }
    }
}
