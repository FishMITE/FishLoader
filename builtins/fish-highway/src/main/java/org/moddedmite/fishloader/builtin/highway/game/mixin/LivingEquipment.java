package org.moddedmite.fishloader.builtin.highway.game.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.item.EnchantmentHooks;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
import java.util.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.moddedmite.fishloader.builtin.highway.game.entity.LivingAttributes;
import static net.neoforged.neoforge.common.NeoForge.EVENT_BUS;

@Mixin(EntityLivingBase.class)
abstract class LivingEquipment implements EnchantmentHooks.Equipped {
    @Override
    public void highway$clearLocationEffects() {
        if (fish$locations != null) fish$locations.clear();
        fish$locations = null;
    }

    @Unique private int fish$enchantedSlots;
    @Unique private EnchantmentHooks.Locations fish$locations;
    @Unique private List<LivingEquipmentChangeEvent> fish$changes;
    @Unique private Map<EquipmentSlot, Map<AttributeInstance, List<AttributeModifier>>> fish$installed;

    @Inject(method="<init>", at=@At(value="INVOKE", target="Lnet/minecraft/EntityLivingBase;getMaxHealth()F"))
    private void fish$init(CallbackInfo ci) { LivingAttributes.apply((EntityLivingBase)(Object)this, true); }

    @Inject(method="reapplyEntityAttributes", at=@At("RETURN"))
    private void fish$restore(CallbackInfo ci) { LivingAttributes.apply((EntityLivingBase)(Object)this, false); }

    @WrapOperation(method="onUpdate",
            at=@At(value="INVOKE", target="Lnet/minecraft/ItemStack;areItemStacksEqual(Lnet/minecraft/ItemStack;Lnet/minecraft/ItemStack;)Z"))
    private boolean fish$change(ItemStack next, ItemStack old,
            Operation<Boolean> original,
            @Local(index=1) int index) {
        boolean same = original.call(next, old);
        var self = (EntityLivingBase)(Object)this;
        if (!same && !self.worldObj.isRemote) {
            // Reuse the native equipment comparison so unequipped mobs need no extra scans.
            if (next != null && !net.minecraft.world.item.enchantment.EnchantmentHelper
                    .getDataEnchantments(next, false).levels().isEmpty()) fish$enchantedSlots |= 1 << index;
            else fish$enchantedSlots &= ~(1 << index);
            if (fish$changes == null) fish$changes = new ArrayList<>();
            fish$changes.add(new LivingEquipmentChangeEvent(self, EquipmentSlot.values()[index], old, next));
        }
        return same;
    }

    @Inject(method="onUpdate", at=@At(value="INVOKE", target="Lnet/minecraft/EntityLivingBase;onLivingUpdate()V"))
    private void fish$flush(CallbackInfo ci) {
        var owner = (EntityLivingBase)(Object)this;
        if (!owner.worldObj.isRemote && fish$enchantedSlots != 0 && EnchantmentHooks.hasDefinitions()) {
            if (fish$locations == null) fish$locations = new EnchantmentHooks.Locations();
            fish$locations.update(owner);
        } else if (fish$locations != null) highway$clearLocationEffects();
        var changes = fish$changes;
        if (changes == null) return;
        fish$changes = null;
        for (var change : changes) fish$equip(change.getEntity(), change.getSlot(), change.getTo());
        changes.forEach(EVENT_BUS::post);
    }

    @Unique private void fish$equip(EntityLivingBase self, EquipmentSlot slot, ItemStack stack) {
        var prior = fish$installed == null ? null : fish$installed.remove(slot);
        if (prior != null) prior.forEach((instance, list) -> {
            for (var mod : list) if (instance.getModifier(mod.getID()) == mod) instance.removeModifier(mod);
        });
        if (stack == null) return;
        for (var entry : ((IItemStackExtension)(Object)stack).getEquipmentModifiers().modifiers()) {
            if (entry.slot() != slot) continue;
            var instance = self.getEntityAttribute(entry.attribute().value());
            if (instance == null) continue;
            var mod = entry.create();
            if (instance.getModifier(mod.getID()) != null) continue;
            instance.applyModifier(mod);
            if (fish$installed == null) fish$installed = new EnumMap<>(EquipmentSlot.class);
            fish$installed.computeIfAbsent(slot, k -> new IdentityHashMap<>())
                    .computeIfAbsent(instance, k -> new ArrayList<>()).add(mod);
        }
    }
}
