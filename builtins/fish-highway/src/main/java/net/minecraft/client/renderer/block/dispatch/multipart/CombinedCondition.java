package net.minecraft.client.renderer.block.dispatch.multipart;

import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.util.StringRepresentable;
import net.minecraft.util.FishUtil;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.BlockState;

public record CombinedCondition(CombinedCondition.Operation operation, List<Condition> terms) implements Condition {
    @Override
    public <O> Predicate<BlockState> instantiate(StateDefinition<O, BlockState> definition) {
        return this.operation.apply(Lists.transform(this.terms, c -> c.instantiate(definition)));
    }

    public enum Operation implements StringRepresentable {
        AND("AND") {
            @Override
            public <V> Predicate<V> apply(List<Predicate<V>> terms) {
                return FishUtil.allOf(terms);
            }
        },
        OR("OR") {
            @Override
            public <V> Predicate<V> apply(List<Predicate<V>> terms) {
                return FishUtil.anyOf(terms);
            }
        };

        public static final Codec<CombinedCondition.Operation> CODEC = StringRepresentable.fromEnum(CombinedCondition.Operation::values);
        private final String name;

        Operation(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }

        public abstract <V> Predicate<V> apply(List<Predicate<V>> terms);
    }
}
