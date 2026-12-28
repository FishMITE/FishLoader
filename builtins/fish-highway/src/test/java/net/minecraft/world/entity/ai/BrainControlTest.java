package net.minecraft.world.entity.ai;

import com.mojang.datafixers.util.Pair;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.EntityLiving;
import net.minecraft.world.entity.ai.behavior.Behavior;
import net.minecraft.world.entity.ai.behavior.GateBehavior;
import net.minecraft.world.entity.ai.behavior.OneShot;
import net.minecraft.world.entity.ai.behavior.RunOne;
import net.minecraft.world.entity.ai.behavior.declarative.BehaviorBuilder;
import net.minecraft.world.entity.ai.memory.MemorySlot;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BrainControlTest {
    @Test void expiresOnTheStepAfterReachingZero() {
        var slot = MemorySlot.<String>create();
        slot.set("a", 1);
        slot.tick();
        assertEquals(0, slot.timeToLive());
        assertEquals("a", slot.value());
        slot.tick();
        assertFalse(slot.hasValue());
        slot.set("b", 0);
        slot.set("c");
        slot.tick();
        assertEquals("c", slot.value());
        assertFalse(slot.canExpire());
    }

    @Test void orderedGroupStopsAtFirstFailedCondition() {
        var calls = new AtomicInteger();
        OneShot<EntityLiving> count = BehaviorBuilder.triggerIf(body -> calls.incrementAndGet() > 0);
        var sequence = BehaviorBuilder.<EntityLiving>sequence((world, body, time) -> false, count);
        assertFalse(sequence.tryStart(null, null, 0));
        assertEquals(0, calls.get());
        OneShot<EntityLiving> all = BehaviorBuilder.create(i -> i.group(
                i.ifTriggered(count), i.ifTriggered(count), i.ifTriggered(count), i.ifTriggered(count))
                .apply(i, (a,b,c,d) -> (world,body,time) -> true));
        assertTrue(all.tryStart(null, null, 0));
        assertEquals(4, calls.get());
        all.tickOrStop(null, null, 0);
        assertEquals(Behavior.Status.STOPPED, all.getStatus());
    }

    @Test void gatePoliciesSelectOneOrAllSuccessfulChildren() {
        var calls = new AtomicInteger();
        OneShot<EntityLiving> a = BehaviorBuilder.triggerIf(body -> calls.incrementAndGet() > 0);
        OneShot<EntityLiving> b = BehaviorBuilder.triggerIf(body -> calls.incrementAndGet() > 0);
        var one = new RunOne<EntityLiving>(List.of(Pair.of(a, 1), Pair.of(b, 2)));
        assertTrue(one.tryStart(null, null, 0));
        assertEquals(1, calls.get());
        one.tickOrStop(null, null, 0);
        assertEquals(Behavior.Status.STOPPED, one.getStatus());
        var both = new GateBehavior<EntityLiving>(Map.of(), Set.of(), GateBehavior.OrderPolicy.ORDERED,
                GateBehavior.RunningPolicy.TRY_ALL, List.of(Pair.of(a, 1), Pair.of(b, 1)));
        assertTrue(both.tryStart(null, null, 1));
        assertEquals(3, calls.get());
        both.doStop(null, null, 1);
        assertEquals(Behavior.Status.STOPPED, a.getStatus());
        assertEquals(Behavior.Status.STOPPED, b.getStatus());
    }
}
