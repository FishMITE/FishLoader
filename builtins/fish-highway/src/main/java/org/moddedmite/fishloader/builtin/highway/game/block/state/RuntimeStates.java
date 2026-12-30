package org.moddedmite.fishloader.builtin.highway.game.block.state;

import net.minecraft.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

import java.util.Arrays;
import java.util.TreeMap;

import static net.minecraft.core.registries.BuiltInRegistries.BLOCK;

/** Frozen ranges, independent of local block slots. Never persist these numbers. */
public final class RuntimeStates {
    private static volatile RuntimeStates frozen;
    private final int[] starts;
    private final Block[] blocks;
    private final java.util.IdentityHashMap<Block, Integer> bases = new java.util.IdentityHashMap<>();
    private final long end;
    private final boolean adjacentPaths;
    public static boolean hasAdjacentPaths() { return frozen != null && frozen.adjacentPaths; }

    public static void initialize() { frozen = new RuntimeStates(); }

    private RuntimeStates() {
        var sorted = new TreeMap<String, Block>();
        // Zero already encodes the sole air state. Keep all other frozen ranges stable.
        for (var block : BLOCK) {
            if (block != net.minecraft.Blocks.AIR) sorted.put(BLOCK.getKey(block).toString(), block);
        }
        starts = new int[sorted.size()];
        blocks = new Block[starts.length];
        long next = 1;
        int i = 0;
        for (var entry : sorted.entrySet()) {
            var block = entry.getValue();
            var definition = StateDefinition.forBlock(block);
            int count = definition == null || definition.getProperties().isEmpty() ? 16 : definition.getStateCount();
            if (next + count - 1 > Integer.MAX_VALUE)
                throw new IllegalStateException("State limit at " + entry.getKey() + ": " + (next + count - 1));
            starts[i] = (int) next;
            blocks[i++] = block;
            bases.put(block, (int) next);
            next += count;
        }
        end = next;
        adjacentPaths = Arrays.stream(blocks).anyMatch(block -> BlockOverrides.of(block).adjacent());
    }

    public static boolean extended(Block block) {
        var definition = StateDefinition.forBlock(block);
        return definition != null && definition.getExtensionCount() > 1;
    }

    public static RuntimeStates get() {
        var result = frozen;
        if (result == null) throw new IllegalStateException("State ranges not frozen");
        return result;
    }

    public int encode(BlockState state) {
        if (state.isAir()) return 0;
        Integer base = bases.get(state.getBlock());
        if (base == null) throw new IllegalArgumentException("Unknown block");
        return base + state.getStateIndex();
    }

    public BlockState decode(int id) {
        if (id == 0) return BlockState.AIR;
        if (id < 0 || id >= end) throw new IllegalArgumentException("Invalid state " + id);
        int i = Arrays.binarySearch(starts, id);
        if (i < 0) i = -i - 2;
        return BlockState.fromIndex(blocks[i], id - starts[i]);
    }
}
