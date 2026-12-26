package org.moddedmite.fishloader.builtin.mite.game.mixin;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import net.minecraft.SaveHandler;
import net.minecraft.WorldInfo;
import org.moddedmite.fishloader.api.Loader;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(SaveHandler.class)
public abstract class DimensionGuardMixin {
    @Shadow protected abstract File getWorldDirectory();

    @Inject(method="loadWorldInfo", at=@At("HEAD"))
    private void mite$guardDimensions(CallbackInfoReturnable<WorldInfo> ci) {
        var manifest = getWorldDirectory().toPath().resolve("fish-dimensions.tsv");
        if (!Files.notExists(manifest,LinkOption.NOFOLLOW_LINKS) && !Loader.getInstance().hasMod("fish-dimensions"))
            throw new IllegalStateException("Save requires fish-dimensions: "+manifest);
    }
}
