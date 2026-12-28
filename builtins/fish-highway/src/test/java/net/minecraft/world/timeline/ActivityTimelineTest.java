package net.minecraft.world.timeline;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.util.List;
import java.util.Optional;
import net.minecraft.util.*;
import net.minecraft.world.attribute.LerpFunction;
import net.minecraft.world.entity.ai.behavior.ShufflingList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ActivityTimelineTest {
    @Test void cycleHandlesFirstFrameOffsetNegativeTicksAndBoundary() {
        var track = new KeyframeTrack.Builder<String>().addKeyframe(10, "awake").addKeyframe(12, "rest").build();
        var sampler = track.bakeSampler(Optional.of(24), LerpFunction.ofConstant());
        assertEquals("rest", sampler.sample(-1));
        assertEquals("rest", sampler.sample(9));
        assertEquals("awake", sampler.sample(10));
        assertEquals("awake", sampler.sample(11));
        assertEquals("rest", sampler.sample(12));
        assertEquals("awake", sampler.sample(34));
        assertThrows(IllegalArgumentException.class, () -> track.bakeSampler(Optional.of(0), LerpFunction.ofConstant()));
        assertThrows(IllegalArgumentException.class, () -> track.bakeSampler(Optional.of(11), LerpFunction.ofConstant()));
    }

    @Test void rejectsInvalidOrderingAndWeightFromData() {
        assertThrows(IllegalArgumentException.class, () -> new KeyframeTrack<>(
                List.of(new Keyframe<>(2, 1), new Keyframe<>(1, 2)), EasingType.LINEAR));
        var json = JsonParser.parseString("[{\"data\":\"bad\",\"weight\":0}]");
        assertTrue(ShufflingList.codec(Codec.STRING).parse(JsonOps.INSTANCE, json).error().isPresent());
    }

    @Test void interpolationAndNonLoopingLimits() {
        var track = new KeyframeTrack.Builder<Float>().addKeyframe(2, 2f).addKeyframe(6, 10f).build();
        var sampler = track.bakeSampler(Optional.empty(), LerpFunction.ofFloat());
        assertEquals(2f, sampler.sample(-1));
        assertEquals(6f, sampler.sample(4));
        assertEquals(10f, sampler.sample(7));
    }
}
