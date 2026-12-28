package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.*;
import net.neoforged.neoforge.attachment.SessionData;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.*;

@Mixin(WorldServer.class)
public abstract class ServerSessionMixin implements SessionData.Provider {
    @Unique private SessionData highway$session;
    public SessionData getSessionData() {
        var world = (WorldServer)(Object)this;
        var home = world.getMinecraftServer().worldServerForDimension(0);
        if (world != home) return ((SessionData.Provider) home).getSessionData();
        if (highway$session == null) highway$session = new AttachmentStorage.Session(home);
        return highway$session;
    }
}
