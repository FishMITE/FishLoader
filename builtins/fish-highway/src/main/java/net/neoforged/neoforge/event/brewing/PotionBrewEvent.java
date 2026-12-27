package net.neoforged.neoforge.event.brewing;

import net.minecraft.*;
import net.neoforged.bus.api.*;

public abstract class PotionBrewEvent extends Event {
    private final TileEntityBrewingStand stand;
    private final ItemStack[] inputs;
    private final ItemStack[] outputs;
    public PotionBrewEvent(TileEntityBrewingStand stand, ItemStack[] inputs, ItemStack[] outputs) {
        this.stand = stand;
        this.inputs = inputs;
        this.outputs = outputs;
    }
    public TileEntityBrewingStand getStand() { return stand; }
    public ItemStack[] getInputs() { return inputs; }
    public ItemStack[] getOutputs() { return outputs; }
    public static final class Pre extends PotionBrewEvent implements ICancellableEvent {
        public Pre(TileEntityBrewingStand stand, ItemStack[] inputs, ItemStack[] outputs) {
            super(stand, inputs, outputs);
        }
    }
    public static final class Post extends PotionBrewEvent {
        public Post(TileEntityBrewingStand stand, ItemStack[] inputs, ItemStack[] outputs) {
            super(stand, inputs, outputs);
        }
    }
}
