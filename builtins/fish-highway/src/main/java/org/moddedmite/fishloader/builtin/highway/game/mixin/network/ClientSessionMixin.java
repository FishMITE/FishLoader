package org.moddedmite.fishloader.builtin.highway.game.mixin.network;

import net.minecraft.*;
import net.neoforged.neoforge.attachment.SessionData;
import org.moddedmite.fishloader.builtin.highway.game.attachment.AttachmentStorage;
import org.spongepowered.asm.mixin.*;

@Mixin(WorldClient.class)
public abstract class ClientSessionMixin implements SessionData.Provider {
    @Shadow private NetClientHandler sendQueue;
    public SessionData getSessionData() { return ((SessionData.Provider) sendQueue).getSessionData(); }
}
