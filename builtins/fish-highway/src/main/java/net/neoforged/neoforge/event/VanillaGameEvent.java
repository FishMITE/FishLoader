package net.neoforged.neoforge.event;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public final class VanillaGameEvent extends Event implements ICancellableEvent {
    private final World level;
    private final net.minecraft.world.level.gameevent.GameEvent gameEvent;
    private final net.minecraft.core.BlockPos pos;
    private final Entity sourceEntity;
    private final net.minecraft.world.level.block.state.BlockState state;
    private int radius;
    public VanillaGameEvent(World level, net.minecraft.world.level.gameevent.GameEvent gameEvent, net.minecraft.core.BlockPos pos, Entity sourceEntity, net.minecraft.world.level.block.state.BlockState state, int radius) {
        this.level = level;
        this.gameEvent = gameEvent;
        this.pos = pos;
        this.sourceEntity = sourceEntity;
        this.state = state;
        this.radius = radius;
    }
    public World getLevel() { return level; }
    public net.minecraft.world.level.gameevent.GameEvent getGameEvent() { return gameEvent; }
    public net.minecraft.core.BlockPos getPos() { return pos; }
    public Entity getSourceEntity() { return sourceEntity; }
    public net.minecraft.world.level.block.state.BlockState getState() { return state; }
    public int getRadius() { return radius; }
    public void setRadius(int value) { radius = value; }
}
