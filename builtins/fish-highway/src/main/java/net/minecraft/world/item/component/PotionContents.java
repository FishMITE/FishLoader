package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;

public record PotionContents(Optional<Integer> potion, Optional<Integer> customColor, List<StatusEffect> customEffects) {
    public static final Codec<PotionContents> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 32767).optionalFieldOf("potion").forGetter(PotionContents::potion),
            Codec.intRange(0, 16777215).optionalFieldOf("custom_color").forGetter(PotionContents::customColor),
            StatusEffect.CODEC.listOf(0, 256).optionalFieldOf("custom_effects", List.of()).forGetter(PotionContents::customEffects)
    ).apply(i, PotionContents::new));

    public PotionContents {
        customEffects = List.copyOf(customEffects);
        if (customEffects.size() > 256 || potion.filter(v -> v < 0 || v > 32767).isPresent()
                || customColor.filter(v -> v < 0 || v > 0xffffff).isPresent()) throw new IllegalArgumentException("Invalid potion contents");
    }

    /** R196 brewing formulas use metadata. Custom effect IDs use registry names. */
    public List<net.minecraft.PotionEffect> effects() {
        var result = new ArrayList<net.minecraft.PotionEffect>();
        if (potion.isPresent()) {
            var base = net.minecraft.PotionHelper.getPotionEffects(potion.get(), false);
            if (base != null) for (Object value : base) result.add(new net.minecraft.PotionEffect((net.minecraft.PotionEffect)value));
        }
        for (var effect : customEffects) result.add(effect.create());
        return result;
    }

    public static PotionContents base(int subtype) {
        return new PotionContents(Optional.of(subtype), Optional.empty(), List.of());
    }

    public boolean isBase(int subtype) {
        return potion.orElse(-1) == subtype && customColor.isEmpty() && customEffects.isEmpty();
    }

    /** R196 stores the delivery mode on the bottle. A formula override must not turn a drink into a projectile. */
    public int brewingValue(int subtype) {
        return (potion.orElse(0) & ~0x4000) | (subtype & 0x4000);
    }

    public int color() {
        return customColor.orElseGet(() -> net.minecraft.PotionHelper.calcPotionLiquidColor(effects()));
    }

    public boolean hasInstantEffect() {
        for (var effect : effects()) if (net.minecraft.Potion.potionTypes[effect.getPotionID()].isInstant()) return true;
        return false;
    }
}
