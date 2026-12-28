package org.moddedmite.fishloader.builtin.highway.game.events;

import net.minecraft.EntityPlayer;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Server-side setter hooks. Hunger is a delta, other values are targets before MITE limits. */
public abstract class MetabolismEvent extends PlayerEvent implements ICancellableEvent {
    private MetabolismEvent(EntityPlayer player) { super(player); }

    public static final class Hunger extends MetabolismEvent {
        private float amount;
        public Hunger(EntityPlayer player, float amount) { super(player); this.amount = amount; }
        public float getAmount() { return amount; }
        public void setAmount(float amount) {
            if (!Float.isFinite(amount)) throw new IllegalArgumentException("Non-finite hunger");
            this.amount = amount;
        }
    }

    public static final class Change extends MetabolismEvent {
        public enum Stat { SATIATION, NUTRITION, INSULIN_RESISTANCE }
        private final Stat stat;
        private final int previous;
        private int value;
        public Change(EntityPlayer player, Stat stat, int previous, int value) {
            super(player);
            this.stat = stat;
            this.previous = previous;
            this.value = value;
        }
        public Stat getStat() { return stat; }
        public int getPrevious() { return previous; }
        public int getValue() { return value; }
        public void setValue(int value) { this.value = value; }
    }
}
