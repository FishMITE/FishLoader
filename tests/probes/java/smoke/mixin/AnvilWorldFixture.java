package smoke.mixin;

import net.minecraft.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import smoke.BlockReferenceChecks;

import java.util.List;

/** Only world services are stubbed. Keep the real Anvil loop, checksums, NBT and region IO. */
@Mixin(AnvilChunkLoader.class)
public abstract class AnvilWorldFixture {
    @Redirect(method = "saveChunk", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;checkSessionLock()V"))
    private void lock(World world) {}

    @Redirect(method = "calcXZAndSeedChecksumComponent", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;isOverworld()Z"))
    private boolean overworld(World world) { return false; }

    @Redirect(method = "calcXZAndSeedChecksumComponent", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;getSeed()J"))
    private long seed(World world) { return 196L; }

    @Redirect(method = "writeChunkToNBT", at = @At(value = "INVOKE", target = "Lnet/minecraft/World;getTotalWorldTime()J"))
    private long time(World world) { return 1L; }

    @Redirect(method = "writeChunkToNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;getPendingBlockUpdates(Lnet/minecraft/Chunk;Z)Ljava/util/List;"))
    private List<?> updates(World world, Chunk chunk, boolean remove) {
        return BlockReferenceChecks.pending(chunk);
    }

    @Redirect(method = "readChunkFromNBT", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;scheduleBlockUpdateFromLoad(IIIIII)V"))
    private void scheduled(World world, int x, int y, int z, int slot, int delay, int priority) {
        BlockReferenceChecks.scheduled(x, y, z, slot, delay, priority);
    }

    @Redirect(method = {"writeChunkToNBT", "readChunkFromNBT"}, at = @At(value = "FIELD",
            target = "Lnet/minecraft/World;provider:Lnet/minecraft/WorldProvider;"))
    private WorldProvider provider(World world) { return new WorldProviderSurface(); }

    @Redirect(method = {"writeChunkToNBT", "readChunkFromNBT"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/World;hasSkylight()Z"))
    private boolean sky(World world) { return true; }

    // Tests flush pending writes explicitly without starting a game IO thread.
    @Redirect(method = "addChunkToPending", at = @At(value = "FIELD",
            target = "Lnet/minecraft/ThreadedFileIOBase;threadedIOInstance:Lnet/minecraft/ThreadedFileIOBase;"))
    private ThreadedFileIOBase thread() { return null; }

    @Redirect(method = "addChunkToPending", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/ThreadedFileIOBase;queueIO(Lnet/minecraft/IThreadedFileIO;)V"))
    private void queue(ThreadedFileIOBase thread, IThreadedFileIO loader) {}
}
