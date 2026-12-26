package org.moddedmite.fishloader.builtin.worldgen.game;

import com.google.gson.JsonParser;
import com.mojang.serialization.*;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MaterialConditionTypesTest {
    private record Above(int y) implements MaterialCondition {
        static final MapCodec<Above> CODEC = Codec.INT.fieldOf("y").xmap(Above::new,Above::y);
        public MapCodec<Above> codec() { return CODEC; }
        public Predicate<MaterialRules.Context> compile() { return c -> c.y() > y; }
    }

    @Test void registrationsAreLocalAndFreezeOnce() {
        var id = Identifier.parse("demo:above");
        var types = new MaterialConditionTypes().register(id,Above.CODEC);
        assertThrows(IllegalArgumentException.class,() -> types.register(id,Above.CODEC));
        assertThrows(IllegalArgumentException.class,() -> types.register(Identifier.parse("demo:alias"),Above.CODEC));
        assertThrows(IllegalArgumentException.class,() -> new MaterialConditionTypes()
                .register(Identifier.parse("steep"),Above.CODEC));
        var codec = types.freeze();
        assertSame(codec,types.freeze());
        assertThrows(IllegalStateException.class,() -> types.register(id,Above.CODEC));
        var json = codec.encodeStart(JsonOps.INSTANCE,new Above(-2)).getOrThrow();
        assertEquals(new Above(-2),codec.parse(JsonOps.INSTANCE,json).getOrThrow());
        var empty = new MaterialConditionTypes().freeze();
        assertTrue(empty.parse(JsonOps.INSTANCE,json).error().orElseThrow().message().contains("demo:above"));
        assertTrue(empty.encodeStart(JsonOps.INSTANCE,new Above(0)).error().isPresent());
        assertTrue(codec.parse(JsonOps.INSTANCE,JsonParser.parseString("""
                {"type":"demo:above"}
                """)).error().isPresent());
    }
}
