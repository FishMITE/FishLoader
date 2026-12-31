package net.minecraft.world.effect;

import net.minecraft.*;

/** Native effects keep their R196 identity, attribute UUIDs and MITE-specific gameplay. */
public final class NativeMobEffect extends MobEffect {
    private final Potion potion;

    NativeMobEffect(Potion potion) {
        super(potion.isBadEffect() ? MobEffectCategory.HARMFUL : MobEffectCategory.BENEFICIAL, potion.getLiquidColor());
        this.potion = potion;
    }

    @Override public void createModifiers(int amplifier, java.util.function.BiConsumer<net.minecraft.core.Holder<Attribute>, AttributeModifier> consumer) {
        var registry = net.minecraft.core.registries.BuiltInRegistries.ATTRIBUTE;
        for (Object entry : potion.func_111186_k().entrySet()) {
            var template = (java.util.Map.Entry<?, ?>)entry;
            var attribute = (Attribute)template.getKey();
            if (registry.getKeyOrNull(attribute) == null) continue;
            var base = (AttributeModifier)template.getValue();
            consumer.accept(registry.wrapAsHolder(attribute), new AttributeModifier(base.getID(), base.getName(),
                    potion.func_111183_a(amplifier, base), base.getOperation()));
        }
    }

    @Override public void removeAttributeModifiers(BaseAttributeMap attributes) {
        createModifiers(0, (attribute, modifier) -> {
            var instance = attributes.getAttributeInstance(attribute.value());
            if (instance != null) instance.removeModifier(modifier);
        });
    }

    @Override public boolean isInstantaneous() { return potion.isInstant(); }
    @Override public boolean shouldApplyEffectTickThisTick(int ticks, int amplifier) {
        return potion.isReady(ticks, amplifier);
    }
    @Override public boolean applyEffectTick(WorldServer level, EntityLivingBase mob, int amplifier) {
        potion.performEffect(mob, amplifier);
        return true;
    }
    @Override public void applyInstantaneousEffect(WorldServer level, Entity source, Entity owner,
                                                    EntityLivingBase mob, int amplifier, double scale) {
        if (potion == Potion.heal || potion == Potion.harm)
            potion.affectEntity(owner instanceof EntityLivingBase living ? living : null, mob, amplifier, scale);
        else potion.performEffect(mob, amplifier);
    }

    public static int bind(MobEffect effect) {
        if (effect instanceof NativeMobEffect nativeEffect) return nativeEffect.potion.id;
        for (int id = 24; id < Potion.potionTypes.length; id++) {
            if (Potion.potionTypes[id] == null) return new Adapter(id, effect).id;
        }
        throw new IllegalStateException("No free R196 effect slot");
    }

    /** R196 invokes these hooks for splash impact, inventory rendering and attribute changes. */
    private static final class Adapter extends Potion {
        private final MobEffect effect;
        Adapter(int id, MobEffect effect) {
            super(id, effect.getCategory() == MobEffectCategory.HARMFUL, effect.getColor());
            this.effect = effect;
        }
        @Override public String getName() { return effect.getDescriptionId(); }
        @Override public boolean isInstant() { return effect.isInstantaneous(); }
        @Override public boolean isReady(int ticks, int amplifier) {
            return effect.shouldApplyEffectTickThisTick(ticks, amplifier);
        }
        @Override public void performEffect(EntityLivingBase mob, int amplifier) {
            if (mob.worldObj instanceof WorldServer level) effect.applyEffectTick(level, mob, amplifier);
        }
        @Override public void affectEntity(EntityLivingBase owner, EntityLivingBase mob, int amplifier, double scale) {
            if (mob.worldObj instanceof WorldServer level)
                effect.applyInstantaneousEffect(level, null, owner, mob, amplifier, scale);
        }
        @Override public void applyAttributesModifiersToEntity(EntityLivingBase mob, BaseAttributeMap map, int amplifier) {
            effect.addAttributeModifiers(map, amplifier);
        }
        @Override public void removeAttributesModifiersFromEntity(EntityLivingBase mob, BaseAttributeMap map, int amplifier) {
            effect.removeAttributeModifiers(map);
        }
    }
}
