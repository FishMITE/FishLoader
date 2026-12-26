package net.minecraft.commands.arguments.blocks;

import net.minecraft.Block;
import net.minecraft.ChunkCoordinates;
import net.minecraft.WorldServer;
import net.minecraft.core.Holder;

public record BlockInput(Holder.Reference<Block> block, int metadata) {
    public BlockInput(Holder.Reference<Block> block) {
        this(block, 0);
    }

    public Block getBlock() {
        return this.block.value();
    }

    public boolean place(WorldServer level, ChunkCoordinates pos, int flags) {
        return level.setBlock(pos.posX, pos.posY, pos.posZ, this.block.value().blockID, this.metadata, flags);
    }

    public boolean place(WorldServer level, int x, int y, int z, int flags) {
        return level.setBlock(x, y, z, this.block.value().blockID, this.metadata, flags);
    }
}
