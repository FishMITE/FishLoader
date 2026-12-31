package example;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.moddedmite.fishloader.builtin.highway.api.diagnostics.ReloadDiagnostics;
import net.minecraft.Vec3;
import net.minecraft.WorldServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.attribute.*;
import net.minecraft.world.clock.ClockInstance;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.common.extensions.ILevelExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

final class ActivityTimelineHostTest {
    private static final EnvironmentAttribute<Activity> PLAN =
            EnvironmentAttribute.builder(AttributeTypes.ACTIVITY).defaultValue(Activity.IDLE).build();

    static void pauseOverworld(WorldServer level) {
        var world = (ILevelExtension)level;
        world.bindClock(Identifier.parse("minecraft:overworld"), new ClockInstance() {
            public long totalTicks() { return 18000L; }
            public float partialTick() { return 0; }
            public float rate() { return 1; }
            public boolean isPaused() { return true; }
        });
    }

    static void register() {
        var attributes = DeferredRegister.create(Registries.ENVIRONMENT_ATTRIBUTE, "worldgen_probe");
        attributes.register("plan", () -> PLAN);
        attributes.register(org.moddedmite.fishloader.api.event.ModEvents.container("worldgen_probe").getEventBus());
    }

    static void verify(WorldServer world, Brain<?> brain) throws IOException {
        var level = (ILevelExtension)(Object)world;
        level.bindTimelines(List.of(Identifier.parse("worldgen_probe:guard")));
        var system = level.environmentAttributes();
        try {
            level.bindTimelines(List.of(Identifier.parse("worldgen_probe:missing")));
            throw new AssertionError("accepted absent timeline");
        } catch (IllegalArgumentException expected) {
            if (system != level.environmentAttributes()) throw new AssertionError("failed binding replaced snapshot");
        }
        long[] ticks = {-1};
        level.bindClock(Identifier.parse("worldgen_probe:day"), new ClockInstance() {
            public long totalTicks() { return ticks[0]; }
            public float partialTick() { return 0; }
            public float rate() { return 0; }
            public boolean isPaused() { return true; }
        });
        var pos = Vec3.createVectorHelper(0, 0, 0);
        brain.setMemory(MemoryModuleType.HAS_HUNTING_COOLDOWN, true);
        brain.setEnvironmentSchedule(PLAN);
        brain.updateActivityFromSchedule(system, 100, pos);
        if (!brain.isActive(Activity.REST)) throw new AssertionError("negative clock rollover");
        ticks[0] = 24000;
        system.invalidateTickCache();
        brain.updateActivityFromSchedule(system, 120, pos);
        if (!brain.isActive(Activity.REST)) throw new AssertionError("schedule throttling");
        brain.updateActivityFromSchedule(system, 121, pos);
        if (!brain.isActive(Activity.IDLE)) throw new AssertionError("timeline day boundary");
        ticks[0] = 12000;
        system.invalidateTickCache();
        brain.setMemory(MemoryModuleType.HAS_HUNTING_COOLDOWN, true);
        brain.updateActivityFromSchedule(system, 50, pos);
        if (!brain.isActive(Activity.REST)) throw new AssertionError("time rewind");
        var local = EnvironmentAttributeSystem.builder().addPositionalLayer(PLAN,
                (previous, point, weights) -> point.xCoord < 0 ? Activity.REST : previous).build();
        if (local.getValue(PLAN, pos) != Activity.IDLE ||
                local.getValue(PLAN, Vec3.createVectorHelper(-1,0,0)) != Activity.REST)
            throw new AssertionError("position-dependent schedule");

        // This test runs in a fresh server directory shared only by create and reopen.
        var reload = ReloadDiagnostics.of(net.minecraft.Packet.class);
        var file = Path.of("world/datapacks/schedule/data/worldgen_probe/timeline/guard.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, """
                {"clock":"worldgen_probe:day","period_ticks":0,"tracks":{}}
                """, java.nio.file.StandardOpenOption.CREATE_NEW);
        try {
            try {
                reload.execute("run", "");
                throw new AssertionError("invalid timeline accepted");
            } catch (IOException expected) {
                if (system != level.environmentAttributes() || system.getValue(PLAN, pos) != Activity.REST)
                    throw new AssertionError("invalid timeline replaced last good schedule", expected);
            }
            Files.writeString(file, """
                    {"clock":"worldgen_probe:day","period_ticks":24000,
                     "tracks":{"worldgen_probe:plan":{"keyframes":[{"ticks":0,"value":"minecraft:idle"}]}}}
                    """);
            reload.execute("run", "");
            brain.updateActivityFromSchedule(level.environmentAttributes(), 51, pos);
            if (!brain.isActive(Activity.IDLE)) throw new AssertionError("new timeline within throttle window");
        } finally {
            Files.delete(file);
        }
        reload.execute("run", "");
        if (level.environmentAttributes().getValue(PLAN, pos) != Activity.REST)
            throw new AssertionError("original schedule and clock after removing override");
    }
}
