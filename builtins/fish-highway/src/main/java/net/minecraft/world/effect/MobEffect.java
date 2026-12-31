package net.minecraft.world.effect;

import com.mojang.serialization.Codec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.*;
import net.minecraft.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemAttributeModifiers.Operation;

public class MobEffect implements net.neoforged.neoforge.common.extensions.IMobEffectExtension {
    public static final Codec<Holder<MobEffect>> CODEC = Codec.lazyInitialized(() -> BuiltInRegistries.MOB_EFFECT.holderByNameCodec());
    public static final StreamCodec<RegistryFriendlyByteBuf, Holder<MobEffect>> STREAM_CODEC =
            ByteBufCodecs.holderRegistry(Registries.MOB_EFFECT);

    private final MobEffectCategory category;
    private final int color;
    private int blendInDurationTicks, blendOutDurationTicks, blendOutAdvanceTicks;
    private final Map<Holder<Attribute>, AttributeTemplate> attributeModifiers = new LinkedHashMap<>();

    protected MobEffect(MobEffectCategory category, int color) {
        this.category = Objects.requireNonNull(category);
        this.color = color;
    }

    public boolean applyEffectTick(WorldServer level, EntityLivingBase mob, int amplifier) { return true; }
    public void applyInstantaneousEffect(WorldServer level, Entity source, Entity owner, EntityLivingBase mob,
                                         int amplifier, double scale) {
        applyEffectTick(level, mob, amplifier);
    }
    public boolean shouldApplyEffectTickThisTick(int tickCount, int amplifier) { return false; }
    public void onEffectStarted(EntityLivingBase mob, int amplifier) {}
    public void onEffectAdded(EntityLivingBase mob, int amplifier) {}
    public void onMobRemoved(WorldServer level, EntityLivingBase mob, int amplifier) {}
    public void onMobHurt(WorldServer level, EntityLivingBase mob, int amplifier, DamageSource source, float damage) {}
    public boolean isInstantaneous() { return false; }
    public MobEffectCategory getCategory() { return category; }
    public int getColor() { return color; }
    public boolean isBeneficial() { return category == MobEffectCategory.BENEFICIAL; }
    public String getDescriptionId() {
        var id = BuiltInRegistries.MOB_EFFECT.getResourceKeyOrThrow(this).identifier();
        return "effect." + id.getNamespace() + "." + id.getPath().replace('/', '.');
    }

    public int getBlendInDurationTicks() { return blendInDurationTicks; }
    public int getBlendOutDurationTicks() { return blendOutDurationTicks; }
    public int getBlendOutAdvanceTicks() { return blendOutAdvanceTicks; }
    public MobEffect setBlendDuration(int ticks) { return setBlendDuration(ticks, ticks, ticks); }
    public MobEffect setBlendDuration(int inTicks, int outTicks, int advanceTicks) {
        blendInDurationTicks = inTicks;
        blendOutDurationTicks = outTicks;
        blendOutAdvanceTicks = advanceTicks;
        return this;
    }

    public MobEffect addAttributeModifier(Holder<Attribute> attribute, Identifier id, double amount, Operation operation) {
        attributeModifiers.put(attribute, new AttributeTemplate(id, amount, operation, null));
        return this;
    }
    public MobEffect addAttributeModifier(Holder<Attribute> attribute, Identifier id, Operation operation, IntToDoubleFunction curve) {
        attributeModifiers.put(attribute, new AttributeTemplate(id, curve.applyAsDouble(0), operation, curve));
        return this;
    }
    public void createModifiers(int amplifier, BiConsumer<Holder<Attribute>, AttributeModifier> consumer) {
        attributeModifiers.forEach((attribute, template) -> consumer.accept(attribute, template.create(amplifier)));
    }
    public void removeAttributeModifiers(BaseAttributeMap attributes) {
        attributeModifiers.forEach((attribute, template) -> {
            var instance = attributes.getAttributeInstance(attribute.value());
            if (instance == null) return;
            var previous = instance.getModifier(template.uuid());
            if (previous != null) instance.removeModifier(previous);
        });
    }
    public void addAttributeModifiers(BaseAttributeMap attributes, int amplifier) {
        removeAttributeModifiers(attributes);
        createModifiers(amplifier, (attribute, modifier) -> {
            var instance = attributes.getAttributeInstance(attribute.value());
            if (instance != null) instance.applyModifier(modifier);
        });
    }

    public record AttributeTemplate(Identifier id, double amount, Operation operation, IntToDoubleFunction curve) {
        private UUID uuid() {
            return UUID.nameUUIDFromBytes(("fish/effect|" + id).getBytes(StandardCharsets.UTF_8));
        }
        public AttributeModifier create(int amplifier) {
            double value = curve == null ? amount * (amplifier + 1) : curve.applyAsDouble(amplifier);
            return new AttributeModifier(uuid(), id.toString(), value, operation.ordinal());
        }
    }
}
