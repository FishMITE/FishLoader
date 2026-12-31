package org.moddedmite.fishloader.builtin.highway.game.mixin.events;

import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import net.minecraft.*;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.*;
import net.neoforged.neoforge.common.extensions.ILivingEntityExtension;

import net.neoforged.neoforge.event.entity.living.*;

@Mixin(EntityLivingBase.class)
public abstract class EffectLifecycle implements ILivingEntityExtension {
    @Shadow protected EntityPlayer attackingPlayer;

    @Redirect(method = "updatePotionEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/PotionHelper;calcPotionLiquidColor(Ljava/util/Collection;)I"))
    private int highway$particleColor(Collection<PotionEffect> effects) {
        var visible = effects.stream().filter(e -> !(e instanceof MobEffectInstance m) || m.isVisible()).toList();
        return visible.isEmpty() ? 0 : PotionHelper.calcPotionLiquidColor(visible);
    }

    // R196 subtracts this constant just before applying air drag.
    @ModifyConstant(method = "moveEntityWithHeading", constant = @Constant(doubleValue = 0.08D))
    private double highway$airGravity(double gravity) {
        var mob = (EntityLivingBase)(Object)this;
        var levitation = getEffect(MobEffects.LEVITATION);
        if (levitation != null) {
            mob.fallDistance = 0;
            return (mob.motionY - 0.05D * (levitation.getAmplifier() + 1)) * 0.2D;
        }
        if (mob.motionY <= 0 && hasEffect(MobEffects.SLOW_FALLING)) {
            mob.fallDistance = 0;
            return 0.01D;
        }
        return gravity;
    }

    @Redirect(method="onDeathUpdate",at=@At(value="INVOKE",target="Lnet/minecraft/EntityLivingBase;getExperienceValue()I"))
    private int fish$experience(EntityLivingBase self) {
        int xp = EnchantmentHooks.mobExperience(attackingPlayer, self, self.getExperienceValue());
        var event = EVENT_BUS.post(new LivingExperienceDropEvent(self,attackingPlayer,xp,xp));
        return event.isCanceled() ? 0 : Math.max(0,event.getDroppedExperience());
    }

    @Shadow @Final private HashMap<Integer, MobEffectInstance> activePotionsMap;
    @Shadow protected abstract void onNewPotionEffect(PotionEffect effect);
    @Shadow protected abstract void onChangedPotionEffect(PotionEffect effect, boolean refresh);
    @Shadow protected abstract void onFinishedPotionEffect(PotionEffect effect);

    // Numeric slots alone cannot identify a mod effect after a registration order change.
    @Redirect(method = "writeEntityToNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/PotionEffect;writeCustomPotionEffectToNBT(Lnet/minecraft/NBTTagCompound;)Lnet/minecraft/NBTTagCompound;"))
    private NBTTagCompound highway$save(PotionEffect effect, NBTTagCompound unused) {
        return (NBTTagCompound)MobEffectInstance.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE,
                (MobEffectInstance)effect).getOrThrow();
    }

    @Redirect(method = "readEntityFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/PotionEffect;readCustomPotionEffectFromNBT(Lnet/minecraft/NBTTagCompound;)Lnet/minecraft/PotionEffect;"))
    private PotionEffect highway$restore(NBTTagCompound tag) {
        if (tag.hasKey("id")) return MobEffectInstance.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow();
        int id = Byte.toUnsignedInt(tag.getByte("Id"));
        if (id >= 24) throw new IllegalStateException("Cannot identify old numeric mod effect " + id + " without its original slot mapping");
        var registry = BuiltInRegistries.MOB_EFFECT;
        var type = registry.byId(id);
        if (type == null) throw new IllegalArgumentException("Missing active effect in slot " + id);
        return new MobEffectInstance(registry.wrapAsHolder(type), tag.getInteger("Duration"),
                Byte.toUnsignedInt(tag.getByte("Amplifier")), tag.getBoolean("Ambient"), true);
    }

    @Inject(method = "addPotionEffect", at = @At("HEAD"), cancellable = true)
    private void highway$add(PotionEffect effect, CallbackInfo ci) {
        addEffect(MobEffectInstance.fromNative(effect), null);
        ci.cancel();
    }

    @Override public boolean addEffect(MobEffectInstance incoming, Entity source) {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        boolean server = !living.worldObj.isRemote;
        if (server) {
            if (!EVENT_BUS.post(new MobEffectEvent.Applicable(living, incoming, source)).getApplicationResult()) return false;
            if (incoming.is(MobEffects.POISON) && !incoming.isInfiniteDuration()) {
                incoming = new MobEffectInstance(incoming);
                incoming.scaleDuration(1 - living.getResistanceToPoison());
            }
        }
        int id = incoming.getPotionID();
        MobEffectInstance current = activePotionsMap.get(id);
        if (server) EVENT_BUS.post(new MobEffectEvent.Added(living, current, incoming, source));
        boolean changed = false;
        if (current == null) {
            activePotionsMap.put(id, incoming);
            onNewPotionEffect(incoming);
            if (server) incoming.onEffectAdded(living);
            changed = true;
        } else if (current.update(incoming)) {
            onChangedPotionEffect(current, true);
            changed = true;
        }
        if (server) incoming.onEffectStarted(living);
        return changed;
    }

    @Override public void forceAddEffect(MobEffectInstance instance, Entity source) {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        if (!living.worldObj.isRemote && !EVENT_BUS.post(new MobEffectEvent.Applicable(living, instance, source)).getApplicationResult()) return;
        var previous = activePotionsMap.put(instance.getPotionID(), instance);
        if (previous == null) onNewPotionEffect(instance);
        else {
            instance.copyBlendState(previous);
            onChangedPotionEffect(instance, true);
        }
    }

    @Override public MobEffectInstance removeEffectNoUpdate(Holder<MobEffect> type) {
        return activePotionsMap.remove(BuiltInRegistries.MOB_EFFECT.getId(type.value()));
    }

    @Inject(method = "removePotionEffect", at = @At("HEAD"), cancellable = true)
    private void highway$remove(int id, CallbackInfo ci) {
        var registry = BuiltInRegistries.MOB_EFFECT;
        var type = registry.byId(id);
        if (type != null) removeEffect(registry.wrapAsHolder(type));
        ci.cancel();
    }

    @Override public boolean removeEffect(Holder<MobEffect> type) {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        if (!living.worldObj.isRemote && EVENT_BUS.post(new MobEffectEvent.Remove(living, type)).isCanceled()) return false;
        var old = removeEffectNoUpdate(type);
        if (old == null) return false;
        onFinishedPotionEffect(old);
        return true;
    }

    @Inject(method = "clearActivePotions", at = @At("HEAD"), cancellable = true)
    private void highway$clear(CallbackInfo ci) {
        removeAllEffects();
        ci.cancel();
    }

    @Override public boolean removeAllEffects() {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        if (living.worldObj.isRemote || activePotionsMap.isEmpty()) return false;
        var approved = new ArrayList<MobEffectInstance>();
        for (var effect : List.copyOf(activePotionsMap.values())) {
            if (!EVENT_BUS.post(new MobEffectEvent.Remove(living, effect)).isCanceled()) approved.add(effect);
        }
        approved.removeIf(effect -> activePotionsMap.get(effect.getPotionID()) != effect);
        for (var effect : approved) activePotionsMap.remove(effect.getPotionID());
        approved.forEach(this::onFinishedPotionEffect);
        return true;
    }

    // ServerPlayer sends its own updates. EntityTracker covers observers only.
    @Inject(method = "onNewPotionEffect", at = @At("RETURN"))
    private void highway$startTrackingEffect(PotionEffect effect, CallbackInfo ci) {
        highway$broadcast(effect, false, true);
    }

    @Inject(method = "onChangedPotionEffect", at = @At("RETURN"))
    private void highway$refreshTrackingEffect(PotionEffect effect, boolean refresh, CallbackInfo ci) {
        highway$broadcast(effect, false, false);
    }

    @Inject(method = "onFinishedPotionEffect", at = @At("RETURN"))
    private void highway$stopTrackingEffect(PotionEffect effect, CallbackInfo ci) {
        highway$broadcast(effect, true, false);
    }

    @Unique private void highway$broadcast(PotionEffect effect, boolean remove, boolean blend) {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        if (!(living.worldObj instanceof WorldServer world) || world.getEntityTracker() == null) return;
        Packet packet = remove ? new Packet42RemoveEntityEffect(living.entityId, effect)
                : new Packet41EntityEffect(living.entityId, effect);
        if (blend) ((net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket.Access)packet).highway$startBlending();
        world.getEntityTracker().sendPacketToAllPlayersTrackingEntity(living, packet);
    }

    // Replace only the mutation loop. Keep the host's watcher, invisibility and particle updates.
    @Redirect(method = "updatePotionEffects", at = @At(value = "INVOKE", target = "Ljava/util/HashMap;keySet()Ljava/util/Set;"))
    private Set<Integer> highway$tick(HashMap<Integer, MobEffectInstance> effects) {
        EntityLivingBase living = (EntityLivingBase)(Object)this;
        if (living.worldObj.isRemote) {
            effects.values().forEach(MobEffectInstance::tickClient);
        } else if (!effects.isEmpty()) {
            for (var effect : List.copyOf(effects.values())) {
                int id = effect.getPotionID();
                if (effects.get(id) != effect) continue;
                boolean active = effect.tickServer((WorldServer)living.worldObj, living, () -> onChangedPotionEffect(effect, true));
                if (effects.get(id) != effect) continue;
                if (!active) {
                    if (EVENT_BUS.post(new MobEffectEvent.Expired(living, effect)).isCanceled()) continue;
                    if (effects.get(id) == effect) {
                        effects.remove(id);
                        onFinishedPotionEffect(effect);
                    }
                } else if (effect.getDuration() % 600 == 0) {
                    onChangedPotionEffect(effect, false);
                }
            }
        }
        return Collections.emptySet();
    }
}
