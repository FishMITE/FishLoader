package example;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.condition.MaterialCondition;
import org.moddedmite.fishloader.builtin.highway.game.worldgen.terrain.MaterialConditionTypes;

record AtHeight(int y) implements MaterialCondition {
    static final MapCodec<AtHeight> CODEC = Codec.INT.fieldOf("y").xmap(AtHeight::new,AtHeight::y);

    static MaterialConditionTypes types() {
        return new MaterialConditionTypes().register(Identifier.parse("example:at_height"),CODEC);
    }

    @Override public MapCodec<AtHeight> codec() { return CODEC; }
    @Override public Predicate<MaterialRules.Context> compile() { return context -> context.y() == y; }
}
