package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import net.minecraft.core.component.predicates.PredicateCodecs;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.world.item.alchemy.Potion;

public record PotionContents(Optional<Holder<Potion>> potion, Optional<Integer> customColor, List<StatusEffect> customEffects, Optional<String> customName) {
    public static final Codec<PotionContents> FULL_CODEC = PredicateCodecs.record(i -> i.group(
            Potion.CODEC.optionalFieldOf("potion").forGetter(PotionContents::potion),
            Codec.INT.optionalFieldOf("custom_color").forGetter(PotionContents::customColor),
            StatusEffect.CODEC.listOf(0, 256).optionalFieldOf("custom_effects", List.of()).forGetter(PotionContents::customEffects),
            Codec.STRING.optionalFieldOf("custom_name").forGetter(PotionContents::customName)
    ).apply(i, PotionContents::new));

    public static final Codec<PotionContents> CODEC = Codec.withAlternative(FULL_CODEC, Potion.CODEC,
            p -> new PotionContents(Optional.of(p), Optional.empty(), List.of(), Optional.empty()));

    public PotionContents {
        customEffects = List.copyOf(customEffects);
        if (customEffects.size() > 256) throw new IllegalArgumentException("Invalid potion contents");
    }

    /** R196 brewing formulas use metadata. Custom effect IDs use registry names. */
    public List<net.minecraft.PotionEffect> effects() {
        var result = new ArrayList<net.minecraft.PotionEffect>();
        if (potion.isPresent()) {
            var base = net.minecraft.PotionHelper.getPotionEffects(potion.get().value().formula(), false);
            if (base != null) for (Object value : base) result.add(new net.minecraft.PotionEffect((net.minecraft.PotionEffect)value));
        }
        for (var effect : customEffects) result.add(effect.create());
        return result;
    }

    public static PotionContents base(int subtype) {
        return new PotionContents(Optional.of(Potion.fromNative(subtype)), Optional.empty(), List.of(), Optional.empty());
    }

    public boolean isBase(int subtype) {
        return subtype >= 0 && potion.filter(Potion.fromNative(subtype)::equals).isPresent()
                && customColor.isEmpty() && customEffects.isEmpty() && customName.isEmpty();
    }

    /** R196 stores the delivery mode on the bottle. A formula override must not turn a drink into a projectile. */
    public int brewingValue(int subtype) {
        int formula = potion.map(h -> h.value().formula()).orElse(0);
        return (subtype & 0x4000) == 0 ? formula : (formula & 0x1fff) | 0x4000;
    }

    public int color() {
        return customColor.orElseGet(() -> net.minecraft.PotionHelper.calcPotionLiquidColor(effects()));
    }

    public boolean hasInstantEffect() {
        for (var effect : effects()) if (net.minecraft.Potion.potionTypes[effect.getPotionID()].isInstant()) return true;
        return false;
    }
}
