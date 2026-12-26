package net.neoforged.neoforge.capabilities;

@FunctionalInterface
public interface ICapabilityInvalidationListener {
    /** Return false to unsubscribe. The world holds this listener weakly. */
    boolean onInvalidate();
}
