package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import net.minecraft.Damage;
import net.minecraft.Entity;
import net.minecraft.EntityLivingBase;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.FloatProvider;
import net.minecraft.util.valueproviders.FloatProviders;
import net.minecraft.world.damagesource.DamageSources;
import net.minecraft.world.damagesource.DamageType;

final class EntityEffects {
    private EntityEffects() {}

    static void bootstrap() {
        var entities = BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE;
        Registry.register(entities, "mite:arrow_damage", ArrowDamage.TYPE);
        Registry.register(entities, "mite:arrow_knockback", ArrowKnockback.TYPE);
        register("ignite", Ignite.TYPE);
        register("apply_impulse", Impulse.TYPE);
        register("apply_mob_effect", ApplyMobEffect.TYPE);
        register("damage_entity", DamageEntity.TYPE);
        register("play_sound", PlaySound.TYPE);
        register("spawn_particles", SpawnParticlesEffect.TYPE);
        Registry.register(BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE, "minecraft:all_of", AllOf.TYPE);
        var locations = BuiltInRegistries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE;
        Registry.register(locations, "minecraft:all_of", Locations.TYPE);
        Registry.register(locations, "minecraft:attribute", EnchantmentAttributeEffect.TYPE);
    }

    private static void register(String name, MapCodec<? extends EnchantmentEntityEffect> type) {
        Registry.register(BuiltInRegistries.ENCHANTMENT_ENTITY_EFFECT_TYPE, "minecraft:" + name, type);
        Registry.register(BuiltInRegistries.ENCHANTMENT_LOCATION_BASED_EFFECT_TYPE, "minecraft:" + name, type);
    }

