package org.moddedmite.fishloader.builtin.highway.game.commands.network;

import org.moddedmite.fishloader.builtin.highway.api.BuiltinPayloadSender;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.CommandHandler;
import net.minecraft.ICommandManager;
import net.minecraft.Packet250CustomPayload;
import net.minecraft.ServerPlayer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.network.protocol.game.ClientboundCommandSuggestionsPacket;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.network.protocol.game.ServerboundCommandSuggestionPacket;
import net.minecraft.server.MinecraftServer;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandBridge;
import org.moddedmite.fishloader.builtin.highway.game.commands.CommandsAccess;

public final class ServerCommandNetwork {
    private ServerCommandNetwork() {}

    public static void sendCommands(ServerPlayer player) {
        if (player == null || player.playerNetServerHandler == null) {
            return;
        }
        MinecraftServer server = player.mcServer != null ? player.mcServer : MinecraftServer.getServer();
        if (server == null) {
            return;
        }
        ICommandManager manager = server.getCommandManager();
        if (!(manager instanceof CommandsAccess access) || !(manager instanceof CommandHandler handler)) {
            return;
        }
        Commands commands = access.fish$getCommands();
        SuggestionBox combined = CommandBridge.buildCombinedSuggestionBox(commands, handler);
        ServerPlayerSuggestionContext context = new ServerPlayerSuggestionContext(player, commands.buildContext().registries());
        ClientboundCommandsPacket packet = combined.toPacket(context);
        try {
            if (player.playerNetServerHandler.netManager instanceof BuiltinPayloadSender sender
                    && sender.highway$sendBuiltin(BuiltinPayloadSender.TREE,
                            CommandPayloadCodec.gzipEncode(packet, ClientboundCommandsPacket.STREAM_CODEC))) return;
            for (Packet250CustomPayload frame : CommandPayloadCodec.encodeCommandTree(packet)) {
                player.playerNetServerHandler.sendPacketToPlayer(frame);
            }
        } catch (IOException ignored) {
        }
    }

    public static boolean handleCustomPayload(ServerPlayer player, Packet250CustomPayload packet) {
        if (!CommandPayloadCodec.CHANNEL_SUGGEST_REQ.equals(packet.channel)) {
            return false;
        }
        if (player == null || player.playerNetServerHandler == null) {
            return true;
        }
        try {
            ServerboundCommandSuggestionPacket request = CommandPayloadCodec.decodeSuggestionRequest(packet);
            Suggestions suggestions = computeServerSuggestions(player, request.command());
            ClientboundCommandSuggestionsPacket response = ClientboundCommandSuggestionsPacket.from(request.id(), suggestions);
            var reply = CommandPayloadCodec.encodeSuggestionResponse(response);
            if (!(player.playerNetServerHandler.netManager instanceof BuiltinPayloadSender sender)
                    || !sender.highway$sendBuiltin(reply.channel, reply.data))
                player.playerNetServerHandler.sendPacketToPlayer(reply);
        } catch (IOException | RuntimeException ignored) {
        }
        return true;
    }

    public static Suggestions computeServerSuggestions(ServerPlayer player, String rawCommand) {
        MinecraftServer server = player.mcServer != null ? player.mcServer : MinecraftServer.getServer();
        if (server == null) {
            return Suggestions.empty().join();
        }
        ICommandManager manager = server.getCommandManager();
        if (!(manager instanceof CommandsAccess access) || !(manager instanceof CommandHandler handler)) {
            return Suggestions.empty().join();
        }
        Commands commands = access.fish$getCommands();
        String input = rawCommand == null ? "" : rawCommand;
        int offset = input.startsWith("/") ? 1 : 0;
        String clean = input.substring(offset);

        ServerPlayerSuggestionContext context = new ServerPlayerSuggestionContext(player, commands.buildContext().registries());
        Suggestions brigadier = commands.suggestionBox().parse(clean, context).computeSuggestions(clean.length()).join();

        Map<String, Suggestion> merged = new LinkedHashMap<>();
        StringRange range = brigadier.isEmpty() ? lastWordRange(input) : shiftRange(brigadier.getRange(), offset);
        for (Suggestion s : brigadier.getList()) {
            Suggestion shifted = new Suggestion(shiftRange(s.getRange(), offset), s.getText(), s.getTooltip());
            merged.putIfAbsent(shifted.getText(), shifted);
        }

        if (merged.isEmpty()) {
            List<?> legacy = handler.getPossibleCommands(player, clean);
            if (legacy != null) {
                StringRange legacyRange = lastWordRange(input);
                for (Object item : legacy) {
                    if (item != null) {
                        String text = item.toString();
                        merged.putIfAbsent(text, new Suggestion(legacyRange, text));
                    }
                }
                range = legacyRange;
            }
        }
        return new Suggestions(range, new ArrayList<>(merged.values()));
    }

    private static StringRange shiftRange(StringRange range, int offset) {
        return offset == 0 ? range : StringRange.between(range.getStart() + offset, range.getEnd() + offset);
    }

    private static StringRange lastWordRange(String input) {
        int end = input.length();
        int start = input.lastIndexOf(' ') + 1;
        if (start == 0 && input.startsWith("/")) {
            start = 1;
        }
        return StringRange.between(Math.min(start, end), end);
    }
}
