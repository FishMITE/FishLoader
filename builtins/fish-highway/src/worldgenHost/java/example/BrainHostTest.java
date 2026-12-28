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
import net.minecraft.world.entity.ai.memory.NearestVisibleLivingEntities;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
            var brain = Brain.of(mob);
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
            other.readEntityFromNBT(tag);
            var restored = Brain.of(other);
            check(restored.getTimeUntilExpiry(HAS_HUNTING_COOLDOWN) == 1 &&
                    restored.isMemoryValue(HAS_HUNTING_COOLDOWN, true), "saved cooldown");
            check(!restored.hasMemoryValue(LOOK_TARGET), "transient memory");
            other.step();
            check(restored.isActive(Activity.REST), "ttl zero until next step");
            other.step();
            check(!restored.hasMemoryValue(HAS_HUNTING_COOLDOWN) && restored.isActive(Activity.IDLE), "expired");
            check(brain.hasMemoryValue(HAS_HUNTING_COOLDOWN), "isolated cooldown");
            brain.setActiveActivityIfPossible(Activity.IDLE);
            check(!brain.hasMemoryValue(HAS_HUNTING_COOLDOWN), "erase on exit");
            verifyAdvanced(world);
        } finally {
            world.playerEntities.remove(player);
        }
    }

    private static final class Fighter extends EntityCreature implements Brain.Owner<Fighter> {
        private static final Brain.Provider<Fighter> PROVIDER = Brain.<Fighter>provider(
                List.of(SensorType.HURT_BY), mob -> List.of(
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

    private static final class Resident extends EntityVillager implements VillagerGoalPackages.Owner {
        Resident(World world) { super(world); }
        void step() { updateAITasks(); }
    }

    private static void verifyAdvanced(WorldServer world) {
        check(Schedule.VILLAGER_DEFAULT.getActivityAt(9) == Activity.REST
                && Schedule.VILLAGER_DEFAULT.getActivityAt(10) == Activity.IDLE
                && Schedule.VILLAGER_DEFAULT.getActivityAt(9000) == Activity.MEET
                && Schedule.VILLAGER_BABY.getActivityAt(27000) == Activity.PLAY
                && Schedule.VILLAGER_BABY.getActivityAt(-1) == Activity.REST, "day rollover");
        for (int x = -477; x <= -466; x++) for (int z = 661; z <= 665; z++)
            world.setBlock(x, 142, z, Block.stone.blockID, 0, 0);
        try {
            var mob = new Fighter(world);
            mob.setPosition(-475.5, 143, 663.5);
            mob.onGround = true;
            var brain = Brain.of(mob);
            brain.setMemory(WALK_TARGET, new WalkTarget(new BlockPos(-470,143,663), 1, 0));
            mob.step();
            check(brain.hasMemoryValue(PATH) && !mob.getNavigator().noPath(), "MITE path installed");
            for (int n = 0; n < 60 && brain.hasMemoryValue(WALK_TARGET); n++) mob.onLivingUpdate();
            check(mob.posX > -472 && !brain.hasMemoryValue(PATH), "walk completion " + mob.posX);

            var enemy = new Fighter(world);
            enemy.setPosition(mob.posX + 1, mob.posY, mob.posZ);
            enemy.attackEntityAsMob(mob);
            check(brain.isMemoryValue(HURT_BY_ENTITY, enemy), "hurt sensor");
            mob.step();
            check(brain.isActive(Activity.FIGHT), "retaliation");
            brain.setMemory(NEAREST_VISIBLE_LIVING_ENTITIES, new NearestVisibleLivingEntities(world, mob, List.of(enemy)));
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
            enemy.setDead();
            mob.step();
            check(brain.isActive(Activity.IDLE) && !brain.hasMemoryValue(ATTACK_TARGET), "stop attack");

            var villager = new Resident(world);
            villager.setPosition(-472.5, 143, 663.5);
            villager.onGround = true;
            var village = Brain.of(villager);
            var work = new BlockPos(-472, 143, 664);
            world.setBlock(-472, 143, 664, Block.workbench.blockID, 0, 0);
            for (int n = 0; n < 81; n++) villager.step();
            check(village.isMemoryValue(JOB_SITE, GlobalPos.of(world, work)), "job site");
            village.eraseMemory(WALK_TARGET);
            village.setSchedule(Schedule.VILLAGER_DEFAULT);
            village.updateActivityFromSchedule(2000, world.getTotalWorldTime()+30);
            check(village.isActive(Activity.WORK), "work schedule");
            villager.step();
            check(village.hasMemoryValue(LAST_WORKED_AT_POI), "visited workstation");
            var tag = new NBTTagCompound();
            villager.writeEntityToNBT(tag);
            var friend = new Resident(world);
            friend.readEntityFromNBT(tag);
            friend.setPosition(-474.5, 143, 663.5);
            check(Brain.of(friend).isMemoryValue(JOB_SITE, GlobalPos.of(world, work)), "job persistence");
            for (int n = 0; n < 81; n++) friend.step();
            check(!Brain.of(friend).hasMemoryValue(JOB_SITE), "exclusive workstation");
            world.setBlock(-472, 143, 664, 0, 0, 0);
            for (int n = 0; n < 81; n++) villager.step();
            check(!village.hasMemoryValue(JOB_SITE), "removed workstation");
            var chunk = world.getChunkFromChunkCoords(-30, 41);
            chunk.addEntity(friend);
            try {
                for (int n = 0; n < 21; n++) villager.step();
                check(village.getMemory(NEAREST_VISIBLE_LIVING_ENTITIES).orElseThrow().contains(friend), "visible neighbor");
                village.setMemoryWithExpiry(HURT_BY_ENTITY, mob, 40);
                villager.step();
                friend.step();
                check(village.isActive(Activity.PANIC) && Brain.of(friend).isActive(Activity.PANIC), "village alarm");
            } finally {
                chunk.removeEntity(friend);
            }
        } finally {
            world.setBlock(-472, 143, 664, 0, 0, 0);
            for (int x = -477; x <= -466; x++) for (int z = 661; z <= 665; z++)
                world.setBlock(x, 142, z, 0, 0, 0);
        }
    }
}
