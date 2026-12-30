package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.minecraft.world.InteractionHand;
import net.neoforged.bus.api.ICancellableEvent;

/** Server-side, before consuming the live stack. Cancellation lets lethal damage proceed. */
public final class LivingUseTotemEvent extends LivingEvent implements ICancellableEvent {
    private final DamageSource source;
    private final ItemStack totem;
    private final InteractionHand hand;

    public LivingUseTotemEvent(EntityLivingBase entity, DamageSource source, ItemStack totem, InteractionHand hand) {
        super(entity);
        this.source = source;
        this.totem = totem;
        this.hand = hand;
    }

    public DamageSource getSource() { return source; }
    public ItemStack getTotem() { return totem; }
    public InteractionHand getHandHolding() { return hand; }
}
