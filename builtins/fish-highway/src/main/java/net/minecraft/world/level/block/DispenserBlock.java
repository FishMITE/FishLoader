package net.minecraft.world.level.block;

import java.util.Objects;
import net.minecraft.Block;
import net.minecraft.BlockDispenser;
import net.minecraft.IBehaviorDispenseItem;
import net.minecraft.Item;
import org.moddedmite.fishloader.builtin.highway.game.Highway;

/** Registration helpers for {@link BlockDispenser#dispenseBehaviorRegistry}. */
public final class DispenserBlock {
    private DispenserBlock() {}

    public static void registerBehavior(Item item, IBehaviorDispenseItem behavior) {
        Objects.requireNonNull(item, "item");
        Objects.requireNonNull(behavior, "behavior");
        BlockDispenser.dispenseBehaviorRegistry.putObject(item, behavior);
    }

    public static void registerBehavior(Block block, IBehaviorDispenseItem behavior) {
        Objects.requireNonNull(block, "block");
        Item item = Highway.getBlockItem(block)
                .orElseThrow(() -> new IllegalArgumentException("Block has no registered item form: " + block));
        registerBehavior(item, behavior);
    }

    public static IBehaviorDispenseItem getBehavior(Item item) {
        Objects.requireNonNull(item, "item");
        return (IBehaviorDispenseItem) BlockDispenser.dispenseBehaviorRegistry.getObject(item);
    }
}