    record AllOf(List<EnchantmentEntityEffect> effects) implements EnchantmentEntityEffect {
        static final MapCodec<AllOf> TYPE = EnchantmentEntityEffect.CODEC.listOf().fieldOf("effects")
                .xmap(AllOf::new, AllOf::effects);
        AllOf { effects = List.copyOf(effects); }
        public MapCodec<AllOf> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            for (var effect : effects) effect.apply(c, target);
        }
    }

    record Locations(List<EnchantmentLocationBasedEffect> effects) implements EnchantmentLocationBasedEffect {
        static final MapCodec<Locations> TYPE = EnchantmentLocationBasedEffect.CODEC.listOf().fieldOf("effects")
                .xmap(Locations::new, Locations::effects);
        Locations { effects = List.copyOf(effects); }
        public MapCodec<Locations> codec() { return TYPE; }
        public void onChanged(EnchantmentContext c, boolean active) {
            for (var effect : effects) effect.onChanged(c, active);
        }
        public void onDeactivated(EnchantmentContext c) {
            for (var effect : effects) effect.onDeactivated(c);
        }
    }

    record ArrowDamage(LevelBasedValue amount) implements EnchantmentEntityEffect {
        static final MapCodec<ArrowDamage> TYPE = LevelBasedValue.CODEC.fieldOf("amount")
                .xmap(ArrowDamage::new, ArrowDamage::amount);
        public MapCodec<ArrowDamage> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            if (target instanceof net.minecraft.EntityArrow arrow) {
                double result = arrow.getDamage() + amount.calculate(c.level());
                if (Double.isFinite(result)) arrow.setDamage(Math.max(0, result));
            }
        }
    }

    record ArrowKnockback(LevelBasedValue strength) implements EnchantmentEntityEffect {
        static final MapCodec<ArrowKnockback> TYPE = LevelBasedValue.CODEC.fieldOf("strength")
                .xmap(ArrowKnockback::new, ArrowKnockback::strength);
        public MapCodec<ArrowKnockback> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            if (target instanceof net.minecraft.EntityArrow arrow)
                arrow.setKnockbackStrength(Math.clamp(Math.round(strength.calculate(c.level())), 0, 255));
        }
    }

    record Ignite(LevelBasedValue duration) implements EnchantmentEntityEffect {
        static final MapCodec<Ignite> TYPE = LevelBasedValue.CODEC.fieldOf("duration").xmap(Ignite::new, Ignite::duration);
        public MapCodec<Ignite> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            int seconds = Math.round(duration.calculate(c.level()));
            if (seconds > 0) target.setFire(Math.min(seconds, Integer.MAX_VALUE / 20));
        }
    }

    record Vector(double x, double y, double z) {
        static final Codec<Vector> CODEC = Codec.doubleRange(-Double.MAX_VALUE, Double.MAX_VALUE).listOf(3, 3)
                .xmap(v -> new Vector(v.get(0), v.get(1), v.get(2)), v -> List.of(v.x, v.y, v.z));
    }

    record Impulse(Vector direction, Vector scale, LevelBasedValue magnitude) implements EnchantmentEntityEffect {
        static final MapCodec<Impulse> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                Vector.CODEC.fieldOf("direction").forGetter(Impulse::direction),
                Vector.CODEC.fieldOf("coordinate_scale").forGetter(Impulse::scale),
                LevelBasedValue.CODEC.fieldOf("magnitude").forGetter(Impulse::magnitude)
        ).apply(i, Impulse::new));
        public MapCodec<Impulse> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            // Rotate from the affected entity's view space, then scale in world space.
            double pitch = Math.toRadians(target.rotationPitch), yaw = Math.toRadians(target.rotationYaw);
            double z = direction.y * Math.sin(pitch) + direction.z * Math.cos(pitch);
            double m = magnitude.calculate(c.level());
            double dx = (direction.x * Math.cos(yaw) - z * Math.sin(yaw)) * scale.x * m;
            double dy = (direction.y * Math.cos(pitch) - direction.z * Math.sin(pitch)) * scale.y * m;
            double dz = (direction.x * Math.sin(yaw) + z * Math.cos(yaw)) * scale.z * m;
            if (!Double.isFinite(dx + dy + dz)) return;
            target.addVelocity(dx, dy, dz);
            target.velocityChanged = true;
        }
    }

    private static float between(EnchantmentContext c, LevelBasedValue min, LevelBasedValue max) {
        float lo = min.calculate(c.level()), hi = max.calculate(c.level());
        return lo + (hi - lo) * c.random().nextFloat();
    }

    record ApplyMobEffect(HolderSet<MobEffect> effects, LevelBasedValue minDuration, LevelBasedValue maxDuration,
                          LevelBasedValue minAmplifier, LevelBasedValue maxAmplifier) implements EnchantmentEntityEffect {
        static final MapCodec<ApplyMobEffect> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                RegistryCodecs.holderSet(Registries.MOB_EFFECT).fieldOf("to_apply").forGetter(ApplyMobEffect::effects),
                LevelBasedValue.CODEC.fieldOf("min_duration").forGetter(ApplyMobEffect::minDuration),
                LevelBasedValue.CODEC.fieldOf("max_duration").forGetter(ApplyMobEffect::maxDuration),
                LevelBasedValue.CODEC.fieldOf("min_amplifier").forGetter(ApplyMobEffect::minAmplifier),
                LevelBasedValue.CODEC.fieldOf("max_amplifier").forGetter(ApplyMobEffect::maxAmplifier)
        ).apply(i, ApplyMobEffect::new));
        public MapCodec<ApplyMobEffect> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            if (!(target instanceof EntityLivingBase living) || effects.size() == 0) return;
            var potion = effects.get(c.random().nextInt(effects.size()));
            int ticks = Math.round(between(c, minDuration, maxDuration) * 20);
            int amplifier = Math.clamp(Math.round(between(c, minAmplifier, maxAmplifier)), 0, 255);
            if (ticks > 0) ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)living)
                    .addEffect(new MobEffectInstance(potion, ticks, amplifier), c.owner());
        }
    }

    record DamageEntity(LevelBasedValue min, LevelBasedValue max, Holder<DamageType> type) implements EnchantmentEntityEffect {
        static final MapCodec<DamageEntity> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                LevelBasedValue.CODEC.fieldOf("min_damage").forGetter(DamageEntity::min),
                LevelBasedValue.CODEC.fieldOf("max_damage").forGetter(DamageEntity::max),
                DamageType.CODEC.fieldOf("damage_type").forGetter(DamageEntity::type)
        ).apply(i, DamageEntity::new));
        public MapCodec<DamageEntity> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            float amount = between(c, min, max);
            if (amount > 0 && Float.isFinite(amount)) {
                var source = DamageSources.forWorld(c.world()).source(type.unwrapKey().orElseThrow(), c.owner());
                target.attackEntityFrom(new Damage(source, amount));
            }
        }
    }

    record PlaySound(List<Holder<SoundEvent>> sounds, FloatProvider volume, FloatProvider pitch) implements EnchantmentEntityEffect {
        private static final Codec<List<Holder<SoundEvent>>> SOUNDS = Codec.withAlternative(
                SoundEvent.CODEC.listOf(1, 255), SoundEvent.CODEC, List::of);
        static final MapCodec<PlaySound> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
                SOUNDS.fieldOf("sound").forGetter(PlaySound::sounds),
                FloatProviders.codec(1e-5F, 10).fieldOf("volume").forGetter(PlaySound::volume),
                FloatProviders.codec(1e-5F, 2).fieldOf("pitch").forGetter(PlaySound::pitch)
        ).apply(i, PlaySound::new));
        public MapCodec<PlaySound> codec() { return TYPE; }
        public void apply(EnchantmentContext c, Entity target) {
            var sound = sounds.get(Math.min(c.level(), sounds.size()) - 1).value();
            var random = RandomSource.create(c.random().nextLong());
            c.world().playSoundAtEntity(target, sound.location().toString(), volume.sample(random), pitch.sample(random));
        }
    }
}
