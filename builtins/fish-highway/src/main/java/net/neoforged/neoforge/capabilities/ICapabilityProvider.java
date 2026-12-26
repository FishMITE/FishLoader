package net.neoforged.neoforge.capabilities;

@FunctionalInterface
public interface ICapabilityProvider<O, C, T> {
    /** Return null to let the next provider handle the query. */
    T getCapability(O object, C context);
}
