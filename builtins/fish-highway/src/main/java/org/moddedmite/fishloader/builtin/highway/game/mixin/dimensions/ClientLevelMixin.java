package org.moddedmite.fishloader.builtin.highway.game.mixin.dimensions;

import net.minecraft.*;
import org.moddedmite.fishloader.builtin.highway.game.chunk.ExtendedChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class ClientLevelMixin {
    @Shadow public WorldClient theWorld;
    @Shadow public RenderGlobal renderGlobal;

    // On disconnect R196 skips RenderGlobal entirely. Retire it after network cleanup
    // so the last DROP can still invalidate the old world's renderers.
    @Inject(method="loadWorld(Lnet/minecraft/WorldClient;Ljava/lang/String;)V",
            at=@At(value="FIELD",target="Lnet/minecraft/Minecraft;theWorld:Lnet/minecraft/WorldClient;",
                    opcode=org.objectweb.asm.Opcodes.PUTFIELD))
    private void highway$disconnect(WorldClient next,String message,CallbackInfo ci) {
        if (next==null && renderGlobal!=null && ExtendedChunk.layout(theWorld)!=null)
            renderGlobal.setWorldAndLoadRenderers(null);
    }
}
