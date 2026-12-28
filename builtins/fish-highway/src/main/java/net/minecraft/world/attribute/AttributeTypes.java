package net.minecraft.world.attribute;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.schedule.Activity;

public interface AttributeTypes {
    AttributeType<Activity> ACTIVITY = Registry.register(BuiltInRegistries.ATTRIBUTE_TYPE, "activity",
            AttributeType.ofNotInterpolated(BuiltInRegistries.ACTIVITY.byNameCodec()));

    static void bootstrap() {}
}
