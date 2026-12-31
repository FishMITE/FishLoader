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
        return suggestionContext(level, HolderLookup.Provider.EMPTY);
    }

    private static SuggestionContext suggestionContext(PermissionLevel level, HolderLookup.Provider registries) {
        return new SuggestionContext() {
            @Override public Collection<String> onlinePlayerNames() { return List.of("Steve", "Alex"); }
            @Override @Nullable public MinecraftServer server() { return null; }
            @Override @Nullable public World level() { return null; }
            @Override @Nullable public Entity entity() { return null; }
            @Override public HolderLookup.Provider registries() { return registries; }
            @Override public PermissionSet permissions() { return PermissionSet.of(level); }
        };
    }

    private static HolderLookup.Provider timeRegistries() {
        var clocks = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.WORLD_CLOCK);
        var overworld = clocks.register(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_CLOCK,
                        net.minecraft.resources.Identifier.withDefaultNamespace("overworld")),
                new net.minecraft.world.clock.WorldClock(),
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        var customClock = clocks.register(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.WORLD_CLOCK,
                        net.minecraft.resources.Identifier.parse("demo:clock")),
                new net.minecraft.world.clock.WorldClock(),
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        clocks.freeze();
        var timelines = new net.minecraft.core.MappedRegistry<>(net.minecraft.core.registries.Registries.TIMELINE);
        timelines.register(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TIMELINE,
                        net.minecraft.resources.Identifier.withDefaultNamespace("day")),
                net.minecraft.world.timeline.Timeline.builder(overworld)
                        .setPeriodTicks(24000)
                        .addTimeMarker(net.minecraft.world.clock.ClockTimeMarkers.DAY, 1000, true)
                        .addTimeMarker(net.minecraft.world.clock.ClockTimeMarkers.NOON, 6000, true)
                        .addTimeMarker(net.minecraft.world.clock.ClockTimeMarkers.NIGHT, 13000, true)
                        .addTimeMarker(net.minecraft.world.clock.ClockTimeMarkers.MIDNIGHT, 18000, true)
                        .build(),
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        timelines.register(
                net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.TIMELINE,
                        net.minecraft.resources.Identifier.parse("demo:cycle")),
                net.minecraft.world.timeline.Timeline.builder(customClock)
                        .setPeriodTicks(12000)
                        .addTimeMarker(net.minecraft.resources.ResourceKey.create(
                                net.minecraft.world.clock.ClockTimeMarkers.ROOT_ID,
                                net.minecraft.resources.Identifier.parse("demo:dusk")), 9000, true)
                        .build(),
                net.minecraft.core.RegistrationInfo.BUILT_IN);
        timelines.freeze();
        return HolderLookup.Provider.create(clocks, timelines);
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
        ClientboundCommandsPacket opPacket = commands.suggestionBox().toPacket(suggestionContext(PermissionLevel.OWNERS));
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
        SuggestionBox playerBox = SuggestionBox.fromPacket(commands.suggestionBox().toPacket(suggestionContext(PermissionLevel.ALL)));
        assertNotNull(playerBox.dispatcher().getRoot().getChild("help"));
        assertNull(playerBox.dispatcher().getRoot().getChild("give"));
        assertNull(playerBox.dispatcher().getRoot().getChild("tp"));
        assertNull(playerBox.dispatcher().getRoot().getChild("time"));
    }

    @Test
    void builtinCommandsProvideModernSuggestionsAndHelpExecution() {
        Commands commands = new Commands(Commands.CommandSelection.ALL, CommandBuildContext.simple(HolderLookup.Provider.EMPTY));
        SuggestionContext opCtx = suggestionContext(PermissionLevel.OWNERS, timeRegistries());

        Suggestions timeSet = commands.suggestionBox().parse("time set ", opCtx).computeSuggestions().join();
        assertEquals(List.of("day", "demo:dusk", "midnight", "night", "noon"),
                timeSet.getList().stream().map(Suggestion::getText).toList());

        Suggestions clockSet = commands.suggestionBox().parse("time of minecraft:overworld set ", opCtx).computeSuggestions().join();
        assertEquals(List.of("day", "midnight", "night", "noon"),
                clockSet.getList().stream().map(Suggestion::getText).toList());

        Suggestions customClockSet = commands.suggestionBox().parse("time of demo:clock set ", opCtx).computeSuggestions().join();
        assertEquals(List.of("demo:dusk"),
                customClockSet.getList().stream().map(Suggestion::getText).toList());

        // TimeArgument supports d/s/t suffixes in /time set and /time add
        var dispatcher = commands.getDispatcher();
        var src = testSource(PermissionLevel.OWNERS, new ArrayList<>());
        assertEquals(24000, net.minecraft.commands.arguments.TimeArgument.getTime(
                dispatcher.parse("time set 1d", src).getContext().build("time set 1d"), "time"));
        assertEquals(400, net.minecraft.commands.arguments.TimeArgument.getTime(
                dispatcher.parse("time add 20s", src).getContext().build("time add 20s"), "time"));
        assertEquals(5, net.minecraft.commands.arguments.TimeArgument.getTime(
                dispatcher.parse("time add 5t", src).getContext().build("time add 5t"), "time"));
        assertNotNull(dispatcher.getRoot().getChild("time").getChild("of").getChild("clock").getChild("pause"));
        assertNotNull(dispatcher.getRoot().getChild("time").getChild("of").getChild("clock").getChild("resume"));
        assertNotNull(dispatcher.getRoot().getChild("time").getChild("of").getChild("clock").getChild("rate"));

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
        OptionalInt rootHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.OWNERS, helpOut), "/help");
        assertTrue(rootHelp.isPresent());
        assertTrue(rootHelp.getAsInt() >= 10);
        assertFalse(helpOut.isEmpty());

        List<String> timeHelpOut = new ArrayList<>();
        OptionalInt timeHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.OWNERS, timeHelpOut), "/help time");
        assertEquals(OptionalInt.of(7), timeHelp);
        assertTrue(timeHelpOut.stream().anyMatch(s -> s.contains("/time set")));

        // /? routes through Brigadier for both bare and subcommand queries
        List<String> aliasRootHelpOut = new ArrayList<>();
        OptionalInt aliasRootHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.OWNERS, aliasRootHelpOut), "/?");
        assertEquals(rootHelp, aliasRootHelp);
        assertFalse(aliasRootHelpOut.isEmpty());

        List<String> aliasTimeHelpOut = new ArrayList<>();
        OptionalInt aliasTimeHelp = commands.tryPerformPrefixedCommand(testSource(PermissionLevel.OWNERS, aliasTimeHelpOut), "/? time");
        assertEquals(OptionalInt.of(7), aliasTimeHelp);
        assertTrue(aliasTimeHelpOut.stream().anyMatch(s -> s.contains("/time set")));

        // ConsoleCommandCompleter works with and without leading slash
        List<String> consoleWithoutSlash = ConsoleCommandCompleter.complete(commands.suggestionBox(), opCtx, "time ");
        assertEquals(List.of("add", "of", "pause", "query", "rate", "resume", "set"), consoleWithoutSlash);

        List<String> consoleWithSlash = ConsoleCommandCompleter.complete(commands.suggestionBox(), opCtx, "/gamemode c");
        assertEquals(List.of("creative"), consoleWithSlash);
    }
}
