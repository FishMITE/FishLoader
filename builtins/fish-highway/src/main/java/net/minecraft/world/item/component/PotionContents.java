package net.minecraft.world.item.component;

import com.google.common.collect.Iterables;
import com.google.common.collect.Lists;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.alchemy.Potion;
import org.moddedmite.fishloader.builtin.highway.game.item.NativePotions;

public record PotionContents(Optional<Holder<Potion>> potion, Optional<Integer> customColor, List<MobEffectInstance> customEffects, Optional<String> customName)
{
    public PotionContents {
        customEffects = List.copyOf(customEffects);
    }

    public static final PotionContents EMPTY = new PotionContents(Optional.empty(), Optional.empty(), List.of(), Optional.empty());
    public static final int BASE_POTION_COLOR = -13083194;
    private static final Codec<PotionContents> FULL_CODEC = RecordCodecBuilder.create(
        i -> i.group(
                Potion.CODEC.optionalFieldOf("potion").forGetter(PotionContents::potion),
                Codec.INT.optionalFieldOf("custom_color").forGetter(PotionContents::customColor),
                MobEffectInstance.CODEC.listOf().optionalFieldOf("custom_effects", List.of()).forGetter(PotionContents::customEffects),
                Codec.STRING.optionalFieldOf("custom_name").forGetter(PotionContents::customName)
            )
            .apply(i, PotionContents::new)
    );
    public static final Codec<PotionContents> CODEC = Codec.withAlternative(FULL_CODEC, Potion.CODEC, PotionContents::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, PotionContents> STREAM_CODEC = StreamCodec.composite(
        Potion.STREAM_CODEC.apply(ByteBufCodecs::optional),
        PotionContents::potion,
        ByteBufCodecs.INT.apply(ByteBufCodecs::optional),
        PotionContents::customColor,
        MobEffectInstance.STREAM_CODEC.apply(ByteBufCodecs.list()),
        PotionContents::customEffects,
        ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional),
        PotionContents::customName,
        PotionContents::new
    );

    public PotionContents(Holder<Potion> potion) {
        this(Optional.of(potion), Optional.empty(), List.of(), Optional.empty());
    }

    public static ItemStack createItemStack(Item item, Holder<Potion> potion) {
        ItemStack itemStack = new ItemStack(item);
        itemStack.set(DataComponents.POTION_CONTENTS, new PotionContents(potion));
        return itemStack;
    }

    public boolean is(Holder<Potion> potion) {
        return this.isPotionWithoutCustomEffects() && this.potion.get().is(potion);
    }

    public boolean is(TagKey<Potion> potion) {
        return this.isPotionWithoutCustomEffects() && this.potion.get().is(potion);
    }

    public boolean isPotionWithoutCustomEffects() {
        return this.potion.isPresent() && this.customEffects.isEmpty();
    }

    public Iterable<MobEffectInstance> getAllEffects() {
        if (this.potion.isEmpty()) {
            return this.customEffects;
        } else {
            return this.customEffects.isEmpty()
                ? this.potion.get().value().getEffects()
                : Iterables.concat(this.potion.get().value().getEffects(), this.customEffects);
        }
    }

    public void forEachEffect(Consumer<MobEffectInstance> consumer, float durationScale) {
        if (this.potion.isPresent()) {
            for (MobEffectInstance effect : this.potion.get().value().getEffects()) {
                consumer.accept(effect.withScaledDuration(durationScale));
            }
        }

        for (MobEffectInstance effect : this.customEffects) {
            consumer.accept(effect.withScaledDuration(durationScale));
        }
    }

    public PotionContents withPotion(Holder<Potion> potion) {
        return new PotionContents(Optional.of(potion), this.customColor, this.customEffects, this.customName);
    }

    public PotionContents withEffectAdded(MobEffectInstance effect) {
        return new PotionContents(this.potion, this.customColor, java.util.stream.Stream.concat(customEffects.stream(), java.util.stream.Stream.of(effect)).toList(), this.customName);
    }

    public int getColor() {
        return this.getColorOr(-13083194);
    }

    public int getColorOr(int defaultColor) {
        return this.customColor.isPresent() ? this.customColor.get() : getColorOptional(this.getAllEffects()).orElse(defaultColor);
    }

    public Component getName(String prefix) {
        String suffix = this.customName.or(() -> this.potion.map(p -> p.value().name())).orElse("empty");
        return Component.translatable(prefix + suffix);
    }

    public static OptionalInt getColorOptional(Iterable<MobEffectInstance> effects) {
        int red = 0;
        int green = 0;
        int blue = 0;
        int totalWeight = 0;

        for (MobEffectInstance effect : effects) {
            if (effect.isVisible()) {
                int color = effect.getEffect().value().getColor();
                int amplifier = effect.getAmplifier() + 1;
                red += amplifier * ((color >>> 16) & 255);
                green += amplifier * ((color >>> 8) & 255);
                blue += amplifier * (color & 255);
                totalWeight += amplifier;
            }
        }

        return totalWeight == 0 ? OptionalInt.empty() : OptionalInt.of(0xff000000 | red / totalWeight << 16 | green / totalWeight << 8 | blue / totalWeight);
    }

    public boolean hasEffects() {
        return !this.customEffects.isEmpty() ? true : this.potion.isPresent() && !this.potion.get().value().getEffects().isEmpty();
    }

    public List<MobEffectInstance> customEffects() {
        return Lists.transform(this.customEffects, MobEffectInstance::new);
    }

    public void applyToLivingEntity(net.minecraft.EntityLivingBase target, float durationScale) {
        forEachEffect(effect -> applyToLivingEntity(target, effect), durationScale);
    }

    public static void applyToLivingEntity(net.minecraft.EntityLivingBase target, net.minecraft.PotionEffect effect) {
        if (!(target.worldObj instanceof net.minecraft.WorldServer level)) return;
        var instance = net.minecraft.world.effect.MobEffectInstance.fromNative(effect);
        var type = instance.getEffect().value();
        if (type.isInstantaneous()) {
            var player = target instanceof net.minecraft.EntityPlayer user ? user : null;
            type.applyInstantaneousEffect(level, player, player, target, instance.getAmplifier(), 1.0);
        } else target.addPotionEffect(instance);
    }

    public static PotionContents base(int subtype) {
        return new PotionContents(NativePotions.fromNative(subtype), Optional.empty(), List.of(), Optional.empty());
    }

    public boolean isBase(int subtype) {
        return subtype >= 0 && potion.equals(NativePotions.fromNative(subtype))
                && customColor.isEmpty() && customEffects.isEmpty() && customName.isEmpty();
    }

    /** R196 stores the delivery mode on the bottle. A formula override must not turn a drink into a projectile. */
    public int brewingValue(int subtype) {
        int formula = potion.flatMap(NativePotions::formula).orElse(potion.isPresent() ? -1 : subtype);
        if (formula < 0) return -1;
        return (subtype & 0x4000) == 0 ? formula : (formula & 0x1fff) | 0x4000;
    }

    public boolean hasInstantEffect() {
        return potion.map(h -> h.value().hasInstantEffects()).orElse(false)
                || customEffects.stream().anyMatch(e -> e.getEffect().value().isInstantaneous());
    }
}
