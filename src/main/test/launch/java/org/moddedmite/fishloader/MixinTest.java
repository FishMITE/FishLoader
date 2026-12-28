package org.moddedmite.fishloader;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.moddedmite.fishloader.GameFixture.*;
import static org.moddedmite.fishloader.GameProcess.*;

class MixinTest {
    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void appliesBuiltinMixins(String side) throws Exception {
        verify(side, side, "", "auto");
    }

    @ParameterizedTest
    @ValueSource(strings = {"client", "server"})
    void disablesLegacyMixins(String side) throws Exception {
        verify(side + "-modern", side, "fish-legacy", "auto");
    }

    private void verify(String scenario, String side, String disabled, String renderer) throws Exception {
        var report = BUILD.resolve("reports/mixins/" + scenario + ".tsv");
        Files.deleteIfExists(report);
        run(BUILD.resolve("smoke/mixins").resolve(scenario), classpath(side), Map.of(
                "probe.noLegacy", disabled.equals("fish-legacy"),
                "fish.debug.disableModIds", disabled,
                "minecraft.path", GAME,
                "mixin.debug.countInjections", true,
                "probe.report", report,
                "fish.renderer", renderer
        ), "smoke.MixinProbe", side);
        assertTrue(Files.isRegularFile(report), report::toString);
    }
}
