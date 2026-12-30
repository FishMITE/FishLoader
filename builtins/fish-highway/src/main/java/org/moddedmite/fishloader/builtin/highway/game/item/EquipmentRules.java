package org.moddedmite.fishloader.builtin.highway.game.item;

import net.minecraft.*;
import net.minecraft.world.item.equipment.Equippable;
import net.neoforged.neoforge.common.extensions.IItemStackExtension;
import static net.minecraft.core.component.DataComponents.*;

public final class EquipmentRules {
    private EquipmentRules() {}

    public interface ActiveUse {
        void highway$interrupt(ItemStack stack);
    }

    public static void interrupt(EntityPlayer player, ItemStack stack) {
        if (player.getItemInUse() == stack) ((ActiveUse)player).highway$interrupt(stack);
    }

    public record Click(EntityPlayer player, RaycastCollision hit) {}
    public static final ScopedValue<Click> CLICK = ScopedValue.newInstance();

    public static boolean mayUseOn(EntityPlayer player, ItemStack stack, RaycastCollision hit) {
        if (player.capabilities.allowEdit) return true;
        var rule = stack == null ? null : stack.get(CAN_PLACE_ON);
        return rule != null && rule.test(player.worldObj, hit.block_hit_x, hit.block_hit_y, hit.block_hit_z);
    }

    public static boolean mayPlace(EntityPlayer player, ItemStack stack, int x, int y, int z) {
        var click = CLICK.isBound() ? CLICK.get() : null;
        if (click != null && click.player == player) {
            var hit = click.hit;
            if (hit.neighbor_block_x == x && hit.neighbor_block_y == y && hit.neighbor_block_z == z)
                return stack == player.getHeldItemStack() && mayUseOn(player, stack, hit);
        }
        var rule = stack == null ? null : stack.get(CAN_PLACE_ON);
        return rule != null && rule.test(player.worldObj,x,y,z);
    }

    private static boolean allowed(EntityLivingBase target, ItemStack stack, Equippable equipment) {
        return equipment.slot().index() > 0
                && ((IItemStackExtension)(Object)stack).canEquip(equipment.slot(), target);
    }
    private static void put(EntityLivingBase target, ItemStack held, Equippable equipment) {
        var copy = held.copy();
        copy.stackSize = 1;
        int index = target instanceof EntityPlayer ? equipment.slot().getIndex() : equipment.slot().index();
        target.setCurrentItemOrArmor(index, copy);
        if (target instanceof EntityLiving mob) mob.setEquipmentDropChance(index, 2f);
        if (!equipment.equipSound().isEmpty()) target.worldObj.playSoundAtEntity(target, equipment.equipSound(), 1, 1);
    }

    public static boolean equip(EntityPlayer player, EntityLivingBase target, ItemStack held) {
        var equipment = held.get(EQUIPPABLE);
        if (held != player.getHeldItemStack() || !target.isEntityAlive() || equipment == null || player == target && !equipment.swappable() || !allowed(target, held, equipment)) return false;
        if (player != target && (!equipment.equipOnInteract() || !(target instanceof EntityLiving))) return false;
        var old = target.getCurrentItemOrArmor(equipment.slot().index());
        if (old != null && (!equipment.swappable() || player != target || ItemStack.areItemStacksEqual(old, held.copy().setStackSize(1)))) return false;
        if (player.worldObj.isRemote) return true;
        put(target, held, equipment);
        ItemUse.equipped(player, held);
        if (!player.inCreativeMode() && --held.stackSize <= 0) player.setHeldItemStack(old);
        else if (old != null) player.inventory.addItemStackToInventoryOrDropIt(old);
        player.suppressNextStatIncrement();
        return true;
    }

    public static final BehaviorDefaultDispenseItem DISPENSE = new BehaviorDefaultDispenseItem() {
        @Override protected ItemStack dispenseStack(IBlockSource source, ItemStack stack) {
            var equipment = stack.get(EQUIPPABLE);
            if (equipment != null && equipment.dispensable()) {
                var dir = BlockDispenser.getFacing(source.getBlockMetadata());
                int x = source.getXInt()+dir.getFrontOffsetX(), y = source.getYInt()+dir.getFrontOffsetY(),
                        z = source.getZInt()+dir.getFrontOffsetZ();
                var box = AxisAlignedBB.getAABBPool().getAABB(x,y,z,x+1,y+1,z+1);
                for (Object value : source.getWorld().getEntitiesWithinAABB(EntityLivingBase.class, box)) {
                    if (!(value instanceof EntityLivingBase target) || !target.isEntityAlive()
                            || target instanceof EntityLiving mob && !mob.canPickUpLoot()
                            || target.getCurrentItemOrArmor(equipment.slot().index()) != null || !allowed(target,stack,equipment)) continue;
                    put(target,stack,equipment);
                    stack.stackSize--;
                    return stack;
                }
            }
            return super.dispenseStack(source, stack);
        }
    };
}
