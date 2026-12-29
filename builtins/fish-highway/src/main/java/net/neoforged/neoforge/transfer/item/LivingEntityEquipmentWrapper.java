package net.neoforged.neoforge.transfer.item;

import com.google.common.collect.MapMaker;
import java.util.concurrent.ConcurrentMap;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityPlayer;
import net.minecraft.ItemStack;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import net.neoforged.neoforge.transfer.CombinedResourceHandler;
import net.neoforged.neoforge.transfer.ResourceHandler;

/** All equipment views of a living entity use the same transactional slots. */
public final class LivingEntityEquipmentWrapper {
    // R196 reuses numeric entity IDs. Weak keys compare by identity, weak values avoid retaining the entity.
    private static final ConcurrentMap<EntityLivingBase, LivingEntityEquipmentWrapper> CACHE =
            new MapMaker().weakKeys().weakValues().makeMap();

    public static ResourceHandler<ItemResource> of(EntityLivingBase entity, EquipmentSlot.Type type) {
        if (entity instanceof EntityPlayer player) {
            var inventory = PlayerInventoryWrapper.of(player);
            return switch (type) {
                case HAND -> inventory.getHandSlots();
                case HUMANOID_ARMOR -> inventory.getArmorSlots();
            };
        }
        var view = view(entity);
        return switch (type) {
            case HAND -> view.slots[EquipmentSlot.MAINHAND.index()];
            case HUMANOID_ARMOR -> view.armor;
        };
    }

    public static ResourceHandler<ItemResource> of(EntityLivingBase entity, EquipmentSlot slot) {
        if (entity instanceof EntityPlayer player) {
            var inventory = PlayerInventoryWrapper.of(player);
            return slot == EquipmentSlot.MAINHAND ? inventory.getMainHandSlot() : inventory.getArmorSlot(slot);
        }
        return view(entity).slots[slot.index()];
    }

    private static LivingEntityEquipmentWrapper view(EntityLivingBase entity) {
        return CACHE.computeIfAbsent(entity, LivingEntityEquipmentWrapper::new);
    }

    private final EntityLivingBase entity;
    private final Slot[] slots = new Slot[EquipmentSlot.values().length];
    private final ResourceHandler<ItemResource> armor;

    private LivingEntityEquipmentWrapper(EntityLivingBase entity) {
        this.entity = entity;
        var equipment = new Slot[slots.length - 1];
        for (var slot : EquipmentSlot.values()) {
            var handler = slots[slot.index()] = new Slot(slot);
            if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) equipment[slot.getIndex()] = handler;
        }
        armor = new CombinedResourceHandler<>(equipment);
    }

    private final class Slot extends ItemStackResourceHandler {
        private final EquipmentSlot slot;
        Slot(EquipmentSlot slot) { this.slot = slot; }
        protected ItemStack getStack() { return entity.getCurrentItemOrArmor(slot.index()); }
        protected void setStack(ItemStack stack) { entity.setCurrentItemOrArmor(slot.index(), stack); }
        protected boolean isValid(ItemResource resource) {
            return ((IItemStackExtension)(Object)resource.toStack()).canEquip(slot, entity);
        }
        protected int getCapacity(ItemResource resource) {
            return slot == EquipmentSlot.MAINHAND ? super.getCapacity(resource) : 1;
        }
    }
}
