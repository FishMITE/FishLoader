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
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.lang.ScopedValue.CallableOp;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.server.permissions.PermissionProviderCheck;
import net.minecraft.server.permissions.PermissionSetSupplier;

public class CommandBox<C extends ParseContext> {
    private static final ScopedValue<ParseContext> CONTEXT = ScopedValue.newInstance();
    private static final Predicate<?> DEFAULT_ARGUMENT_PREDICATE = LiteralArgumentBuilder.literal("test").getRequirement();
    protected final CommandDispatcher<C> dispatcher;

    protected CommandBox(CommandDispatcher<C> dispatcher) {
        this.dispatcher = dispatcher;
    }

    public static boolean canNodeRun(CommandNode<? extends PermissionSetSupplier> node, PermissionSetSupplier context) {
        if (node instanceof RootCommandNode) {
            return true;
        }
        Predicate<? extends PermissionSetSupplier> requirement = node.getRequirement();
        if (requirement instanceof PermissionProviderCheck<?> check) {
            return check.cast().test(context);
        }
        if (requirement == DEFAULT_ARGUMENT_PREDICATE) {
            return true;
        }
        if (requirement instanceof CustomSourcePredicate<?> custom) {
            return custom.testSupplier(context);
        }
        return false;
    }

    @SuppressWarnings("unchecked")
    public static <T extends PermissionSetSupplier> Predicate<T> convertNodePermissionCheck(
            Predicate<? extends PermissionSetSupplier> original
    ) {
        if (original instanceof PermissionProviderCheck<?> check) {
            return check.cast();
        }
        if (original == DEFAULT_ARGUMENT_PREDICATE) {
            return PermissionProviderCheck.ALWAYS_PASS.cast();
        }
        if (original instanceof CustomSourcePredicate<?> custom) {
            return (Predicate<T>) custom;
        }
        return new CustomSourcePredicate<>((Predicate<CommandSourceStack>) original);
    }

    protected static <T> T runWithParseContext(CallableOp<T, RuntimeException> action, ParseContext context) {
        return ScopedValue.where(CONTEXT, context).call(action);
    }

    protected static void runWithParseContext(Runnable action, ParseContext context) {
        ScopedValue.where(CONTEXT, context).run(action);
    }

    public static ParseContext grabParseContext() {
        return CONTEXT.get();
    }

    protected ParseResults<C> parseWithContext(String commandString, C context) {
        return runWithParseContext(() -> this.dispatcher.parse(commandString, context), context);
    }

    protected ParseResults<C> parseWithContext(StringReader commandString, C context) {
        return runWithParseContext(() -> this.dispatcher.parse(commandString, context), context);
    }

    @SuppressWarnings("unchecked")
    public Map<CommandNode<C>, String> getSmartUsage(CommandNode<? extends C> node, C context) {
        CommandNode<C> exactContextType = (CommandNode<C>) node;
        return this.dispatcher.getSmartUsage(exactContextType, context);
    }

    public CommandDispatcher<C> dispatcher() {
        return this.dispatcher;
    }

    private record CustomSourcePredicate<T extends PermissionSetSupplier>(Predicate<CommandSourceStack> delegate)
            implements Predicate<T> {
        @Override
        public boolean test(T supplier) {
            return testSupplier(supplier);
        }

        boolean testSupplier(PermissionSetSupplier supplier) {
            if (supplier instanceof CommandSourceStack stack) {
                return this.delegate.test(stack);
            }
            if (supplier instanceof ParseContext parseContext && parseContext.commandSourceStack() != null) {
                return this.delegate.test(parseContext.commandSourceStack());
            }
            return false;
        }
    }

    public abstract static class NodeConverter<I extends PermissionSetSupplier, O extends PermissionSetSupplier> {
        private final Map<CommandNode<I>, CommandNode<O>> clonedNodes = new IdentityHashMap<>();
        private final List<CommandNode<I>> postponedNodes = new ArrayList<>();

        public CommandDispatcher<O> convert(CommandDispatcher<I> input) {
            return new CommandDispatcher<>(this.convert(input.getRoot()));
        }

