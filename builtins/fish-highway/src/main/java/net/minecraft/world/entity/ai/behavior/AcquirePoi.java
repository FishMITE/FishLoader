package net.minecraft.world.entity.ai.behavior;

import com.mojang.datafixers.util.Pair;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Holder;
import net.minecraft.WorldServer;
import java.util.Random;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.level.pathfinder.Path;
import java.util.concurrent.atomic.AtomicLong;

public class AcquirePoi {
    public static final int SCAN_RANGE = 48;

    public static BehaviorControl<PathfinderMob> create(
        Predicate<Holder<PoiType>> poiType,
        MemoryModuleType<GlobalPos> memoryToAcquire,
        boolean onlyIfAdult,
        Optional<net.minecraft.EnumEntityState> onPoiAcquisitionEvent,
        BiPredicate<WorldServer, BlockPos> validPoi
    ) {
        return create(poiType, memoryToAcquire, memoryToAcquire, onlyIfAdult, onPoiAcquisitionEvent, validPoi);
    }

    public static BehaviorControl<PathfinderMob> create(
        Predicate<Holder<PoiType>> poiType, MemoryModuleType<GlobalPos> memoryToAcquire, boolean onlyIfAdult, Optional<net.minecraft.EnumEntityState> onPoiAcquisitionEvent
    ) {
        return create(poiType, memoryToAcquire, memoryToAcquire, onlyIfAdult, onPoiAcquisitionEvent, (l, p) -> true);
    }

    public static BehaviorControl<PathfinderMob> create(
        Predicate<Holder<PoiType>> poiType,
        MemoryModuleType<GlobalPos> memoryToValidate,
        MemoryModuleType<GlobalPos> memoryToAcquire,
        boolean onlyIfAdult,
        Optional<net.minecraft.EnumEntityState> onPoiAcquisitionEvent,
        BiPredicate<WorldServer, BlockPos> validPoi
    ) {
        int batchSize = 5;
        int rate = 20;
        AtomicLong nextScheduledStart = new AtomicLong(Long.MIN_VALUE);
        Long2ObjectMap<AcquirePoi.JitteredLinearRetry> batchCache = new Long2ObjectOpenHashMap<>();
        OneShot<PathfinderMob> acquirePoi = BehaviorBuilder.create(
            i -> i.group(i.absent(memoryToAcquire))
                .apply(
                    i,
                    toAcquire -> (level, body, timestamp) -> {
                        if (onlyIfAdult && body.isChild()) {
                            return false;
                        }

                        Random random = body.getRNG();
                        if (nextScheduledStart.get() == Long.MIN_VALUE) {
                            nextScheduledStart.set(timestamp + random.nextInt(rate));
                            return false;
                        }

                        if (timestamp < nextScheduledStart.get()) {
                            return false;
                        }

                        nextScheduledStart.set(timestamp + rate + random.nextInt(rate));
                        PoiManager poiManager = PoiManager.of(level);
                        batchCache.long2ObjectEntrySet().removeIf(entry -> !entry.getValue().isStillValid(timestamp));
                        Predicate<BlockPos> cacheTest = pos -> {
                            AcquirePoi.JitteredLinearRetry retryMarker = batchCache.get(pos.asLong());
                            if (retryMarker == null) {
                                return true;
                            }

                            if (!retryMarker.shouldRetry(timestamp)) {
                                return false;
                            }

                            retryMarker.markAttempt(timestamp);
                            return true;
                        };
                        Set<Pair<Holder<PoiType>, BlockPos>> poiPositions = poiManager.findAllClosestFirstWithType(
                                poiType, cacheTest, body.blockPosition(), SCAN_RANGE, PoiManager.Occupancy.HAS_SPACE
                            )
                            .limit(batchSize)
                            .filter(px -> validPoi.test(level, (BlockPos)px.getSecond()))
                            .collect(Collectors.toSet());
                        Path path = findPathToPois(body, poiPositions);
                        if (path != null && path.canReach()) {
                            BlockPos targetPos = path.getTarget();
                            if (poiManager.take(poiType, (t, poiPos) -> poiPos.equals(targetPos), targetPos, 1).isPresent()) {
                                toAcquire.set(GlobalPos.of(level, targetPos));
                                onPoiAcquisitionEvent.ifPresent(event -> level.setEntityState(body, event));
                                batchCache.clear();
                            }
                        } else {
                            for (Pair<Holder<PoiType>, BlockPos> p : poiPositions) {
                                batchCache.computeIfAbsent(p.getSecond().asLong(), key -> new AcquirePoi.JitteredLinearRetry(random, timestamp));
                            }
                        }

                        return true;
                    }
                )
        );
        return memoryToAcquire == memoryToValidate
            ? acquirePoi
            : BehaviorBuilder.create(i -> i.group(i.absent(memoryToValidate), i.ifTriggered(acquirePoi)).apply(i, (unused, triggered) -> (level, body, time) -> true));
    }

    public static Path findPathToPois(Mob body, Set<Pair<Holder<PoiType>, BlockPos>> pois) {
        if (pois.isEmpty()) {
            return null;
        }

        Set<BlockPos> targets = new HashSet<>();
        int maxRange = 1;

        for (Pair<Holder<PoiType>, BlockPos> p : pois) {
            maxRange = Math.max(maxRange, p.getFirst().value().validRange());
            targets.add(p.getSecond());
        }

        return body.getNavigation().createPath(targets, maxRange);
    }

    private static class JitteredLinearRetry {
        private static final int MIN_INTERVAL_INCREASE = 40;
        private static final int MAX_INTERVAL_INCREASE = 80;
        private static final int MAX_RETRY_PATHFINDING_INTERVAL = 400;
        private final Random random;
        private long previousAttemptTimestamp;
        private long nextScheduledAttemptTimestamp;
        private int currentDelay;

        public JitteredLinearRetry(Random random, long firstAttemptTimestamp) {
            this.random = random;
            this.markAttempt(firstAttemptTimestamp);
        }

        public void markAttempt(long timestamp) {
            this.previousAttemptTimestamp = timestamp;
            int suggestedDelay = this.currentDelay + this.random.nextInt(40) + 40;
            this.currentDelay = Math.min(suggestedDelay, 400);
            this.nextScheduledAttemptTimestamp = timestamp + this.currentDelay;
        }

        public boolean isStillValid(long timestamp) {
            return timestamp - this.previousAttemptTimestamp < 400L;
        }

        public boolean shouldRetry(long timestamp) {
            return timestamp >= this.nextScheduledAttemptTimestamp;
        }

        @Override
        public String toString() {
            return "RetryMarker{, previousAttemptAt="
                + this.previousAttemptTimestamp
                + ", nextScheduledAttemptAt="
                + this.nextScheduledAttemptTimestamp
                + ", currentDelay="
                + this.currentDelay
                + "}";
        }
    }
}
