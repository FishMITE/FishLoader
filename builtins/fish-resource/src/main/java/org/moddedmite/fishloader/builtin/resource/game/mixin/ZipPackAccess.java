package org.moddedmite.fishloader.builtin.resource.game.mixin;

import java.io.IOException;
import java.util.zip.ZipFile;
import net.minecraft.FileResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(FileResourcePack.class)
public interface ZipPackAccess {
    @Invoker("getResourcePackZipFile")
    ZipFile fishloader$zip() throws IOException;
}
