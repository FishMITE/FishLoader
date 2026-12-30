package net.minecraft.world.item.component;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.*;
import net.minecraft.world.InteractionHand;
import net.neoforged.neoforge.event.entity.living.LivingUseTotemEvent;
import org.moddedmite.fishloader.builtin.highway.game.item.EquipmentRules;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import static net.minecraft.core.component.DataComponents.DEATH_PROTECTION;

public record DeathProtection(List<ConsumeEffect> deathEffects) {
    public static final Codec<DeathProtection> CODEC = RecordCodecBuilder.create(i -> i.group(
            ConsumeEffect.CODEC.listOf(0, 64).optionalFieldOf("death_effects", List.of()).forGetter(DeathProtection::deathEffects)
    ).apply(i, DeathProtection::new));

    public DeathProtection {
        deathEffects = List.copyOf(deathEffects);
        if (deathEffects.size() > 64) throw new IllegalArgumentException("Too many death effects");
    }

    public static DeathProtection consume(net.minecraft.EntityLivingBase target, net.minecraft.DamageSource source) {
        var held = target.getHeldItemStack();
        if (held == null || held.stackSize <= 0 || source.isAbsolute() || source.canHarmInCreative() || target.worldObj.isRemote) return null;
        var protection = held.get(DEATH_PROTECTION);
        if (protection == null) return null;
        if (EVENT_BUS.post(new LivingUseTotemEvent(target, source, held, InteractionHand.MAIN_HAND)).isCanceled()
                || target.getHeldItemStack() != held || held.stackSize <= 0 || !protection.equals(held.get(DEATH_PROTECTION)))
            return null;
        if (--held.stackSize == 0) {
            target.setHeldItemStack(null);
            if (target instanceof net.minecraft.EntityPlayer player) EquipmentRules.interrupt(player, held);
        }
        return protection;
    }
}
