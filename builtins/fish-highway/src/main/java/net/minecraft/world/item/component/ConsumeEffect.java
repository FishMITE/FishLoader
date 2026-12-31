package net.minecraft.world.item.component;

import net.minecraft.world.effect.MobEffectInstance;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.resources.Identifier;
import net.minecraft.EntityLivingBase;
import static net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT;

public record ConsumeEffect(Kind type, List<MobEffectInstance> effects, List<Identifier> remove, float probability, String sound, int diameter) {
    public static final Codec<ConsumeEffect> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.xmap(s -> Kind.valueOf(s.toUpperCase(Locale.ROOT)), k -> k.name().toLowerCase(Locale.ROOT)).fieldOf("type").forGetter(ConsumeEffect::type),
            MobEffectInstance.CODEC.listOf(0, 64).optionalFieldOf("effects", List.of()).forGetter(ConsumeEffect::effects),
            Identifier.CODEC.listOf(0, 64).optionalFieldOf("remove", List.of()).forGetter(ConsumeEffect::remove),
            Codec.floatRange(0, 1).optionalFieldOf("probability", 1f).forGetter(ConsumeEffect::probability),
            Codec.string(0, 256).optionalFieldOf("sound", "").forGetter(ConsumeEffect::sound),
            Codec.intRange(1, 256).optionalFieldOf("diameter", 16).forGetter(ConsumeEffect::diameter)
    ).apply(i, ConsumeEffect::new));

    public enum Kind { APPLY_EFFECTS, REMOVE_EFFECTS, CLEAR_ALL_EFFECTS, PLAY_SOUND, TELEPORT_RANDOMLY }
    public ConsumeEffect {
        Objects.requireNonNull(type);
        effects = List.copyOf(effects);
        remove = List.copyOf(remove);
        if (!Float.isFinite(probability) || probability < 0 || probability > 1 || diameter < 1 || diameter > 256
                || effects.size() > 64 || remove.size() > 64 || sound.length() > 256
                || type == Kind.PLAY_SOUND && sound.isBlank()
                || type == Kind.APPLY_EFFECTS && effects.isEmpty() || type == Kind.REMOVE_EFFECTS && remove.isEmpty())
            throw new IllegalArgumentException("Invalid consume effect");
    }

    public void apply(EntityLivingBase user) {
        var world = user.worldObj;
        if (world.isRemote || probability < 1 && world.rand.nextFloat() >= probability) return;
        switch (type) {
            case APPLY_EFFECTS -> effects.forEach(effect -> user.addPotionEffect(new MobEffectInstance(effect)));
            case REMOVE_EFFECTS -> remove.forEach(id -> ((net.neoforged.neoforge.common.extensions.ILivingEntityExtension)user)
                    .removeEffect(MOB_EFFECT.get(id).orElseThrow()));
            case CLEAR_ALL_EFFECTS -> user.clearActivePotions();
            case PLAY_SOUND -> world.playSoundAtEntity(user, sound, 1, 1);
            case TELEPORT_RANDOMLY -> {
                for (int i = 0; i < 16; i++) {
                    double x = user.posX + (world.rand.nextDouble() - .5) * diameter;
                    double z = user.posZ + (world.rand.nextDouble() - .5) * diameter;
                    int bx = (int)Math.floor(x), bz = (int)Math.floor(z);
                    int y = Math.clamp((int)user.posY + world.rand.nextInt(diameter) - diameter / 2, 1, 254);
                    if (!world.blockExists(bx, y, bz)) continue;
                    while (y > 0 && !world.getBlockMaterial(bx, y - 1, bz).isSolid()) y--;
                    if (y == 0) continue;
                    var bounds = user.boundingBox.getOffsetBoundingBox(x - user.posX, y - user.boundingBox.minY, z - user.posZ);
                    if (world.getCollidingBoundingBoxes(user, bounds).isEmpty() && !world.isAnyLiquid(bounds)) {
                        user.setPositionAndUpdate(x, y, z);
                        break;
                    }
                }
            }
        }
    }

    public void validate() {
        for (var id : remove) MOB_EFFECT.getValueOrThrow(id);
    }
}
