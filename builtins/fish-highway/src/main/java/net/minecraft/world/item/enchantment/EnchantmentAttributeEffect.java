package net.minecraft.world.item.enchantment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.Attribute;
import net.minecraft.AttributeModifier;
import net.minecraft.EntityLivingBase;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.ItemAttributeModifiers.Operation;

public record EnchantmentAttributeEffect(Identifier id, Holder<Attribute> attribute, LevelBasedValue amount,
                                         Operation operation) implements EnchantmentLocationBasedEffect {
    private static final Codec<Operation> OPERATION = Codec.stringResolver(
            op -> op.name().toLowerCase(Locale.ROOT), name -> switch (name) {
                case "add_value" -> Operation.ADD_VALUE;
                case "add_multiplied_base" -> Operation.ADD_MULTIPLIED_BASE;
                case "add_multiplied_total" -> Operation.ADD_MULTIPLIED_TOTAL;
                default -> null;
            });
    public static final MapCodec<EnchantmentAttributeEffect> TYPE = RecordCodecBuilder.mapCodec(i -> i.group(
            Identifier.CODEC.fieldOf("id").forGetter(EnchantmentAttributeEffect::id),
            RegistryCodecs.holder(Registries.ATTRIBUTE).fieldOf("attribute").forGetter(EnchantmentAttributeEffect::attribute),
            LevelBasedValue.CODEC.fieldOf("amount").forGetter(EnchantmentAttributeEffect::amount),
            OPERATION.fieldOf("operation").forGetter(EnchantmentAttributeEffect::operation)
    ).apply(i, EnchantmentAttributeEffect::new));

    public MapCodec<EnchantmentAttributeEffect> codec() { return TYPE; }

    private UUID key(EnchantmentContext c) {
        String key = "fish/enchantment|" + c.enchantment() + "|" + id + "|" + c.slot();
        return UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8));
    }

    public void onChanged(EnchantmentContext c, boolean active) {
        if (active || !(c.owner() instanceof EntityLivingBase living)) return;
        var instance = living.getEntityAttribute(attribute.value());
        float value = amount.calculate(c.level());
        if (instance == null || !Float.isFinite(value)) return;
        var uuid = key(c);
        if (instance.getModifier(uuid) == null)
            instance.applyModifier(new AttributeModifier(uuid, id.toString(), value, operation.ordinal()).setSaved(false));
    }

    public void onDeactivated(EnchantmentContext c) {
        if (!(c.owner() instanceof EntityLivingBase living)) return;
        var instance = living.getEntityAttribute(attribute.value());
        if (instance == null) return;
        var modifier = instance.getModifier(key(c));
        if (modifier != null) instance.removeModifier(modifier);
    }
}
