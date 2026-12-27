package com.llamalad7.mixinextras.config;

import com.google.gson.annotations.SerializedName;
import com.llamalad7.mixinextras.service.MixinExtrasVersion;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.VersionParsingException;

/**
 * Our custom properties for a Mixin Config, declared inside the {@code "mixinextras"} JSON object.
 * E.g.
 * <pre>
 * {@code
 * {
 *     ...
 *     "mixinextras": {
 *         "minVersion": "0.0.1"
 *     },
 *     ...
 * }
 * }
 * </pre>
 */
public class MixinExtrasConfig {
    /**
     * The minimum required version of MixinExtras.
     * This is used to gate behavioural changes.
     * Bumping this version may opt you into new behaviours.
     * <br>
     * Should be specified as SemVer, e.g. {@code "0.0.1-beta.1"}
     */
    @SerializedName("minVersion")
    private final String minVersionString;

    private final transient String configName;
    public final transient MixinExtrasConfig parent;
    public final transient MixinExtrasVersion minVersion;

    public MixinExtrasConfig(String configName, MixinExtrasConfig parent, String minVersion) {
        this.configName = configName;
        this.parent = parent;
        this.minVersionString = minVersion;
        this.minVersion = minVersion != null ? determineMinVersion() : parent != null ? parent.minVersion : null;
    }

    private MixinExtrasVersion determineMinVersion() {
        if (minVersionString == null) {
            return null;
        }
        SemanticVersion min;
        try {
            min = SemanticVersion.parse(minVersionString);
        } catch (VersionParsingException e) {
            throw new IllegalArgumentException(
                    String.format(
                            "'%s' is not valid SemVer!",
                            minVersionString
                    ),
                    e
            );
        }
        MixinExtrasVersion[] versions = MixinExtrasVersion.values();
        if (min.compareTo(MixinExtrasVersion.LATEST.getSemver()) > 0) {
            throw new IllegalArgumentException(
                    String.format(
                            "Mixin Config %s requires MixinExtras >=%s but %s is present!",
                            configName, min, MixinExtrasVersion.LATEST
                    )
            );
        }
        MixinExtrasVersion result = versions[0];
        for (MixinExtrasVersion version : versions) {
            if (version.getSemver().compareTo(min) > 0) {
                break;
            }
            result = version;
        }
        return result;
    }
}
