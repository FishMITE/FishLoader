package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.ICancellableEvent;

/** One random R196 armor allocation. Index 0 is boots, 3 is helmet. */
public final class ArmorHurtEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final ItemStack stack;
    private final int index, original;
    private int damage;
    public ArmorHurtEvent(EntityPlayer player, DamageSource source, ItemStack stack, int index, int damage) {
        super(player);
        this.source = source;
        this.stack = stack;
        this.index = index;
        original = this.damage = damage;
    }
    public int getArmorIndex() { return index; }
    public ItemStack getArmorItemStack() { return stack; }
    public DamageSource getDamageSource() { return source; }
    public int getOriginalDamage() { return original; }
    public int getNewDamage() { return damage; }
    public void setNewDamage(int value) {
        if (value < 0) throw new IllegalArgumentException("Negative wear");
        damage = value;
    }
}