        public RootCommandNode<O> convert(RootCommandNode<I> input) {
            RootCommandNode<O> output = new RootCommandNode<>();
            this.clonedNodes.put(input, output);

            for (CommandNode<I> child : input.getChildren()) {
                this.discoverNodes(child);
            }

            for (CommandNode<I> postponedNode : this.postponedNodes) {
                this.resolvePostponedNodes(postponedNode);
            }

            this.clonedNodes.forEach(this::linkNodes);
            return output;
        }

        private void discoverNodes(CommandNode<I> input) {
            CommandNode<I> redirect = input.getRedirect();

            for (CommandNode<I> child : input.getChildren()) {
                this.discoverNodes(child);
            }

            CommandNode<O> convertedRedirect = null;
            if (redirect != null) {
                convertedRedirect = this.clonedNodes.get(redirect);
                if (convertedRedirect == null) {
                    this.postponedNodes.add(input);
                    return;
                }
            }

            this.cloneNode(input, convertedRedirect);
        }

        private void resolvePostponedNodes(CommandNode<I> input) {
            CommandNode<O> convertedRedirect = this.clonedNodes.get(input.getRedirect());
            if (convertedRedirect == null) {
                throw new UnsupportedOperationException("Double redirect or hidden subtree detected");
            }

            this.cloneNode(input, convertedRedirect);
        }

        private void cloneNode(CommandNode<I> input, @Nullable CommandNode<O> convertedRedirect) {
            ArgumentBuilder<O, ?> output = this.convertTypeSpecific(input);
            Predicate<O> convertedPredicate = this.convert(input.getRequirement());
            if (convertedPredicate != null) {
                output.requires(convertedPredicate);
            }

            Command<I> command = input.getCommand();
            if (command != null) {
                output.executes(this.convert(command));
            }

            if (convertedRedirect != null) {
                RedirectModifier<I> redirectModifier = input.getRedirectModifier();
                RedirectModifier<O> convertedRedirectModifier = redirectModifier != null ? this.convert(redirectModifier) : null;
                output.forward(convertedRedirect, convertedRedirectModifier, input.isFork());
            }

            this.clonedNodes.put(input, output.build());
        }

        private void linkNodes(CommandNode<I> input, CommandNode<O> output) {
            for (CommandNode<I> child : input.getChildren()) {
                CommandNode<O> clonedChild = this.clonedNodes.get(child);
                if (clonedChild == null) {
                    throw new IllegalStateException("Missing converted child node: " + child.getName());
                }

                output.addChild(clonedChild);
            }
        }

        private ArgumentBuilder<O, ?> convertTypeSpecific(CommandNode<I> input) {
            return switch (input) {
                case ArgumentCommandNode<I, ?> argument -> {
                    RequiredArgumentBuilder<O, ?> result = RequiredArgumentBuilder.argument(argument.getName(), this.convert(argument.getType()));
                    SuggestionProvider<I> customSuggestions = argument.getCustomSuggestions();
                    if (customSuggestions != null) {
                        result.suggests(this.convert(customSuggestions));
                    }

                    yield result;
                }
                case LiteralCommandNode<I> literal -> LiteralArgumentBuilder.literal(literal.getName());
                default -> throw new UnsupportedOperationException("Unknown node " + input);
            };
        }

        @Nullable
        protected abstract Predicate<O> convert(Predicate<I> requirement);

        @Nullable
        protected abstract Command<O> convert(Command<I> command);

        @Nullable
        protected abstract RedirectModifier<O> convert(RedirectModifier<I> redirectModifier);

        @Nullable
        protected abstract SuggestionProvider<O> convert(SuggestionProvider<I> customSuggestions);

        protected ArgumentType<?> convert(ArgumentType<?> type) {
            return type;
        }

        protected static Command<?> loosen(Command<?> input) {
            return input;
        }

        protected static RedirectModifier<?> loosen(RedirectModifier<?> input) {
            return input;
        }
    }
}
