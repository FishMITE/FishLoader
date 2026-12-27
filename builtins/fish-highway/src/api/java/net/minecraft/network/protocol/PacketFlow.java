package net.minecraft.network.protocol;

public enum PacketFlow {
    CLIENTBOUND, SERVERBOUND;
    public boolean isClientbound() { return this == CLIENTBOUND; }
    public boolean isServerbound() { return this == SERVERBOUND; }
}
