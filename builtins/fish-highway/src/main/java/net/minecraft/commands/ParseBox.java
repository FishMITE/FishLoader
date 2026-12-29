package net.minecraft.commands;

import com.google.common.collect.Iterables;
import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.RedirectModifier;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ContextChain;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.CommandNode;
import java.util.Map;
import java.util.function.Predicate;
import javax.annotation.Nullable;

public class ParseBox extends CommandBox<ParseContext> {
    private ParseBox(CommandDispatcher<ParseContext> dispatcher) {
        super(dispatcher);
    }

    public static ParseBox fromFullTree(CommandDispatcher<CommandSourceStack> dispatcher) {
        return new ParseBox(new ParseNodeConverter().convert(dispatcher));
    }

    public Result parse(String commandString, ParseContext context) {
        return new Result(commandString, this.parseWithContext(commandString, context));
    }

    public Result parse(StringReader commandReader, ParseContext context) {
        return new Result(commandReader.getString(), this.parseWithContext(commandReader, context));
    }

    public Map<CommandNode<ParseContext>, String> getSmartUsage(Result result, ParseContext parseContext) {
        return this.getSmartUsage(Iterables.getLast(result.parseResults.getContext().getNodes()).getNode(), parseContext);
    }

    private static class ParseNodeConverter extends CommandBox.NodeConverter<CommandSourceStack, ParseContext> {
        @Override
        protected Predicate<ParseContext> convert(Predicate<CommandSourceStack> requirement) {
            return CommandBox.convertNodePermissionCheck(requirement);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected Command<ParseContext> convert(Command<CommandSourceStack> command) {
            return (Command<ParseContext>) loosen(command);
        }

        @Override
        @SuppressWarnings("unchecked")
        protected RedirectModifier<ParseContext> convert(RedirectModifier<CommandSourceStack> redirectModifier) {
            return (RedirectModifier<ParseContext>) loosen(redirectModifier);
        }

        @Override
        @Nullable
        protected SuggestionProvider<ParseContext> convert(SuggestionProvider<CommandSourceStack> customSuggestions) {
            return null;
        }
    }

    public static class Result {
        private final String commandString;
        private final ParseResults<ParseContext> parseResults;

        public Result(String commandString, ParseResults<ParseContext> parseResults) {
            this.commandString = commandString;
            this.parseResults = parseResults;
        }

        /** Resolve a replacement with the same tree, registry view and sender permissions. */
        public Result reparse(String input) {
            var context = parseResults.getContext();
            return new ParseBox(context.getDispatcher()).parse(Commands.trimOptionalPrefix(input), context.getSource());
        }

        public String commandString() {
            return this.commandString;
        }

        @SuppressWarnings("unchecked")
        public ContextChain<CommandSourceStack> unpack() throws CommandSyntaxException {
            Commands.validateParseResults(this.parseResults);
            CommandContext<ParseContext> parsedContext = this.parseResults.getContext().build(this.commandString);
            CommandContext<CommandSourceStack> originalTypeContext = (CommandContext<CommandSourceStack>) (CommandContext<?>) parsedContext;
            return ContextChain.tryFlatten(originalTypeContext)
                    .orElseThrow(() -> CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand().createWithContext(this.parseResults.getReader()));
        }

        public boolean isEmpty() {
            return this.parseResults.getContext().getNodes().isEmpty();
        }

        public ParseResults<ParseContext> getParseResults() {
            return this.parseResults;
        }
    }
}
