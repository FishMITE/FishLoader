package net.minecraft.world.entity.ai.sensing;

import java.util.function.Supplier;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

public class SensorType<U extends Sensor<?>> {
    public static final SensorType<AdultSensor> NEAREST_ADULT = register("nearest_adult", AdultSensor::new);
    public static final SensorType<HurtBySensor> HURT_BY = register("hurt_by", HurtBySensor::new);
    public static final SensorType<VillageSensor> VILLAGE = register("village", VillageSensor::new);
    public static final SensorType<DummySensor> DUMMY = register("dummy", DummySensor::new);
    public static final SensorType<NearestLivingEntitySensor<EntityLivingBase>> NEAREST_LIVING_ENTITIES = register(
        "nearest_living_entities", NearestLivingEntitySensor::new
    );
    public static final SensorType<PlayerSensor> NEAREST_PLAYERS = register("nearest_players", PlayerSensor::new);

    public static void bootstrap() {}

    private final Supplier<U> factory;

    public SensorType(Supplier<U> factory) {
        this.factory = factory;
    }

    public U create() {
        return this.factory.get();
    }

    private static <U extends Sensor<?>> SensorType<U> register(String name, Supplier<U> factory) {
        return Registry.register(BuiltInRegistries.SENSOR_TYPE, Identifier.withDefaultNamespace(name), new SensorType<>(factory));
    }
}
