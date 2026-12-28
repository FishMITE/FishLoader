package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import java.io.IOException;
import org.moddedmite.fishloader.builtin.highway.game.serialization.ExtendedChunkLoader;
import java.nio.file.*;
import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.dimensions.Dimensions;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilSaveHandler.class)
public abstract class StorageMixin {
    @Inject(method="getChunkLoader", at=@At("HEAD"), cancellable=true)
    private void dimensions$loader(WorldProvider provider, CallbackInfoReturnable<IChunkLoader> ci) throws IOException {
        if (!(provider instanceof Dimensions.Provider dimension)) return;
        var layout = Dimensions.layout();
        if (layout == null || layout.storage() != (Object)this || !layout.keys().containsKey(provider.dimensionId))
            throw new IOException("Foreign dimension "+provider.dimensionId);
        var path = layout.directory().resolve("DIM"+provider.dimensionId);
        Files.createDirectories(path);
        if (!Files.isDirectory(path,LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(path.resolve("region")))
            throw new IOException("Unsafe dimension directory "+path);
        ci.setReturnValue(new ExtendedChunkLoader(path,dimension));
    }
}
