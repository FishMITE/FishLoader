package net.neoforged.neoforge.event.entity.player;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class PlayerXpEvent extends PlayerEvent {
    protected PlayerXpEvent(EntityPlayer player) { super(player); }

    public static final class PickupXp extends PlayerXpEvent implements ICancellableEvent {
        private final EntityXPOrb orb;
        public PickupXp(EntityPlayer player, EntityXPOrb orb) {
            super(player);
            this.orb = orb;
        }
        public EntityXPOrb getOrb() { return orb; }
    }

    public static final class XpChange extends PlayerXpEvent implements ICancellableEvent {
        private int amount;
        public XpChange(EntityPlayer player, int amount) {
            super(player);
            this.amount = amount;
        }
        public int getAmount() { return amount; }
        public void setAmount(int amount) { this.amount = amount; }
    }

    public static final class LevelChange extends PlayerXpEvent implements ICancellableEvent {
        private int levels;
        public LevelChange(EntityPlayer player, int levels) {
            super(player);
            this.levels = levels;
        }
        public int getLevels() { return levels; }
        public void setLevels(int levels) { this.levels = levels; }
    }
}
