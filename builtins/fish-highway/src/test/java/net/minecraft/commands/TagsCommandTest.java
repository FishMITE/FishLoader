package net.minecraft.commands;

import com.mojang.brigadier.suggestion.Suggestion;
import java.util.List;
import java.util.Map;
import net.minecraft.Vec3;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.tags.TagKey;
import net.minecraft.tags.TagLoader;
import net.neoforged.neoforge.common.NeoForgeEventHandler;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TagsCommandTest {
    private static CommandSourceStack source(PermissionLevel level) {
        return new CommandSourceStack(CommandSource.NULL, null, Vec3.createVectorHelper(0, 0, 0), 0, 0,
                null, PermissionSet.of(level), "tester", null, null, false, false);
    }

    @Test void registrationPermissionsAndLiveSuggestions() {
        var key = ResourceKey.<String>createRegistryKey(Identifier.parse("test:ores"));
        var ores = new MappedRegistry<>(key);
        var copper = Registry.registerForHolder(ores, Identifier.parse("test:copper"), "copper");
        var metals = TagKey.create(key, Identifier.parse("test:metals"));
        ores.bindTags(Map.of(metals, List.of(copper)));
        ores.freeze();
        var registries = HolderLookup.Provider.create(ores);
        var build = CommandBuildContext.simple(registries);
        var commands = new Commands(build, dispatcher -> {
            dispatcher.register(Commands.literal("neoforge").then(Commands.literal("other")));
            new NeoForgeEventHandler().onCommandsRegister(
                    new RegisterCommandsEvent(dispatcher, Commands.CommandSelection.DEDICATED, build));
        });
        var root = commands.getDispatcher().getRoot().getChild("neoforge");
        assertNotNull(root.getChild("other"));
        assertFalse(root.getChild("tags").canUse(source(PermissionLevel.EVERYONE)));
        var op = source(PermissionLevel.DEV);
        assertTrue(root.getChild("tags").canUse(op));
        var context = new ServerPlayerSuggestionContext(op, registries);
        java.util.function.Function<String, List<String>> suggest = suffix ->
                commands.suggestionBox().parse("neoforge tags " + suffix, context).computeSuggestions()
                        .join().getList().stream().map(Suggestion::getText).toList();
        assertEquals(List.of("test:ores"), suggest.apply("test:"));
        assertEquals(List.of("test:metals"), suggest.apply("test:ores get "));
        assertEquals(List.of("test:copper"), suggest.apply("test:ores query "));
        assertTrue(suggest.apply("test:missing get ").isEmpty());
        var renamed = TagKey.create(key, Identifier.parse("test:new"));
        ores.prepareTagReload(new TagLoader.LoadResult<>(key, Map.of(renamed, List.of(copper)))).apply();
        assertEquals(List.of("test:new"), suggest.apply("test:ores get "));
    }
}
