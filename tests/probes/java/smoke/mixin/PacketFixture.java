package smoke.mixin;

import net.minecraft.Chunk;
import net.minecraft.Packet97MultiBlockChange;
import net.minecraft.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Supply deterministic world reads without booting a world in the launch probes. */
@Mixin(Packet97MultiBlockChange.class)
public class PacketFixture {
    @Redirect(method = "<init>(II[SILnet/minecraft/World;)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;getChunkFromChunkCoords(II)Lnet/minecraft/Chunk;"))
    private Chunk chunk(World world, int x, int z) {
        var chunk = new Chunk(world, x, z);
        var section = new net.minecraft.ExtendedBlockStorage(240, true);
        chunk.getBlockStorageArray()[15] = section;
        section.setExtBlockID(0, 15, 1, net.minecraft.Block.stone.blockID);
        section.setExtBlockMetadata(0, 15, 1, 1);
        section.setExtBlockID(15, 15, 15, net.minecraft.Block.stone.blockID);
        section.setExtBlockMetadata(15, 15, 15, 15);
        return chunk;
    }
}
