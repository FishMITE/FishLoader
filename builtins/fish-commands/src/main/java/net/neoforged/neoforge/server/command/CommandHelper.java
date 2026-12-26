package net.neoforged.neoforge.server.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.LiteralCommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.Map;
import java.util.function.Function;
import net.minecraft.commands.CommandBox;
import net.minecraft.server.permissions.PermissionSetSupplier;

public final class CommandHelper {
    private CommandHelper() {}

    public static <S extends PermissionSetSupplier, T extends PermissionSetSupplier> void mergeCommandNode(
            CommandNode<S> sourceNode,
            CommandNode<T> resultNode,
            Map<CommandNode<S>, CommandNode<T>> sourceToResult,
            S canUse,
            Command<T> execute,
            Function<SuggestionProvider<S>, SuggestionProvider<T>> sourceToResultSuggestion
    ) {
        sourceToResult.put(sourceNode, resultNode);
        for (CommandNode<S> sourceChild : sourceNode.getChildren()) {
            if (sourceChild.canUse(canUse)) {
                resultNode.addChild(toResult(sourceChild, sourceToResult, canUse, execute, sourceToResultSuggestion));
            }
        }
    }

    private static <S extends PermissionSetSupplier, T extends PermissionSetSupplier> CommandNode<T> toResult(
            CommandNode<S> sourceNode,
            Map<CommandNode<S>, CommandNode<T>> sourceToResult,
            S canUse,
            Command<T> execute,
            Function<SuggestionProvider<S>, SuggestionProvider<T>> sourceToResultSuggestion
    ) {
        if (sourceToResult.containsKey(sourceNode)) {
            return sourceToResult.get(sourceNode);
        }

        ArgumentBuilder<T, ?> resultBuilder;
        switch (sourceNode) {
            case ArgumentCommandNode<S, ?> sourceArgument -> {
                RequiredArgumentBuilder<T, ?> resultArgumentBuilder =
                        RequiredArgumentBuilder.argument(sourceArgument.getName(), sourceArgument.getType());
                if (sourceArgument.getCustomSuggestions() != null) {
                    resultArgumentBuilder.suggests(sourceToResultSuggestion.apply(sourceArgument.getCustomSuggestions()));
                }
                resultBuilder = resultArgumentBuilder;
            }
            case LiteralCommandNode<S> sourceLiteral ->
                    resultBuilder = LiteralArgumentBuilder.literal(sourceLiteral.getLiteral());
            case RootCommandNode<S> _ -> {
                CommandNode<T> resultNode = new RootCommandNode<>();
                mergeCommandNode(sourceNode, resultNode, sourceToResult, canUse, execute, sourceToResultSuggestion);
                return resultNode;
            }
            default -> throw new IllegalStateException("Node type " + sourceNode + " is not a standard node type");
        }

        resultBuilder.requires(CommandBox.convertNodePermissionCheck(sourceNode.getRequirement()));

        if (sourceNode.getCommand() != null) {
            resultBuilder.executes(execute);
        }

        if (sourceNode.getRedirect() != null) {
            resultBuilder.redirect(toResult(sourceNode.getRedirect(), sourceToResult, canUse, execute, sourceToResultSuggestion));
        }

        CommandNode<T> resultNode = resultBuilder.build();
        mergeCommandNode(sourceNode, resultNode, sourceToResult, canUse, execute, sourceToResultSuggestion);
        return resultNode;
    }
}
