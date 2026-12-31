package net.minecraft.server.packs.repository;

import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.util.InclusiveRange;

public enum PackCompatibility {
    TOO_OLD, TOO_NEW, UNKNOWN, COMPATIBLE;

    public static final int UNKNOWN_VERSION = Integer.MAX_VALUE;

    public boolean isCompatible() {
        return this == COMPATIBLE;
    }

    public static PackCompatibility forVersion(InclusiveRange<PackFormat> packDeclaredVersions, PackFormat gameSupportedVersion) {
        if (packDeclaredVersions.minInclusive().major() == Integer.MAX_VALUE) {
            return UNKNOWN;
        } else if (packDeclaredVersions.maxInclusive().compareTo(gameSupportedVersion) < 0) {
            return TOO_OLD;
        } else {
            return gameSupportedVersion.compareTo(packDeclaredVersions.minInclusive()) < 0 ? TOO_NEW : COMPATIBLE;
        }
    }
}
