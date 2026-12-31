package example;

import com.google.common.collect.ImmutableList;
import com.mojang.datafixers.util.Pair;
import java.util.List;
import net.minecraft.*;
import net.minecraft.world.entity.ai.ActivityData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.behavior.LookAtTargetSink;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.*;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import java.util.Map;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.schedule.Activity;

import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

final class BrainHostTest {
    private static final class Watcher extends EntityLiving implements Brain.Owner<Watcher> {
        private static final Brain.Provider<Watcher> PROVIDER = Brain.<Watcher>provider(
                List.of(SensorType.NEAREST_PLAYERS), mob -> List.of(
                        ActivityData.create(Activity.CORE, 0, ImmutableList.of(new LookAtTargetSink(40, 40))),
                        ActivityData.create(Activity.IDLE, 1, ImmutableList.of(new RunOne<Watcher>(List.of(
                                Pair.of(watchPlayer(), 1))))),
                        ActivityData.create(Activity.REST, 1, ImmutableList.of(), HAS_HUNTING_COOLDOWN)));

        private static OneShot<Watcher> watchPlayer() {
            return BehaviorBuilder.create(i -> i.group(i.present(NEAREST_VISIBLE_PLAYER), i.absent(LOOK_TARGET))
                    .apply(i, (player, target) -> (level, body, time) -> {
                        target.set(new EntityTracker(i.get(player), true));
                        return true;
                    }));
        }

