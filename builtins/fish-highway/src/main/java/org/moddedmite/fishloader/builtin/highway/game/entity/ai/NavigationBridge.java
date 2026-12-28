package org.moddedmite.fishloader.builtin.highway.game.entity.ai;

import net.minecraft.PathNavigate;

/** Each navigation write invalidates existing leases, including reuse of an equal path. */
public interface NavigationBridge {
    long highway$revision();

    static long revision(PathNavigate navigation) {
        return ((NavigationBridge)(Object) navigation).highway$revision();
    }
}
