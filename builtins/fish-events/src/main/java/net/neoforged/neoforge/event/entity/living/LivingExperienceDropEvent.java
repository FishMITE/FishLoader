package net.neoforged.neoforge.event.entity.living;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class LivingExperienceDropEvent extends Event implements ICancellableEvent {
    private final EntityLivingBase entity;
    private final EntityPlayer attackingPlayer;
    private final int originalExperience;
    private int droppedExperience;

    public LivingExperienceDropEvent(EntityLivingBase entity, EntityPlayer attackingPlayer, int originalExperience, int droppedExperience) {
        this.entity = entity;
        this.attackingPlayer = attackingPlayer;
        this.originalExperience = originalExperience;
        this.droppedExperience = droppedExperience;
    }
    public EntityLivingBase getEntity() { return entity; }
    public EntityPlayer getAttackingPlayer() { return attackingPlayer; }
    public int getOriginalExperience() { return originalExperience; }
    public int getDroppedExperience() { return droppedExperience; }
    public void setDroppedExperience(int value) { droppedExperience = value; }

}