        Watcher(World world) { super(world); }
        protected boolean isAIEnabled() { return true; }
        protected boolean canDespawn() { return false; }
        public Brain<Watcher> makeBrain(Brain.Packed saved) { return PROVIDER.makeBrain(this, saved); }
        public void updateActivity(Brain<Watcher> brain) {
            brain.setActiveActivityToFirstValid(List.of(Activity.REST, Activity.IDLE));
        }
        void step() { updateAITasks(); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    static void verify(WorldServer world) throws Exception {
        var player = new ServerPlayer(world.getMinecraftServer(), world, "BrainProbe", new ItemInWorldManager(world));
        player.setPosition(-468, 144, 660);
        var mob = new Watcher(world);
        mob.setPosition(-465, 144, 660);
        var other = new Watcher(world);
        world.playerEntities.add(player);
        try {
            var extension = (net.neoforged.neoforge.common.extensions.ILivingEntityExtension)(Object)mob;
            check(extension.getBrainIfPresent().isEmpty(), "peek should not construct");
            var brain = Brain.of(mob);
            check(extension.getBrainIfPresent().orElseThrow() == brain, "peek live brain");
            check(brain.isActive(Activity.IDLE) && brain.isActive(Activity.CORE), "initial activities");
            for (int n = 0; n < 22; n++) mob.step();
            check(brain.isMemoryValue(NEAREST_VISIBLE_PLAYER, player), "player sensor");
            check(((EntityTracker)brain.getMemory(LOOK_TARGET).orElseThrow()).getEntity() == player, "look target");
            check(brain.getRunningBehaviors().stream().anyMatch(LookAtTargetSink.class::isInstance), "look sink");
            check(!Brain.of(other).hasMemoryValue(LOOK_TARGET), "shared brain");
            brain.setMemoryWithExpiry(HAS_HUNTING_COOLDOWN, true, 2);
            mob.step();
            check(brain.isActive(Activity.REST), "rest activity");
            var tag = new NBTTagCompound();
            mob.writeEntityToNBT(tag);
            tag.getCompoundTag("Brain").getCompoundTag("memories").setInteger("missing:foo", 123);
            other.readEntityFromNBT(tag);
            var restored = Brain.of(other);
            check(restored.getTimeUntilExpiry(HAS_HUNTING_COOLDOWN) == 1 &&
                    restored.isMemoryValue(HAS_HUNTING_COOLDOWN, true), "saved cooldown");
            var roundTrip = new NBTTagCompound();
            other.writeEntityToNBT(roundTrip);
            check(roundTrip.getCompoundTag("Brain").getCompoundTag("memories").getInteger("missing:foo") == 123,
                    "unknown memory round trip");
            check(!restored.hasMemoryValue(LOOK_TARGET), "transient memory");
            other.step();
            check(restored.isActive(Activity.REST), "ttl zero until next step");
            other.step();
            check(!restored.hasMemoryValue(HAS_HUNTING_COOLDOWN) && restored.isActive(Activity.IDLE), "expired");
            check(brain.hasMemoryValue(HAS_HUNTING_COOLDOWN), "isolated cooldown");
            brain.setActiveActivityIfPossible(Activity.IDLE);
            check(!brain.hasMemoryValue(HAS_HUNTING_COOLDOWN), "erase on exit");
            var broken = new NBTTagCompound();
            var fields = new NBTTagCompound();
            fields.setString("minecraft:has_hunting_cooldown", "bad");
            broken.setCompoundTag("memories", fields);
            tag.setCompoundTag("Brain", broken);
            other.readEntityFromNBT(tag);
            other.writeEntityToNBT(roundTrip);
            check(roundTrip.getCompoundTag("Brain").getCompoundTag("memories").hasKey("minecraft:has_hunting_cooldown"),
                    "preserve bad slot");
            Brain.of(other).eraseMemory(HAS_HUNTING_COOLDOWN);
            other.writeEntityToNBT(roundTrip);
            check(!roundTrip.getCompoundTag("Brain").getCompoundTag("memories").hasKey("minecraft:has_hunting_cooldown"),
                    "erased bad slot must not return");
            verifyAdvanced(world);
        } finally {
            world.playerEntities.remove(player);
        }
    }

    private static final class Fighter extends net.minecraft.world.entity.PathfinderMob implements Brain.Owner<Fighter> {
        private static final Brain.Provider<Fighter> PROVIDER = Brain.<Fighter>provider(
                List.of(SensorType.HURT_BY, SensorType.NEAREST_LIVING_ENTITIES), mob -> List.of(
                        ActivityData.create(Activity.CORE, 0, ImmutableList.of(new MoveToTargetSink())),
                        ActivityData.create(Activity.IDLE, 2, ImmutableList.of(StartAttacking.<Fighter>create(
                                (world, self) -> Brain.of(self).getMemory(HURT_BY_ENTITY)))),
                        ActivityData.create(Activity.FIGHT, 3, ImmutableList.of(
                                StopAttackingIfTargetInvalid.<Fighter>create(),
                                SetWalkTargetFromAttackTargetIfTargetOutOfReach.create(1.0F),
                                MeleeAttack.<Fighter>create(10)), ATTACK_TARGET)));
        Fighter(World world) {
            super(world);
            setEntityAttribute(SharedMonsterAttributes.movementSpeed, 0.25);
        }
        protected boolean isAIEnabled() { return true; }
        protected boolean canDespawn() { return false; }
        public Brain<Fighter> makeBrain(Brain.Packed saved) { return PROVIDER.makeBrain(this, saved); }
        public void updateActivity(Brain<Fighter> brain) {
            brain.setActiveActivityToFirstValid(List.of(Activity.FIGHT, Activity.IDLE));
        }
        int strikes;
        public EntityDamageResult attackEntityAsMob(Entity target) {
            strikes++;
            return target.attackEntityFrom(new Damage(DamageSource.causeMobDamage(this), 2));
        }
        void step() { updateAITasks(); }
    }

    private static void verifyAdvanced(WorldServer world) throws java.io.IOException {
        var schedule = new Schedule(Map.of(10, Activity.IDLE, 12000, Activity.REST));
        check(schedule.getActivityAt(9) == Activity.REST && schedule.getActivityAt(10) == Activity.IDLE
                && schedule.getActivityAt(24010) == Activity.IDLE && schedule.getActivityAt(-1) == Activity.REST,
                "day rollover");
        var first = new Watcher(world);
        var second = new Fighter(world);
        var sites = PoiManager.of(world);
        var pos = new BlockPos(-472, 143, 664);
        check(sites.take(pos, first) && !sites.take(pos, second), "exclusive site");
        sites.release(pos, first);
        check(sites.take(pos, second), "site reuse");
        PoiManager.leave(world, second);
        check(sites.available(pos, first), "release on leave");
        var scheduled = Brain.of(first);
        scheduled.setMemory(HAS_HUNTING_COOLDOWN, true);
        scheduled.setSchedule(schedule);
        scheduled.updateActivityFromSchedule(12000, 100);
        check(scheduled.isActive(Activity.REST), "scheduled activity");
        scheduled.updateActivityFromSchedule(10, 121);
        check(scheduled.isActive(Activity.IDLE), "scheduled transition");
        ActivityTimelineHostTest.verify(world, scheduled);

        for (int x = -477; x <= -466; x++) for (int z = 661; z <= 665; z++)
            world.setBlock(x, 142, z, Block.stone.blockID, 0, 0);
        try {
            NavigationHostTest.verify(world);
            ModAiHostTest.verify(world);
            var controlled = new Fighter(world);
            controlled.setPosition(-475.5, 143, 663.5);
            controlled.onGround = true;
            var nav = controlled.getNavigation();
            check(nav.moveTo(-470, 143, 663, 0, 1), "controlled route");
            var original = nav.getPath();
            Brain.of(controlled).setMemory(WALK_TARGET, new WalkTarget(new BlockPos(-4000,143,663), 1, 0));
            controlled.step();
            check(nav.getPath() == original && !Brain.of(controlled).hasMemoryValue(PATH), "leave controlled path alone");
            nav.stop();
            Brain.of(controlled).setMemory(WALK_TARGET, new WalkTarget(new BlockPos(-470,143,663), 1, 0));
            controlled.step();
            var owned = nav.getPath();
            check(owned != null, "owner route");
            nav.moveTo(owned, 0.8);
            controlled.step();
            check(nav.getPath() == owned && !Brain.of(controlled).hasMemoryValue(PATH), "same path taken over");
            check(Brain.of(controlled).hasMemoryValue(WALK_TARGET), "preserve request after handover");
            nav.stop();

            controlled.step();
            check(Brain.of(controlled).hasMemoryValue(PATH), "resume after external release");
            var savedControlled = new NBTTagCompound();
            controlled.writeEntityToNBT(savedControlled);
            var previousBrain = Brain.of(controlled);
            controlled.readEntityFromNBT(savedControlled);
            check(Brain.of(controlled) != previousBrain && previousBrain.getRunningBehaviors().isEmpty()
                    && nav.isDone(), "restore releases active navigation");
            var stalled = new Fighter(world);
            stalled.setPosition(-475.5, 143, 663.5);
            stalled.onGround = true;
            Brain.of(stalled).setMemory(WALK_TARGET, new WalkTarget(new BlockPos(-470, 143, 663), 1, 0));
            // Run AI only. No physics step advances the mob toward the next node.
            for (int n = 0; n < 104; n++) stalled.step();
            check(stalled.getNavigation().isStuck() && !Brain.of(stalled).hasMemoryValue(PATH)
                    && !Brain.of(stalled).hasMemoryValue(WALK_TARGET), "stuck path releases walking request");

            var mob = new Fighter(world);
            mob.setPosition(-475.5, 143, 663.5);
            mob.onGround = true;
            var brain = Brain.of(mob);
            brain.setMemory(WALK_TARGET, new WalkTarget(new BlockPos(-470,143,663), 1, 0));
            mob.step();
            check(brain.hasMemoryValue(PATH) && mob.getNavigator().noPath() && brain.getMemory(PATH).orElseThrow() == mob.getNavigation().getPath(), "modern path installed");
            for (int n = 0; n < 60 && brain.hasMemoryValue(WALK_TARGET); n++) mob.onLivingUpdate();
            check(mob.posX > -472 && !brain.hasMemoryValue(PATH), "walk completion " + mob.posX);

            var enemy = new Fighter(world);
            enemy.setPosition(mob.posX + 1, mob.posY, mob.posZ);
            var chunk = world.getChunkFromBlockCoords(-470, 663);
            chunk.addEntity(enemy);
            try {
                for (int i = 0; i < 21; i++) mob.step();
                check(brain.getMemory(NEAREST_VISIBLE_LIVING_ENTITIES).orElseThrow().contains(enemy), "real sensor");
                enemy.attackEntityAsMob(mob);
                mob.step();
                check(brain.isMemoryValue(HURT_BY_ENTITY, enemy), "hurt sensor");
                check(brain.isActive(Activity.FIGHT), "retaliation");
                enemy.setPosition(-475.5, 143, 663.5);
                mob.step();
                check(brain.getMemory(WALK_TARGET).orElseThrow().getTarget() instanceof EntityTracker tracker
                        && tracker.getEntity() == enemy && mob.strikes == 0, "pursue distant attacker");
                mob.step();
                check(brain.hasMemoryValue(PATH), "pursuit path, ground=" + mob.onGround + ", x=" + mob.posX + ", failed=" + brain.hasMemoryValue(CANT_REACH_WALK_TARGET_SINCE));
                enemy.setPosition(mob.posX - 1, mob.posY, mob.posZ);
                float health = enemy.getHealth();
                mob.step();
                check(enemy.getHealth() < health && brain.hasMemoryValue(ATTACK_COOLING_DOWN), "melee damage");
                mob.step();
                check(mob.strikes == 1 && !brain.hasMemoryValue(PATH), "attack cooldown and pursuit cleanup");
                for (int n = 0; n < 9; n++) mob.step();
                check(mob.strikes == 1, "cooldown until zero");
                mob.step();
                check(mob.strikes == 2, "second strike after expiry");
                enemy.setDead();
                mob.step();
                check(brain.isActive(Activity.IDLE) && !brain.hasMemoryValue(ATTACK_TARGET), "stop attack");
            } finally {
                chunk.removeEntity(enemy);
            }
        } finally {
            for (int x = -477; x <= -466; x++) for (int z = 661; z <= 665; z++)
                world.setBlock(x, 142, z, 0, 0, 0);
        }
    }
}
