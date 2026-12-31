package net.minecraft.world.effect;

import net.minecraft.Potion;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;

public final class MobEffects {
    private MobEffects() {}

    private static Holder<MobEffect> register(ResourceKey<MobEffect> key, int slot) {
        return Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT, key, new NativeMobEffect(Potion.potionTypes[slot]));
    }

    public static final Holder<MobEffect> SPEED = register(MobEffectIds.SPEED, 1);
    public static final Holder<MobEffect> SLOWNESS = register(MobEffectIds.SLOWNESS, 2);
    public static final Holder<MobEffect> HASTE = register(MobEffectIds.HASTE, 3);
    public static final Holder<MobEffect> MINING_FATIGUE = register(MobEffectIds.MINING_FATIGUE, 4);
    public static final Holder<MobEffect> STRENGTH = register(MobEffectIds.STRENGTH, 5);
    public static final Holder<MobEffect> INSTANT_HEALTH = register(MobEffectIds.INSTANT_HEALTH, 6);
    public static final Holder<MobEffect> INSTANT_DAMAGE = register(MobEffectIds.INSTANT_DAMAGE, 7);
    public static final Holder<MobEffect> JUMP_BOOST = register(MobEffectIds.JUMP_BOOST, 8);
    public static final Holder<MobEffect> NAUSEA = register(MobEffectIds.NAUSEA, 9);
    public static final Holder<MobEffect> REGENERATION = register(MobEffectIds.REGENERATION, 10);
    public static final Holder<MobEffect> RESISTANCE = register(MobEffectIds.RESISTANCE, 11);
    public static final Holder<MobEffect> FIRE_RESISTANCE = register(MobEffectIds.FIRE_RESISTANCE, 12);
    public static final Holder<MobEffect> WATER_BREATHING = register(MobEffectIds.WATER_BREATHING, 13);
    public static final Holder<MobEffect> INVISIBILITY = register(MobEffectIds.INVISIBILITY, 14);
    public static final Holder<MobEffect> BLINDNESS = register(MobEffectIds.BLINDNESS, 15);
    public static final Holder<MobEffect> NIGHT_VISION = register(MobEffectIds.NIGHT_VISION, 16);
    public static final Holder<MobEffect> HUNGER = register(MobEffectIds.HUNGER, 17);
    public static final Holder<MobEffect> WEAKNESS = register(MobEffectIds.WEAKNESS, 18);
    public static final Holder<MobEffect> POISON = register(MobEffectIds.POISON, 19);
    public static final Holder<MobEffect> WITHER = register(MobEffectIds.WITHER, 20);
    public static final Holder<MobEffect> HEALTH_BOOST = register(MobEffectIds.HEALTH_BOOST, 21);
    public static final Holder<MobEffect> ABSORPTION = register(MobEffectIds.ABSORPTION, 22);
    public static final Holder<MobEffect> SATURATION = register(MobEffectIds.SATURATION, 23);

    public static final Holder<MobEffect> LEVITATION = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            MobEffectIds.LEVITATION, new MobEffect(MobEffectCategory.HARMFUL, 13565951));
    public static final Holder<MobEffect> SLOW_FALLING = Registry.registerForHolder(BuiltInRegistries.MOB_EFFECT,
            MobEffectIds.SLOW_FALLING, new MobEffect(MobEffectCategory.BENEFICIAL, 15978425));

    public static void bootstrap() {}
}
