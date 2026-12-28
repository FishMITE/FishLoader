package net.minecraft.world.level.block;

import net.minecraft.BlockFurnaceCobblestone;
import net.minecraft.resources.Identifier;
import net.minecraft.core.registries.BuiltInRegistries;
import org.moddedmite.fishloader.builtin.highway.game.registry.ConstructionContext;

/** Register both states with the same pair. Resolve their numeric slots only after registration. */
public class FurnaceBlock extends BlockFurnaceCobblestone {
    public record Pair(Identifier idle, Identifier lit, int maxHeat) {
        public Pair {
            if (idle == null || lit == null || idle.equals(lit) || maxHeat < 1 || maxHeat > 127)
                throw new IllegalArgumentException("Invalid furnace pair");
        }

        public FurnaceBlock idleBlock() { return new FurnaceBlock(this, false); }
        public FurnaceBlock litBlock() { return new FurnaceBlock(this, true); }
    }

    private final Pair pair;

    protected FurnaceBlock(Pair pair, boolean active) {
        super(ConstructionContext.takeBlockId(), active);
        this.pair = pair;
        setUnlocalizedName(ConstructionContext.defaultName());
        setTextureName(ConstructionContext.defaultTexture(null));
        setHardness(3.5f);
        if (active) setLightValue(.875f);
    }

    public void validatePair() {
        if (resolve(isActive) != this || resolve(!isActive).isActive == isActive)
            throw new IllegalStateException("Incorrect furnace state " + pair);
    }

    private FurnaceBlock resolve(boolean active) {
        var block = BuiltInRegistries.BLOCK.getValueOrThrow(active ? pair.lit : pair.idle);
        if (block instanceof FurnaceBlock furnace && pair.equals(furnace.pair)) return furnace;
        throw new IllegalStateException("Mismatched furnace pair " + pair);
    }

    @Override public int getIdleBlockID() { return resolve(false).blockID; }
    @Override public int getActiveBlockID() { return resolve(true).blockID; }
    @Override public int getMaxHeatLevel() { return pair.maxHeat; }
}
