package net.minecraft.commands;

import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.OptionalInt;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.neoforge.server.console.ConsoleCommandCompleter;
import org.junit.jupiter.api.Test;
import org.moddedmite.fishloader.builtin.highway.game.commands.network.CommandPayloadCodec;

import static org.junit.jupiter.api.Assertions.*;

class BuiltinCommandsTest {
    private static SuggestionContext suggestionContext(PermissionLevel level) {
        return new SuggestionContext() {
            @Override public Collection<String> onlinePlayerNames() { return List.of("Steve", "Alex"); }
            @Override @Nullable public MinecraftServer server() { return null; }
            @Override @Nullable public World level() { return null; }
            @Override @Nullable public Entity entity() { return null; }
            @Override public HolderLookup.Provider registries() { return HolderLookup.Provider.EMPTY; }
            @Override public PermissionSet permissions() { return PermissionSet.of(level); }
        };
    }

    private static CommandSourceStack testSource(PermissionLevel level, List<String> messages) {
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(ChatMessageComponent message) { messages.add(message.toJson()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new CommandSourceStack(
                sink,
                null,
                Vec3.createVectorHelper(0, 64, 0),
                0.0F,
                0.0F,
                null,
                PermissionSet.of(level),
                "Console",
                null,
                null,
                false,
                false
        );
    }

    @Test
    void allBuiltinCommandsRegisterSerializeAndRespectPermissions() throws Exception {
        Commands commands = new Commands(Commands.CommandSelection.ALL, CommandBuildContext.simple(HolderLookup.Provider.EMPTY));

        List<String> expectedRoots = List.of(
                "?", "effect", "enchant", "gamemode", "give", "help", "kill", "setblock", "summon", "teleport", "time", "tp"
        );
        for (String name : expectedRoots) {
            assertNotNull(commands.getDispatcher().getRoot().getChild(name), "Missing builtin command: " + name);
        }

        // Full builtin tree serializes and round-trips through gzip+chunked Packet250CustomPayload
        ClientboundCommandsPacket opPacket = commands.suggestionBox().toPacket(suggestionContext(PermissionLevel.DEV));
        var frames = CommandPayloadCodec.encodeCommandTree(opPacket);
        var assembler = new CommandPayloadCodec.TreeAssembler();
        ClientboundCommandsPacket decoded = null;
        for (var frame : frames) {
            var opt = assembler.accept(frame);
            if (opt.isPresent()) decoded = opt.get();
        }
        assertNotNull(decoded);
        SuggestionBox clientBox = SuggestionBox.fromPacket(decoded);
        for (String name : expectedRoots) {
            assertNotNull(clientBox.dispatcher().getRoot().getChild(name), "Missing synced command: " + name);
        }
        assertSame(
                clientBox.dispatcher().getRoot().getChild("teleport"),
                clientBox.dispatcher().getRoot().getChild("tp").getRedirect()
        );
        assertSame(
                clientBox.dispatcher().getRoot().getChild("help"),
                clientBox.dispatcher().getRoot().getChild("?").getRedirect()
        );

        // Non-OP player only receives /help
        SuggestionBox playerBox = SuggestionBox.fromPacket(commands.suggestionBox().toPacket(suggestionContext(PermissionLevel.EVERYONE)));
        assertNotNull(playerBox.dispatcher().getRoot().getChild("help"));
        assertNull(playerBox.dispatcher().getRoot().getChild("give"));
        assertNull(playerBox.dispatcher().getRoot().getChild("tp"));
        assertNull(playerBox.dispatcher().getRoot().getChild("time"));
    }

    @Test
    void builtinCommandsProvideModernSuggestionsAndHelpExecution() {
        Commands commands = new Commands(Commands.CommandSelection.ALL, CommandBuildContext.simple(HolderLookup.Provider.EMPTY));
        SuggestionContext opCtx = suggestionContext(PermissionLevel.DEV);

        Suggestions timeSet = commands.suggestionBox().parse("time set ", opCtx).computeSuggestions().join();
        assertEquals(List.of("day", "midnight", "night", "noon"),
                timeSet.getList().stream().map(Suggestion::getText).toList());

        Suggestions gm = commands.suggestionBox().parse("gamemode ", opCtx).computeSuggestions().join();
        assertEquals(List.of("adventure", "creative", "survival"),
                gm.getList().stream().map(Suggestion::getText).toList());

        SuggestionBox.Result tpParse = commands.suggestionBox().parse("tp @p 0 64 0 in ", opCtx);
        Suggestions tpDim = tpParse.computeSuggestions().join();
        List<String> dims = tpDim.getList().stream().map(Suggestion::getText).toList();
        assertTrue(dims.contains("minecraft:overworld"),
                "Expected minecraft:overworld in " + dims
                        + " | nodes=" + tpParse.parseResults().getContext().getLastChild().getNodes().stream().map(n -> n.getNode().getName()).toList()
                        + " | ex=" + tpParse.parseResults().getExceptions());
        assertTrue(dims.contains("mite:underworld"), "Expected mite:underworld in " + dims);

        Suggestions effectSub = commands.suggestionBox().parse("effect ", opCtx).computeSuggestions().join();
        assertEquals(List.of("clear", "give"),
                effectSub.getList().stream().map(Suggestion::getText).toList());

        // /help works for both root and specific subcommand
        List<String> helpOut = new ArrayList<>();
        OptionalInt rootHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.DEV, helpOut), "/help");
        assertTrue(rootHelp.isPresent());
        assertTrue(rootHelp.getAsInt() >= 10);
        assertFalse(helpOut.isEmpty());

        List<String> timeHelpOut = new ArrayList<>();
        OptionalInt timeHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.DEV, timeHelpOut), "/help time");
        assertEquals(OptionalInt.of(3), timeHelp);
        assertTrue(timeHelpOut.stream().anyMatch(s -> s.contains("/time set")));

        // /? routes through Brigadier for both bare and subcommand queries
        List<String> aliasRootHelpOut = new ArrayList<>();
        OptionalInt aliasRootHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.DEV, aliasRootHelpOut), "/?");
        assertEquals(rootHelp, aliasRootHelp);
        assertFalse(aliasRootHelpOut.isEmpty());

        List<String> aliasTimeHelpOut = new ArrayList<>();
        OptionalInt aliasTimeHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.DEV, aliasTimeHelpOut), "/? time");
        assertEquals(OptionalInt.of(3), aliasTimeHelp);
        assertTrue(aliasTimeHelpOut.stream().anyMatch(s -> s.contains("/time set")));

        // ConsoleCommandCompleter works with and without leading slash
        List<String> consoleWithoutSlash = ConsoleCommandCompleter.complete(commands.suggestionBox(), opCtx, "time ");
        assertEquals(List.of("add", "query", "set"), consoleWithoutSlash);

        List<String> consoleWithSlash = ConsoleCommandCompleter.complete(commands.suggestionBox(), opCtx, "/gamemode c");
        assertEquals(List.of("creative"), consoleWithSlash);
    }
}
