package net.minecraft.world.attribute.modifier;

import com.mojang.serialization.Codec;
import java.util.Map;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.LerpFunction;
import net.minecraft.world.level.biome.MobSpawnSettings;

public interface AttributeModifier<Subject, Argument> {
    Map<AttributeModifier.OperationId, AttributeModifier<MobSpawnSettings, ?>> MOB_SPAWN_SETTINGS_LIBRARY = Map.of(
        AttributeModifier.OperationId.OVERLAY, MobSpawnSettingsModifier.overlay()
    );

    static <Value> AttributeModifier<Value, Value> override() {
        return (AttributeModifier<Value, Value>)AttributeModifier.OverrideModifier.INSTANCE;
    }

    Subject apply(Subject subject, Argument argument);

    Codec<Argument> argumentCodec(EnvironmentAttribute<Subject> attribute);

    LerpFunction<Argument> argumentKeyframeLerp(EnvironmentAttribute<Subject> attribute);

    enum OperationId implements StringRepresentable {
        OVERRIDE("override"),
        ALPHA_BLEND("alpha_blend"),
        ADD("add"),
        SUBTRACT("subtract"),
        MULTIPLY("multiply"),
        BLEND_TO_GRAY("blend_to_gray"),
        MINIMUM("minimum"),
        MAXIMUM("maximum"),
        AND("and"),
        NAND("nand"),
        OR("or"),
        NOR("nor"),
        XOR("xor"),
        XNOR("xnor"),
        APPEND("append"),
        OVERLAY("overlay");

        public static final Codec<AttributeModifier.OperationId> CODEC = StringRepresentable.fromEnum(AttributeModifier.OperationId::values);
        private final String name;

        OperationId(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return this.name;
        }
    }

    record OverrideModifier<Value>() implements AttributeModifier<Value, Value> {
        private static final AttributeModifier.OverrideModifier<?> INSTANCE = new AttributeModifier.OverrideModifier<>();

        @Override
        public Value apply(Value subject, Value argument) {
            return argument;
        }

        @Override
        public Codec<Value> argumentCodec(EnvironmentAttribute<Value> attribute) {
            return attribute.valueCodec();
        }

        @Override
        public LerpFunction<Value> argumentKeyframeLerp(EnvironmentAttribute<Value> attribute) {
            return attribute.type().keyframeLerp();
        }
    }
}
