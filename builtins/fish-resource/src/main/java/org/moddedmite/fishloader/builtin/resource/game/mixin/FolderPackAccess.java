package org.moddedmite.fishloader.builtin.resource.game.mixin;

import java.io.File;
import net.minecraft.AbstractResourcePack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractResourcePack.class)
public interface FolderPackAccess {
    @Accessor("resourcePackFile")
    File fishloader$packFile();
}
