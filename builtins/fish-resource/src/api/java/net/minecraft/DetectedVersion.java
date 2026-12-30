package net.minecraft;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.ZonedDateTime;
import java.util.Date;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.util.StrictJsonParser;
import net.minecraft.world.level.storage.DataVersion;

public class DetectedVersion {
    // R196 has no vanilla version.json or DataFixer series. Keep its identity separate from pack formats.
    public static final WorldVersion BUILT_IN = createBuiltIn("1.6.4-mite-r196", "Minecraft 1.6.4 MITE R196");

    public static WorldVersion createBuiltIn(String id, String name) {
        return createBuiltIn(id, name, true);
    }

    public static WorldVersion createBuiltIn(String id, String name, boolean stable) {
        return new WorldVersion.Simple(
            id, name, new DataVersion(196, "mite"), SharedConstants.getProtocolVersion(),
            PackFormat.of(SharedConstants.RESOURCE_PACK_FORMAT_MAJOR, SharedConstants.RESOURCE_PACK_FORMAT_MINOR),
            PackFormat.of(SharedConstants.DATA_PACK_FORMAT_MAJOR, SharedConstants.DATA_PACK_FORMAT_MINOR), new Date(), stable
        );
    }

    private static WorldVersion createFromJson(JsonObject root) {
        JsonObject packVersion = root.get("pack_version").getAsJsonObject();
        return new WorldVersion.Simple(
            root.get("id").getAsString(),
            root.get("name").getAsString(),
            new DataVersion(root.get("world_version").getAsInt(), root.has("series_id") ? root.get("series_id").getAsString() : "main"),
            root.get("protocol_version").getAsInt(),
            PackFormat.of(packVersion.get("resource_major").getAsInt(), packVersion.get("resource_minor").getAsInt()),
            PackFormat.of(packVersion.get("data_major").getAsInt(), packVersion.get("data_minor").getAsInt()),
            Date.from(ZonedDateTime.parse(root.get("build_time").getAsString()).toInstant()),
            root.get("stable").getAsBoolean()
        );
    }

    public static WorldVersion tryDetectVersion() {
        try (InputStream stream = DetectedVersion.class.getResourceAsStream("/META-INF/fishloader/version.json")) {
            if (stream == null) {
                return BUILT_IN;
            }

            try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                return createFromJson(StrictJsonParser.parse(reader).getAsJsonObject());
            }
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("Game version information is corrupt", e);
        }
    }
}
