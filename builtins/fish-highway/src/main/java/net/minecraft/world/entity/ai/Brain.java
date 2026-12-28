package net.minecraft.world.entity.ai;

import com.google.common.collect.ImmutableList;
import com.google.common.collect.ImmutableSet;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map.Entry;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.EntityLivingBase;
import net.minecraft.WorldServer;
import net.minecraft.Vec3;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import org.moddedmite.fishloader.builtin.highway.game.entity.ai.LegacySchedule;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.memory.ExpirableValue;
import net.minecraft.world.entity.ai.memory.MemoryMap;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemorySlot;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.sensing.SensorType;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;

public class Brain<E extends EntityLivingBase> {
    public static Brain<?> of(EntityLivingBase body) {
        return ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension) body).getBrain();
    }

    private final Map<MemoryModuleType<?>, MemorySlot<?>> memories = new HashMap<>();
    private final Map<SensorType<? extends Sensor<? super E>>, Sensor<? super E>> sensors = new LinkedHashMap<>();
    private final List<BehaviorControl<? super E>> orderedBehaviors = new java.util.ArrayList<>();
    private boolean orderDirty;
    private final Map<Integer, Map<Activity, Set<BehaviorControl<? super E>>>> availableBehaviorsByPriority = new TreeMap<>();
    private final Map<Activity, Set<Pair<MemoryModuleType<?>, MemoryStatus>>> activityRequirements = new HashMap<>();
    private final Map<Activity, Set<MemoryModuleType<?>>> activityMemoriesToEraseWhenStopped = new HashMap<>();
    private Set<Activity> coreActivities = new HashSet<>();
    private final Set<Activity> activeActivities = new HashSet<>();
    private Activity defaultActivity = Activity.IDLE;

    public static <E extends EntityLivingBase> Brain.Provider<E> provider(Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes) {
        return new Brain.Provider<>(ImmutableList.of(), sensorTypes, body -> List.of());
    }

    public static <E extends EntityLivingBase> Brain.Provider<E> provider(
        Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes, Brain.ActivitySupplier<E> activities
    ) {
        return new Brain.Provider<>(ImmutableList.of(), sensorTypes, activities);
    }

    @Deprecated
    public static <E extends EntityLivingBase> Brain.Provider<E> provider(
        Collection<? extends MemoryModuleType<?>> memoryTypes,
        Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes,
        Brain.ActivitySupplier<E> activities
    ) {
        return new Brain.Provider<>(memoryTypes, sensorTypes, activities);
    }

    protected Brain(
        Collection<? extends MemoryModuleType<?>> memoryTypes,
        Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes,
        List<ActivityData<E>> activities,
        MemoryMap memories,
        Random randomSource
    ) {
        for (MemoryModuleType<?> memoryType : memoryTypes) {
            this.registerMemory(memoryType);
        }

        for (SensorType<? extends Sensor<? super E>> sensorType : sensorTypes) {
            Sensor<? super E> newSensor = (Sensor<? super E>)sensorType.create();
            newSensor.randomlyDelayStart(randomSource);
            this.sensors.put(sensorType, newSensor);

            for (MemoryModuleType<?> type : newSensor.requires()) {
                this.registerMemory(type);
            }
        }

        for (ActivityData<E> activity : activities) {
            this.addActivity(activity.activityType(), activity.behaviorPriorityPairs(), activity.conditions(), activity.memoriesToEraseWhenStopped());
        }

        for (MemoryMap.Value<?> memory : memories) {
            this.setMemoryInternal(memory);
        }

        this.setCoreActivities(ImmutableSet.of(Activity.CORE));
        this.useDefaultActivity();
    }

    private void registerMemory(MemoryModuleType<?> memoryType) {
        this.memories.putIfAbsent(memoryType, MemorySlot.create());
    }

    public Brain() {
        this.setCoreActivities(ImmutableSet.of(Activity.CORE));
        this.useDefaultActivity();
    }

    public Brain.Packed pack() {
        final MemoryMap.Builder builder = new MemoryMap.Builder();
        this.forEach(new Brain.Visitor() {
            @Override
            public <U> void acceptEmpty(MemoryModuleType<U> type) {
            }

            @Override
            public <U> void accept(MemoryModuleType<U> type, U value, long timeToLive) {
                if (type.canSerialize()) {
                    builder.add(type, ExpirableValue.of(value, timeToLive));
                }
            }

            @Override
            public <U> void accept(MemoryModuleType<U> type, U value) {
                if (type.canSerialize()) {
                    builder.add(type, ExpirableValue.of(value));
                }
            }
        });
        return new Brain.Packed(builder.build());
    }

    private <T> MemorySlot<T> getMemorySlotIfPresent(MemoryModuleType<T> memoryType) {
        return (MemorySlot<T>)this.memories.get(memoryType);
    }

    private <T> MemorySlot<T> getMemorySlot(MemoryModuleType<T> memoryType) {
        MemorySlot<T> result = this.getMemorySlotIfPresent(memoryType);
        if (result == null) {
            throw new IllegalStateException("Unregistered memory fetched: " + memoryType);
        } else {
            return result;
        }
    }

    public boolean hasMemoryValue(MemoryModuleType<?> type) {
        return this.checkMemory(type, MemoryStatus.VALUE_PRESENT);
    }

    /** Distinguishes a deliberately erased slot from a value we could not load. */
    public boolean wasMemoryWritten(MemoryModuleType<?> type) {
        var slot = getMemorySlotIfPresent(type);
        return slot != null && slot.wasWritten();
    }

    public void clearMemories() {
        this.memories.values().forEach(MemorySlot::clear);
    }

    public <U> void eraseMemory(MemoryModuleType<U> type) {
        MemorySlot<U> slot = this.getMemorySlotIfPresent(type);
        if (slot != null) {
            slot.clear();
        }
    }

    public <U> void setMemory(MemoryModuleType<U> type, U value) {
        this.setMemoryInternal(type, value);
    }

    public <U> void setMemoryWithExpiry(MemoryModuleType<U> type, U value, long timeToLive) {
        this.setMemoryInternal(type, value, timeToLive);
    }

    public <U> void setMemory(MemoryModuleType<U> type, Optional<? extends U> optionalValue) {
        this.setMemoryInternal(type, (U)optionalValue.orElse(null));
    }

    private <U> void setMemoryInternal(MemoryMap.Value<U> value) {
        ExpirableValue<U> expirableValue = value.value();
        if (expirableValue.timeToLive().isPresent()) {
            this.setMemoryInternal(value.type(), expirableValue.value(), expirableValue.timeToLive().get());
        } else {
            this.setMemoryInternal(value.type(), expirableValue.value());
        }
    }

    private <U> void setMemoryInternal(MemoryModuleType<U> type, U value, long timeToLive) {
        var slot = getMemorySlotIfPresent(type);
        if (slot == null) return;
        if (value == null || isEmptyCollection(value)) slot.clear();
        else slot.set(value, timeToLive);
    }

    private <U> void setMemoryInternal(MemoryModuleType<U> type, U value) {
        setMemoryInternal(type, value, Long.MAX_VALUE);
    }

    public <U> Optional<U> getMemory(MemoryModuleType<U> type) {
        return Optional.ofNullable(this.getMemorySlot(type).value());
    }

    public <U> Optional<U> getMemoryInternal(MemoryModuleType<U> type) {
        MemorySlot<U> slot = this.getMemorySlotIfPresent(type);
        return slot == null ? null : Optional.ofNullable(slot.value());
    }

    public <U> long getTimeUntilExpiry(MemoryModuleType<U> type) {
        return this.getMemorySlot(type).timeToLive();
    }

    public void forEach(Brain.Visitor visitor) {
        this.memories.forEach((memoryModuleType, slot) -> callVisitor(visitor, (MemoryModuleType<?>)memoryModuleType, (MemorySlot<?>)slot));
    }

    private static <U> void callVisitor(Brain.Visitor visitor, MemoryModuleType<U> memoryModuleType, MemorySlot<?> slot) {
        ((MemorySlot<U>)slot).visit(memoryModuleType, visitor);
    }

    public <U> boolean isMemoryValue(MemoryModuleType<U> memoryType, U value) {
        MemorySlot<U> slot = this.getMemorySlotIfPresent(memoryType);
        return slot != null && Objects.equals(value, slot.value());
    }

    public boolean checkMemory(MemoryModuleType<?> type, MemoryStatus status) {
        MemorySlot<?> slot = this.getMemorySlotIfPresent(type);
        return slot == null
            ? false
            : status == MemoryStatus.REGISTERED
                || status == MemoryStatus.VALUE_PRESENT && slot.hasValue()
                || status == MemoryStatus.VALUE_ABSENT && !slot.hasValue();
    }

    public void setCoreActivities(Set<Activity> activities) {
        this.activeActivities.removeAll(this.coreActivities);
        this.coreActivities = Set.copyOf(activities);
        this.activeActivities.addAll(this.coreActivities);
    }

    @Deprecated
    public Set<Activity> getActiveActivities() {
        return Set.copyOf(this.activeActivities);
    }

    @Deprecated
    public List<BehaviorControl<? super E>> getRunningBehaviors() {
        var running = new java.util.ArrayList<BehaviorControl<? super E>>();
        for (var behavior : orderedBehaviors()) {
            if (behavior.getStatus() == Behavior.Status.RUNNING) running.add(behavior);
        }
        return running;
    }

    // Flatten only when the activity layout changes. One control can belong to several activities.
    private List<BehaviorControl<? super E>> orderedBehaviors() {
        if (orderDirty) {
            var seen = new java.util.IdentityHashMap<BehaviorControl<? super E>, Boolean>();
            orderedBehaviors.clear();
            for (var groups : availableBehaviorsByPriority.values()) {
                for (var group : groups.values()) {
                    for (var behavior : group) {
                        if (seen.put(behavior, true) == null) orderedBehaviors.add(behavior);
                    }
                }
            }
            orderDirty = false;
        }
        return orderedBehaviors;
    }

    public void useDefaultActivity() {
        this.setActiveActivity(this.defaultActivity);
    }

    public Optional<Activity> getActiveNonCoreActivity() {
        for (Activity activity : this.activeActivities) {
            if (!this.coreActivities.contains(activity)) {
                return Optional.of(activity);
            }
        }

        return Optional.empty();
    }

    public void setActiveActivityIfPossible(Activity activity) {
        if (this.activityRequirementsAreMet(activity)) {
            this.setActiveActivity(activity);
        } else {
            this.useDefaultActivity();
        }
    }

    private void setActiveActivity(Activity activity) {
        if (!this.isActive(activity)) {
            this.eraseMemoriesForOtherActivitesThan(activity);
            this.activeActivities.clear();
            this.activeActivities.addAll(this.coreActivities);
            this.activeActivities.add(activity);
        }
    }

    private void eraseMemoriesForOtherActivitesThan(Activity activity) {
        for (Activity oldActivity : this.activeActivities) {
            if (oldActivity != activity && !coreActivities.contains(oldActivity)) {
                Set<MemoryModuleType<?>> memoryModuleTypes = this.activityMemoriesToEraseWhenStopped.get(oldActivity);
                if (memoryModuleTypes != null) {
                    for (MemoryModuleType<?> memoryModuleType : memoryModuleTypes) {
                        this.eraseMemory(memoryModuleType);
                    }
                }
            }
        }
    }

    public void setActiveActivityToFirstValid(List<Activity> activities) {
        for (Activity activity : activities) {
            if (this.activityRequirementsAreMet(activity)) {
                this.setActiveActivity(activity);
                break;
            }
        }
    }

    private LegacySchedule legacy;
    private EnvironmentAttribute<Activity> schedule;
    private EnvironmentAttributeSystem lastEnvironment;
    private long lastScheduleUpdate;

    @Deprecated
    public void setSchedule(Schedule schedule) {
        if (legacy == null || legacy.schedule() != schedule) legacy = new LegacySchedule(schedule);
        this.schedule = null;
        lastEnvironment = null;
    }

    @Deprecated
    public void updateActivityFromSchedule(WorldServer world) {
        updateActivityFromSchedule(world.getTimeOfDay(), world.getTotalWorldTime());
    }

    @Deprecated
    public void updateActivityFromSchedule(long dayTime, long gameTime) {
        if (schedule != null) throw new IllegalStateException("Environment schedules require a position");
        if (legacy == null) legacy = new LegacySchedule(null);
        legacy.sample(dayTime, gameTime).ifPresent(this::setActiveActivityIfPossible);
    }

    public void setEnvironmentSchedule(EnvironmentAttribute<Activity> schedule) {
        if (this.schedule != schedule) lastEnvironment = null;
        this.schedule = schedule;
        legacy = null;
    }

    public void updateActivityFromSchedule(EnvironmentAttributeSystem environment, long gameTime, Vec3 position) {
        if (lastEnvironment == environment && gameTime >= lastScheduleUpdate
                && gameTime - lastScheduleUpdate <= 20) return;
        var selected = schedule == null ? Activity.IDLE : environment.getValue(schedule, position);
        lastScheduleUpdate = gameTime;
        lastEnvironment = environment;
        if (!isActive(selected)) setActiveActivityIfPossible(selected);
    }

    public void setDefaultActivity(Activity activity) {
        this.defaultActivity = activity;
    }

    public void addActivity(
        Activity activity,
        ImmutableList<? extends Pair<Integer, ? extends BehaviorControl<? super E>>> behaviorPriorityPairs,
        Set<Pair<MemoryModuleType<?>, MemoryStatus>> conditions,
        Set<MemoryModuleType<?>> memoriesToEraseWhenStopped
    ) {
        orderDirty = true;
        conditions.forEach(condition -> registerMemory(condition.getFirst()));
        memoriesToEraseWhenStopped.forEach(this::registerMemory);
        this.activityRequirements.put(activity, Set.copyOf(conditions));
        this.activityMemoriesToEraseWhenStopped.put(activity, Set.copyOf(memoriesToEraseWhenStopped));

        for (Pair<Integer, ? extends BehaviorControl<? super E>> pair : behaviorPriorityPairs) {
            BehaviorControl<? super E> behavior = (BehaviorControl<? super E>)pair.getSecond();

            for (MemoryModuleType<?> requiredMemory : behavior.getRequiredMemories()) {
                this.registerMemory(requiredMemory);
            }

            this.availableBehaviorsByPriority
                .computeIfAbsent(pair.getFirst(), key -> new LinkedHashMap<>())
                .computeIfAbsent(activity, key -> new LinkedHashSet<>())
                .add(behavior);
        }
    }

    public void removeAllBehaviors() {
        this.availableBehaviorsByPriority.clear();
        orderDirty = true;
    }

    public boolean isActive(Activity activity) {
        return this.activeActivities.contains(activity);
    }

    public void tick(WorldServer level, E body) {
        this.forgetOutdatedMemories();
        this.tickSensors(level, body);
        this.startEachNonRunningBehavior(level, body);
        this.tickEachRunningBehavior(level, body);
    }

    private void tickSensors(WorldServer level, E body) {
        for (Sensor<? super E> sensor : this.sensors.values()) {
            sensor.tick(level, body);
        }
    }

    private void forgetOutdatedMemories() {
        this.memories.values().forEach(MemorySlot::tick);
    }

    public void stopAll(WorldServer level, E body) {
        long timestamp = level.getTotalWorldTime();

        for (BehaviorControl<? super E> behavior : this.getRunningBehaviors()) {
            behavior.doStop(level, body, timestamp);
        }
    }

    private void startEachNonRunningBehavior(WorldServer level, E body) {
        long time = level.getTotalWorldTime();

        for (Map<Activity, Set<BehaviorControl<? super E>>> behavioursByActivities : this.availableBehaviorsByPriority.values()) {
            for (Entry<Activity, Set<BehaviorControl<? super E>>> behavioursForActivity : behavioursByActivities.entrySet()) {
                Activity activity = behavioursForActivity.getKey();
                if (this.activeActivities.contains(activity)) {
                    for (BehaviorControl<? super E> behavior : behavioursForActivity.getValue()) {
                        if (behavior.getStatus() == Behavior.Status.STOPPED) {
                            behavior.tryStart(level, body, time);
                        }
                    }
                }
            }
        }
    }

    private void tickEachRunningBehavior(WorldServer level, E body) {
        long timestamp = level.getTotalWorldTime();

        for (BehaviorControl<? super E> behavior : this.getRunningBehaviors()) {
            behavior.tickOrStop(level, body, timestamp);
        }
    }

    private boolean activityRequirementsAreMet(Activity activity) {
        if (!this.activityRequirements.containsKey(activity)) {
            return false;
        }

        for (Pair<MemoryModuleType<?>, MemoryStatus> memoryRequirement : this.activityRequirements.get(activity)) {
            MemoryModuleType<?> memoryType = memoryRequirement.getFirst();
            MemoryStatus memoryStatus = memoryRequirement.getSecond();
            if (!this.checkMemory(memoryType, memoryStatus)) {
                return false;
            }
        }

        return true;
    }

    private static boolean isEmptyCollection(Object object) {
        return object instanceof Collection<?> collection && collection.isEmpty();
    }

    public boolean hasSensor(SensorType<?> type) { return sensors.containsKey(type); }

    public boolean isBrainDead() {
        return this.memories.isEmpty() && this.sensors.isEmpty() && this.availableBehaviorsByPriority.isEmpty();
    }

    /** Implement on an AI-enabled EntityLiving. Create fresh behaviors in the activity supplier. */
    public interface Owner<E extends net.minecraft.EntityLiving> {
        Brain<E> makeBrain(Packed saved);

        default void updateActivity(Brain<E> brain) {}
    }

    @FunctionalInterface
    public interface ActivitySupplier<E extends EntityLivingBase> {
        List<ActivityData<E>> createActivities(E body);
    }

    public record Packed(MemoryMap memories) {
        public static final Brain.Packed EMPTY = new Brain.Packed(MemoryMap.EMPTY);
        public static final Codec<Brain.Packed> CODEC = RecordCodecBuilder.create(
            i -> i.group(MemoryMap.CODEC.fieldOf("memories").forGetter(Brain.Packed::memories)).apply(i, Brain.Packed::new)
        );
    }

    public static final class Provider<E extends EntityLivingBase> {
        private final Collection<? extends MemoryModuleType<?>> memoryTypes;
        private final Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes;
        private final Brain.ActivitySupplier<E> activities;

        private Provider(
            Collection<? extends MemoryModuleType<?>> memoryTypes,
            Collection<? extends SensorType<? extends Sensor<? super E>>> sensorTypes,
            Brain.ActivitySupplier<E> activities
        ) {
            this.memoryTypes = List.copyOf(memoryTypes);
            this.sensorTypes = List.copyOf(sensorTypes);
            this.activities = activities;
        }

        public Brain<E> makeBrain(E body, Brain.Packed packed) {
            List<ActivityData<E>> activities = this.activities.createActivities(body);
            return new Brain<>(this.memoryTypes, this.sensorTypes, activities, packed.memories, body.getRNG());
        }
    }

    public interface Visitor {
        <U> void acceptEmpty(MemoryModuleType<U> type);

        <U> void accept(MemoryModuleType<U> type, U value);

        <U> void accept(MemoryModuleType<U> type, U value, long timeToLive);
    }
}
