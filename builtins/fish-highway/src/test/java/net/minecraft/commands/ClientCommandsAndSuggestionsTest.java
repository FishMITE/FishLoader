package net.minecraft.commands;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.suggestion.Suggestions;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatMessageComponent;
import net.minecraft.Entity;
import net.minecraft.EnumChatFormatting;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.client.gui.components.CommandSuggestions;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.core.HolderLookup;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.permissions.PermissionSet;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.ClientCommandSourceStack;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ClientCommandsAndSuggestionsTest {
    private static SuggestionContext stubSuggestionContext() {
        return new SuggestionContext() {
            @Override
            public Collection<String> onlinePlayerNames() { return List.of("Steve"); }
            @Override
            @Nullable public MinecraftServer server() { return null; }
            @Override
            @Nullable public World level() { return null; }
            @Override
            @Nullable public Entity entity() { return null; }
            @Override
            public HolderLookup.Provider registries() { return HolderLookup.Provider.EMPTY; }
            @Override
            public PermissionSet permissions() { return PermissionSet.ALL_PERMISSIONS; }
        };
    }

    private static ClientCommandSourceStack clientSource(List<String> messages) {
        CommandSource sink = new CommandSource() {
            @Override public void sendSystemMessage(ChatMessageComponent message) { messages.add(message.toString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        return new ClientCommandSourceStack(
                sink,
                Vec3.createVectorHelper(0, 64, 0),
                0.0F,
                0.0F,
                PermissionSet.ALL_PERMISSIONS,
                "ClientTester",
                null
        );
    }

    @Test
    void clientCommandsMergeWithServerTreeAndExecuteLocally() {
        AtomicReference<String> executed = new AtomicReference<>();
        Consumer<RegisterClientCommandsEvent> listener = event -> {
            event.getDispatcher().register(Commands.literal("cinfo")
                    .then(Commands.argument("topic", StringArgument.word())
                            .suggests(SuggestionProviders.serverOnly((server, ctx, builder) ->
                                    SuggestionContext.suggest(List.of("fps", "coords"), builder)))
                            .executes(ctx -> {
                                executed.set(StringArgument.getString(ctx, "topic"));
                                return 1;
                            })));
        };

        Commands serverCommands = new Commands(CommandBuildContext.simple(HolderLookup.Provider.EMPTY), d ->
                d.register(Commands.literal("server_cmd").executes(ctx -> 1)));

        NeoForge.EVENT_BUS.addListener(listener);
        try {
            SuggestionBox merged = ClientCommandHandler.mergeServerCommands(
                    serverCommands.suggestionBox(),
                    CommandBuildContext.simple(HolderLookup.Provider.EMPTY)
            );

            // Both server and client commands exist in the merged SuggestionBox
            assertNotNull(merged.dispatcher().getRoot().getChild("server_cmd"));
            assertNotNull(merged.dispatcher().getRoot().getChild("cinfo"));

            // Client custom suggestions resolve locally
            Suggestions localSug = merged.parse("cinfo ", stubSuggestionContext()).computeSuggestions().join();
            assertEquals(List.of("coords", "fps"), localSug.getList().stream().map(Suggestion::getText).toList());

            // Known client command executes locally and returns true
            List<String> messages = new ArrayList<>();
            assertTrue(ClientCommandHandler.runCommand("cinfo fps", clientSource(messages)));
            assertEquals("fps", executed.get());

            // Unknown command returns false so chat forwards it to server
            assertFalse(ClientCommandHandler.runCommand("server_cmd", clientSource(messages)));
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
            // Reset client commands cleanly
            ClientCommandHandler.mergeServerCommands(SuggestionBox.EMPTY, CommandBuildContext.simple(HolderLookup.Provider.EMPTY));
        }
    }

    @Test
    void syntaxHighlighterColorsLiteralsArgumentsAndErrors() {
        Commands commands = new Commands(CommandBuildContext.simple(HolderLookup.Provider.EMPTY), d ->
                d.register(Commands.literal("test")
                        .then(Commands.argument("a", StringArgument.word())
                                .then(Commands.argument("b", IntegerArgument.integer(0, 100))
                                        .then(Commands.argument("c", BooleanArgument.bool())
                                                .executes(ctx -> 1))))));

        String fullInput = "/test hello 42 true";
        ParseResults<SuggestionContext> parsed = commands.suggestionBox()
                .parse(fullInput.substring(1), stubSuggestionContext())
                .parseResults();

        // Parse was on substring without leading '/', so format without '/' (offset 0)
        String formatted = CommandSuggestions.formatText(parsed, "test hello 42 true", 0);
        assertTrue(formatted.contains(EnumChatFormatting.GRAY + "test "));
        assertTrue(formatted.contains(EnumChatFormatting.AQUA + "hello"));
        assertTrue(formatted.contains(EnumChatFormatting.YELLOW + "42"));
        assertTrue(formatted.contains(EnumChatFormatting.GREEN + "true"));
        assertFalse(formatted.contains(EnumChatFormatting.RED.toString()));

        // Invalid trailing text is highlighted in RED
        ParseResults<SuggestionContext> bad = commands.suggestionBox()
                .parse("test hello not_an_int", stubSuggestionContext())
                .parseResults();
        String badFormatted = CommandSuggestions.formatText(bad, "test hello not_an_int", 0);
        assertTrue(badFormatted.contains(EnumChatFormatting.RED + "not_an_int"));

        // Horizontal scroll offset slices accurately
        String scrolled = CommandSuggestions.formatText(parsed, "hello 42 true", 5);
        assertTrue(scrolled.contains(EnumChatFormatting.AQUA + "hello"));
        assertTrue(scrolled.contains(EnumChatFormatting.YELLOW + "42"));
    }

    @Test
    void suggestionSortingAndInlineSuffixCalculationWork() {
        StringRange range = StringRange.between(6, 10);
        Suggestions raw = new Suggestions(range, List.of(
                new Suggestion(range, "mite:iron_nugget"),
                new Suggestion(range, "minecraft:iron_ingot"),
                new Suggestion(range, "iron_sword"),
                new Suggestion(range, "copper_iron_mix")
        ));

        List<String> sorted = CommandSuggestions.sortSuggestionsForInput("/give iron", 10, raw)
                .stream().map(Suggestion::getText).toList();
        assertEquals(List.of("minecraft:iron_ingot", "iron_sword", "mite:iron_nugget", "copper_iron_mix"), sorted);

        assertEquals("ingot", CommandSuggestions.calculateSuggestionSuffix("/give iron_", "/give iron_ingot"));
        assertNull(CommandSuggestions.calculateSuggestionSuffix("/give foo", "/give bar"));
    }
}
