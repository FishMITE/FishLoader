package example;

import com.google.common.collect.ImmutableList;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import net.minecraft.Block;
import net.minecraft.SharedMonsterAttributes;
import net.minecraft.WorldServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.ActivityData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.*;
import net.minecraft.world.entity.ai.control.*;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.schedule.Activity;

import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

final class ModAiHostTest {
    private static final Identifier STATION = Identifier.parse("worldgen_probe:station");
    private static final BlockPos SITE = new BlockPos(-470, 143, 663);

    private static final class Worker extends PathfinderMob implements Brain.Owner<Worker> {
        private final BehaviorControl<PathfinderMob> acquire =
                AcquirePoi.create(type -> type.is(STATION), JOB_SITE, false, Optional.empty());
        private final Brain.Provider<Worker> provider = Brain.<Worker>provider(List.of(), mob -> List.of(
                ActivityData.create(Activity.CORE, 0, ImmutableList.of(
                        ValidateNearbyPoi.create(type -> type.is(STATION), JOB_SITE),
                        acquire, SetWalkTargetFromBlockMemory.create(JOB_SITE, 1, 1, 16, 200),
                        new MoveToTargetSink()))));

        Worker(WorldServer world) {
            super(world);
            setEntityAttribute(SharedMonsterAttributes.movementSpeed, 0.25);
            setPosition(-475.5, 143, 663.5);
            onGround = true;
        }

        @Override public Brain<Worker> makeBrain(Brain.Packed data) { return provider.makeBrain(this, data); }
        @Override protected boolean canDespawn() { return false; }
        void step() { updateAITasks(); }

        void checkGoals() {
            class Probe extends Goal {
                int starts, stops, ticks;
                Probe() { setFlags(EnumSet.of(Flag.MOVE)); }
                public boolean canUse() { return true; }
                public void start() { starts++; }
                public void stop() { stops++; }
                public void tick() { ticks++; }
            }
            var low = new Probe();
            var high = new Probe();
            goalSelector.addGoal(5, low);
            step();
            goalSelector.addGoal(1, high);
            step();
            check(low.stops == 1 && low.ticks == 1 && high.starts == 1, "priority preemption");
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            step();
            check(high.stops == 1 && low.starts == 1, "disabled movement");
            goalSelector.removeAllGoals(goal -> true);
            var flight = new FlyingMoveControl<>(this, 20, false);
            flight.setWantedPosition(posX, posY + 2, posZ, 1);
            flight.tick();
            check(yya > 0, "vertical flight input");
            flight.tick();
            check(yya == 0, "flight idle");
            var gaze = new StandardLookControl(this);
            gaze.setLookAt(posX + 5, posY, posZ);
            gaze.tick();
            check(gaze.isLookingAtTarget() && rotationYawHead != 0, "look control");
        }
    }

    static void verify(WorldServer world) {
        new Worker(world).checkGoals();
        var sites = PoiManager.of(world);
        var worker = new Worker(world);
        var brain = Brain.of(worker);
        long time = world.getTotalWorldTime();
        try {
            world.setBlock(SITE.getX(), SITE.getY(), SITE.getZ(), Block.blockGold.blockID, 0, 0);
            check(sites.findClosestWithType(type -> type.is(STATION), worker.blockPosition(), 12,
                    PoiManager.Occupancy.HAS_SPACE).orElseThrow().getSecond().equals(SITE), "station lookup");
            worker.acquire.tryStart(world, worker, time);
            check(worker.acquire.tryStart(world, worker, time + 40), "scheduled acquisition");
            check(brain.isMemoryValue(JOB_SITE, GlobalPos.of(world, SITE)), "site memory");
            check(sites.take(t -> true, (t, p) -> true, SITE, 0).isEmpty(), "single ticket");
            check(sites.sectionsToVillage(SectionPos.of(SITE)) == 0, "occupied village section");
            check(sites.sectionsToVillage(SectionPos.of(SITE.above(32))) == 2, "village distance");
            worker.step();
            check(brain.hasMemoryValue(PATH), "station path");
            for (int tick = 0; tick < 70 && brain.hasMemoryValue(PATH); tick++) worker.onLivingUpdate();
            check(worker.blockPosition().distManhattan(SITE) <= 1 && !brain.hasMemoryValue(PATH), "arrival");
            check(worker.releasePoi(JOB_SITE) && sites.sectionsToVillage(SectionPos.of(SITE)) == 7, "release");
            world.setBlock(SITE.getX(), SITE.getY(), SITE.getZ(), 0, 0, 0);
            worker.step();
            check(!brain.hasMemoryValue(JOB_SITE), "station invalidation");
        } finally {
            world.setBlock(SITE.getX(), SITE.getY(), SITE.getZ(), 0, 0, 0);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError("Mod AI: " + message);
    }
}
