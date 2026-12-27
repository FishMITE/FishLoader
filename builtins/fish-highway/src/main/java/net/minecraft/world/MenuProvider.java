package net.minecraft.world;

import net.minecraft.world.inventory.*;

public interface MenuProvider extends MenuConstructor, net.neoforged.neoforge.common.extensions.IMenuProviderExtension {
    String getDisplayName();
}
