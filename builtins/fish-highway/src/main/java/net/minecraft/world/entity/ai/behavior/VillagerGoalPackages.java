package net.minecraft.world.entity.ai.behavior;

import com.google.common.collect.ImmutableList;
import java.util.List;
import net.minecraft.EntityVillager;
import net.minecraft.IMob;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.entity.ai.ActivityData;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.*;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import static net.minecraft.world.entity.ai.memory.MemoryModuleType.*;

/** Opt-in package for EntityVillager subclasses. Replaces the two legacy goal selectors. */
public final class VillagerGoalPackages {
    public interface Owner extends Brain.Owner<EntityVillager> {
        default Brain<EntityVillager> makeBrain(Brain.Packed saved) {
            return PROVIDER.makeBrain((EntityVillager)this, saved);
        }

        default void updateActivity(Brain<EntityVillager> brain) {
            var mob = (EntityVillager)this;
            var before = brain.getActiveNonCoreActivity();
            brain.setSchedule(mob.isChild() ? Schedule.VILLAGER_BABY : Schedule.VILLAGER_DEFAULT);
            if (!mob.isTrading() && brain.hasMemoryValue(AVOID_TARGET)) brain.setActiveActivityIfPossible(Activity.PANIC);
            else if (mob.isTrading()) brain.useDefaultActivity();
            else {
                if (brain.isActive(Activity.PANIC)) brain.useDefaultActivity();
                brain.updateActivityFromSchedule(mob.worldObj.getTimeOfDay(), mob.worldObj.getTotalWorldTime());
            }
            if (!before.equals(brain.getActiveNonCoreActivity()) || mob.isTrading()) {
                brain.eraseMemory(WALK_TARGET);
                brain.eraseMemory(INTERACTION_TARGET);
            }
        }
    }

    private static final Brain.Provider<EntityVillager> PROVIDER = Brain.<EntityVillager>provider(
            List.of(SensorType.NEAREST_LIVING_ENTITIES, SensorType.NEAREST_ADULT, SensorType.HURT_BY, SensorType.VILLAGE),
            mob -> List.of(
                ActivityData.create(Activity.CORE, 0, ImmutableList.of(alarm(), new LookAtTargetSink(40, 80), new MoveToTargetSink())),
                ActivityData.create(Activity.PANIC, 4, ImmutableList.of(SetWalkTargetAwayFrom.entity(AVOID_TARGET, 1.1F, 16, true))),
                ActivityData.create(Activity.WORK, 4, ImmutableList.of(visit(JOB_SITE))),
                ActivityData.create(Activity.REST, 4, ImmutableList.of(visit(HOME))),
                ActivityData.create(Activity.MEET, 4, ImmutableList.of(visit(MEETING_POINT), socialize(false))),
                ActivityData.create(Activity.PLAY, 4, ImmutableList.of(BabyFollowAdult.create(6, 16, 0.8F), socialize(true), RandomStroll.stroll(0.8F))),
                ActivityData.create(Activity.IDLE, 4, ImmutableList.of(BehaviorBuilder.<EntityVillager>triggerIf(
                        v -> !v.isTrading() && v.getRNG().nextInt(40) == 0, RandomStroll.stroll(0.5F))))));

    private static OneShot<EntityVillager> alarm() {
        return BehaviorBuilder.create(i -> i.group(i.registered(NEAREST_VISIBLE_LIVING_ENTITIES),
                i.registered(HURT_BY_ENTITY), i.registered(AVOID_TARGET)).apply(i,
                (visible, hurt, avoid) -> (world, mob, time) -> {
                    var neighbors = i.tryGet(visible).orElse(NearestVisibleLivingEntities.empty());
                    var threat = i.tryGet(hurt).or(() -> neighbors.findClosest(e -> e instanceof IMob &&
                            e.isEntityAlive() && e.worldObj == world && mob.getDistanceSqToEntity(e) < 64)).orElse(null);
                    if (threat == null) {
                        i.tryGet(avoid).filter(e -> !e.isEntityAlive() || e.worldObj != world).ifPresent(e -> avoid.erase());
                        return false;
                    }
                    if (i.tryGet(avoid).orElse(null) != threat || mob.ticksExisted % 20 == 0) {
                        for (var peer : neighbors.findAll(e -> e instanceof Owner && e.isEntityAlive()
                                && e.worldObj == world && mob.getDistanceSqToEntity(e) < 100)) {
                            if (peer != threat) Brain.of(peer).setMemoryWithExpiry(AVOID_TARGET, threat, 60);
                        }
                    }
                    avoid.setWithExpiry(threat, 60);
                    return true;
                }));
    }

    private static OneShot<EntityVillager> visit(MemoryModuleType<GlobalPos> key) {
        return BehaviorBuilder.create(i -> i.group(i.present(key), i.absent(WALK_TARGET),
                i.registered(LAST_WORKED_AT_POI), i.registered(LAST_SLEPT)).apply(i,
                (site, walk, worked, rested) -> (world, mob, time) -> {
                    var target = i.get(site);
                    if (!target.dimension().equals(GlobalPos.dimensionOf(world))) return false;
                    var pos = target.pos();
                    if (!world.blockExists(pos.getX(), pos.getY(), pos.getZ())) return false;
                    if (mob.getDistanceSq(pos.getX()+0.5, pos.getY(), pos.getZ()+0.5) <= 4) {
                        if (key == JOB_SITE) worked.set(time);
                        if (key == HOME) rested.set(time);
                    } else walk.set(new WalkTarget(pos, 0.55F, 1));
                    return true;
                }));
    }

    private static OneShot<EntityVillager> socialize(boolean children) {
        return BehaviorBuilder.create(i -> i.group(i.present(NEAREST_VISIBLE_LIVING_ENTITIES), i.absent(WALK_TARGET),
                i.registered(LOOK_TARGET), i.absent(INTERACTION_TARGET)).apply(i,
                (visible, walk, look, interaction) -> (world, mob, time) -> {
                    var peer = i.get(visible).findClosest(e -> e instanceof EntityVillager && e.isChild() == children
                            && e.isEntityAlive() && e.worldObj == world).orElse(null);
                    if (peer == null) return false;
                    interaction.setWithExpiry(peer, 60);
                    look.set(new EntityTracker(peer, true));
                    walk.set(new WalkTarget(peer, children ? 0.8F : 0.5F, 2));
                    return true;
                }));
    }
}
