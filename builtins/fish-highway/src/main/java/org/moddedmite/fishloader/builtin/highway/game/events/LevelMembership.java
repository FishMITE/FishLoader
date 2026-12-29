package org.moddedmite.fishloader.builtin.highway.game.events;

public interface LevelMembership {
    void highway$membership(boolean added);

    boolean highway$added();
    java.util.Collection<net.minecraft.EntityItem> highway$drops();
    java.util.Collection<net.minecraft.EntityItem> highway$drops(java.util.Collection<net.minecraft.EntityItem> target);
}
