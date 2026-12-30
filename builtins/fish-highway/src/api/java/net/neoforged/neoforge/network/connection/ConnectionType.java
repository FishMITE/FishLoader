package net.neoforged.neoforge.network.connection;

/** Peer protocol category aligned with NeoForge 26.4. */
public enum ConnectionType {
    NEOFORGE,
    VANILLA,
    OTHER;

    public boolean isNeoForge() { return this == NEOFORGE; }
    public boolean isVanilla() { return this == VANILLA; }
    public boolean isOther() { return this == OTHER; }
}
