package net.neoforged.neoforge.attachment;

/** Shared across levels in one server or client connection. */
public abstract class SessionData implements IAttachmentHolder.Delegate {
    public interface Provider {
        default SessionData getSessionData() { throw new IllegalStateException("No active world session"); }
    }
}
