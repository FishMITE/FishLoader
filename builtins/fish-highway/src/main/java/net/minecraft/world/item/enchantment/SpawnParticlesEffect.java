package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.Entity;
import net.minecraft.WorldServer;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.Particles;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.FloatProviders;

record SpawnParticlesEffect(ParticleOptions particle, Position horizontal, Position vertical,
                            Velocity horizontalVelocity, Velocity verticalVelocity, FloatProvider speed)
        implements EnchantmentEntityEffect {
    static final MapCodec<SpawnParticlesEffect> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
            ParticleTypes.CODEC.fieldOf("particle").forGetter(SpawnParticlesEffect::particle),
            Position.CODEC.fieldOf("horizontal_position").forGetter(SpawnParticlesEffect::horizontal),
            Position.CODEC.fieldOf("vertical_position").forGetter(SpawnParticlesEffect::vertical),
            Velocity.CODEC.fieldOf("horizontal_velocity").forGetter(SpawnParticlesEffect::horizontalVelocity),
            Velocity.CODEC.fieldOf("vertical_velocity").forGetter(SpawnParticlesEffect::verticalVelocity),
            FloatProviders.CODEC.optionalFieldOf("speed", ConstantFloat.ZERO).forGetter(SpawnParticlesEffect::speed)
    ).apply(i, SpawnParticlesEffect::new));

    record Position(String type, float offset, float scale) {
        static final Codec<Position> CODEC = RecordCodecBuilder.<Position>create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Position::type),
                LevelBasedValue.NUMBER.optionalFieldOf("offset", 0F).forGetter(Position::offset),
                Codec.floatRange(Float.MIN_VALUE, Float.MAX_VALUE).optionalFieldOf("scale", 1F).forGetter(Position::scale)
        ).apply(i, Position::new)).validate(p -> p.type.equals("in_bounding_box")
                || p.type.equals("entity_position") && p.scale == 1
                ? DataResult.success(p) : DataResult.error(() -> "Invalid particle position or scale: " + p));
        double sample(double origin, double center, float size, RandomSource random) {
            return offset + (type.equals("entity_position") ? origin : center + (random.nextDouble() - 0.5) * size * scale);
        }
    }

    record Velocity(float scale, FloatProvider base) {
        static final Codec<Velocity> CODEC = RecordCodecBuilder.create(i -> i.group(
                LevelBasedValue.NUMBER.optionalFieldOf("movement_scale", 0F).forGetter(Velocity::scale),
                FloatProviders.CODEC.optionalFieldOf("base", ConstantFloat.ZERO).forGetter(Velocity::base)
        ).apply(i, Velocity::new));
        double sample(double motion, RandomSource random) { return scale * motion + base.sample(random); }
    }

    public MapCodec<SpawnParticlesEffect> codec() { return TYPE; }
    public void apply(EnchantmentContext c, Entity target) {
        if (!(c.world() instanceof WorldServer world)) return;
        var random = RandomSource.create(c.random().nextLong());
        double x = horizontal.sample(target.posX, target.posX, target.width, random);
        double y = vertical.sample(target.posY, target.posY + target.height / 2, target.height, random);
        double z = horizontal.sample(target.posZ, target.posZ, target.width, random);
        double vx = horizontalVelocity.sample(target.motionX, random);
        double vy = verticalVelocity.sample(target.motionY, random);
        double vz = horizontalVelocity.sample(target.motionZ, random);
        float factor = speed.sample(random);
        Particles.sendParticle(world, particle, x, y, z, vx * factor, vy * factor, vz * factor);
    }
}
