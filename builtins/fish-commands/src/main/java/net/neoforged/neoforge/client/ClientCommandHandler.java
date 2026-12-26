package net.neoforged.neoforge.client;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.IdentityHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.EnumChatFormatting;
import net.minecraft.Minecraft;
import net.minecraft.Vec3;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSource;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ParseBox;
import net.minecraft.commands.ParseContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.AskServer;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.server.command.CommandHelper;

public final class ClientCommandHandler {
    private static volatile CommandDispatcher<CommandSourceStack> commands = new CommandDispatcher<>();
    private static volatile ParseBox parseBox = ParseBox.fromFullTree(commands);
    private static volatile CommandBuildContext buildContext = CommandBuildContext.builtin();

    private ClientCommandHandler() {}

    public static SuggestionBox mergeServerCommands(SuggestionBox serverBox, CommandBuildContext context) {
        buildContext = context;
        CommandDispatcher<CommandSourceStack> registered = new CommandDispatcher<>();
        NeoForge.EVENT_BUS.post(new RegisterClientCommandsEvent(registered, context));

        CommandDispatcher<CommandSourceStack> isolatedClient = new CommandDispatcher<>();
        copy(registered.getRoot(), isolatedClient.getRoot());
        commands = isolatedClient;
        parseBox = ParseBox.fromFullTree(isolatedClient);

        CommandDispatcher<SuggestionContext> merged = new CommandDispatcher<>();
        copy(serverBox.dispatcher().getRoot(), merged.getRoot());

        SuggestionBox clientSuggestionBox = SuggestionBox.fromFullTree(isolatedClient);
        SuggestionContext clientFilter = new SuggestionContext() {
            @Override
            public java.util.Collection<String> onlinePlayerNames() { return java.util.List.of(); }
            @Override
            @Nullable public net.minecraft.server.MinecraftServer server() { return null; }
            @Override
            @Nullable public net.minecraft.World level() { return null; }
            @Override
            @Nullable public net.minecraft.Entity entity() { return null; }
            @Override
            public net.minecraft.core.HolderLookup.Provider registries() { return context.registries(); }
            @Override
            public PermissionSet permissions() { return PermissionSet.ALL_PERMISSIONS; }
        };

        CommandHelper.mergeCommandNode(
                clientSuggestionBox.dispatcher().getRoot(),
                merged.getRoot(),
                new IdentityHashMap<>(),
                clientFilter,
                ctx -> 0,
                suggestions -> {
                    CustomSuggestion custom = CustomSuggestion.unwrapOrThrow(suggestions);
                    if (custom.serializable().type() == AskServer.TYPE) {
                        return (ctx, builder) -> {
                            StringReader reader = new StringReader(ctx.getInput());
                            if (reader.canRead() && reader.peek() == '/') {
                                reader.skip();
                            }
                            ParseResults<SuggestionContext> parsed = clientSuggestionBox.parse(reader, ctx.getSource()).parseResults();
                            return clientSuggestionBox.dispatcher().getCompletionSuggestions(parsed);
                        };
                    }
                    return custom.toBrigadier();
                }
        );

        return new SuggestionBox(merged);
    }

    public static CommandDispatcher<CommandSourceStack> getDispatcher() {
        return commands;
    }

    public static ClientCommandSourceStack getSource() {
        Minecraft mc = Minecraft.getMinecraft();
        EntityClientPlayerMP player = mc != null ? mc.thePlayer : null;
        CommandSource sink = new CommandSource() {
            @Override
            public void sendSystemMessage(ChatMessageComponent message) {
                if (mc != null && mc.ingameGUI != null && mc.ingameGUI.getChatGUI() != null) {
                    mc.ingameGUI.getChatGUI().printChatMessage(message.toStringWithFormatting(true));
                }
            }

            @Override
            public boolean acceptsSuccess() {
                return true;
            }

            @Override
            public boolean acceptsFailure() {
                return true;
            }

            @Override
            public boolean shouldInformAdmins() {
                return false;
            }
        };
        Vec3 pos = player != null ? Vec3.createVectorHelper(player.posX, player.posY, player.posZ)
                : Vec3.createVectorHelper(0.0D, 0.0D, 0.0D);
        float yaw = player != null ? player.rotationYaw : 0.0F;
        float pitch = player != null ? player.rotationPitch : 0.0F;
        String name = player != null ? player.getEntityName() : "Client";
        return new ClientCommandSourceStack(sink, pos, yaw, pitch, PermissionSet.ALL_PERMISSIONS, name, player);
    }

    /**
     * Attempts to execute a client command (without leading slash).
     * Returns {@code true} if handled on the client, {@code false} to forward to the server.
     */
    public static boolean runCommand(String rawCommand) {
        return runCommand(rawCommand, getSource());
    }

    public static boolean runCommand(String rawCommand, CommandSourceStack source) {
        String command = Commands.trimOptionalPrefix(rawCommand);
        if (command.isEmpty()) {
            return false;
        }
        ParseBox.Result parsed = parseBox.parse(command, ParseContext.of(source, buildContext.registries()));
        if (parsed.isEmpty()) {
            return false;
        }
        try {
            var chain = parsed.unpack();
            chain.executeAll(source, (ctx, success, result) -> {});
            return true;
        } catch (CommandSyntaxException syntax) {
            if (syntax.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand()
                    || syntax.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownArgument()) {
                return false;
            }
            source.sendFailure(syntax.getRawMessage().getString());
            if (syntax.getInput() != null && syntax.getCursor() >= 0) {
                int cursor = Math.min(syntax.getInput().length(), syntax.getCursor());
                StringBuilder snippet = new StringBuilder();
                if (cursor > 10) snippet.append("...");
                snippet.append(syntax.getInput(), Math.max(0, cursor - 10), cursor);
                ChatMessageComponent details = ChatMessageComponent.createFromText(snippet.toString())
                        .setColor(EnumChatFormatting.GRAY);
                if (cursor < syntax.getInput().length()) {
                    details.appendComponent(ChatMessageComponent.createFromText(syntax.getInput().substring(cursor))
                            .setColor(EnumChatFormatting.RED)
                            .setUnderline(true));
                }
                details.appendComponent(ChatMessageComponent.createFromText("<--[HERE]")
                        .setColor(EnumChatFormatting.RED)
                        .setItalic(true));
                source.sendSystemMessage(details);
            }
            return true;
        } catch (Exception e) {
            String msg = e.getMessage() == null ? e.getClass().getName() : e.getMessage();
            source.sendFailure("Command failed: " + msg);
            return true;
        }
    }

    private static <S> void copy(CommandNode<S> sourceNode, CommandNode<S> resultNode) {
        Map<CommandNode<S>, CommandNode<S>> copied = new IdentityHashMap<>();
        copied.put(sourceNode, resultNode);
        for (CommandNode<S> child : sourceNode.getChildren()) {
            resultNode.addChild(copyNode(child, copied));
        }
    }

    private static <S> CommandNode<S> copyNode(CommandNode<S> sourceNode, Map<CommandNode<S>, CommandNode<S>> copied) {
        CommandNode<S> existing = copied.get(sourceNode);
        if (existing != null) {
            return existing;
        }
        ArgumentBuilder<S, ?> builder = sourceNode.createBuilder();
        if (sourceNode.getRedirect() != null) {
            builder.redirect(copyNode(sourceNode.getRedirect(), copied));
        }
        CommandNode<S> result = builder.build();
        copied.put(sourceNode, result);
        for (CommandNode<S> child : sourceNode.getChildren()) {
            result.addChild(copyNode(child, copied));
        }
        return result;
    }
}
