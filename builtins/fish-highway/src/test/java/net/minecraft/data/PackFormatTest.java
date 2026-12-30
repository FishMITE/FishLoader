package net.minecraft.data;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.Date;
import net.minecraft.ChatFormatting;
import net.minecraft.WorldVersion;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.StringRepresentable;
import net.minecraft.server.packs.OverlayMetadataSection;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.util.InclusiveRange;
import net.minecraft.world.level.storage.DataVersion;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PackFormatTest {
    @Test void packTypeUsesNamesOrCompressedIds() {
        var codec = StringRepresentable.fromEnum(PackType::values);
        assertSame(PackType.CLIENT_RESOURCES, codec.byName("client_resources"));
        assertSame(PackType.SERVER_DATA, codec.byName("missing", () -> PackType.SERVER_DATA));
        assertEquals("server_data", codec.encodeStart(JsonOps.INSTANCE, PackType.SERVER_DATA).getOrThrow().getAsString());
        assertEquals(1, codec.encodeStart(JsonOps.COMPRESSED, PackType.SERVER_DATA).getOrThrow().getAsInt());
        assertSame(PackType.CLIENT_RESOURCES, codec.parse(JsonOps.COMPRESSED, JsonParser.parseString("0")).getOrThrow());
        assertTrue(codec.parse(JsonOps.COMPRESSED, JsonParser.parseString("2")).isError());
        var reversed = StringRepresentable.fromValues(() -> new PackType[]{PackType.SERVER_DATA, PackType.CLIENT_RESOURCES});
        assertEquals(0, reversed.encodeStart(JsonOps.COMPRESSED, PackType.SERVER_DATA).getOrThrow().getAsInt());
        assertTrue(StringRepresentable.fromValues(() -> new PackType[]{PackType.CLIENT_RESOURCES})
                .encodeStart(JsonOps.COMPRESSED, PackType.SERVER_DATA).isError());
    }

    @Test void packSourceColorsAndFormatting() {
        assertSame(ChatFormatting.GREEN, ChatFormatting.getByCode('A'));
        assertEquals("pack", ChatFormatting.stripFormatting(ChatFormatting.GRAY + "pack" + ChatFormatting.RESET));
        assertSame(TextColor.GRAY, TextColor.fromLegacyFormat(ChatFormatting.GRAY));
        assertNull(TextColor.fromLegacyFormat(ChatFormatting.BOLD));
        assertSame(TextColor.RED, TextColor.parseColor("red").getOrThrow());
        assertEquals("#12ABCD", TextColor.CODEC.encodeStart(JsonOps.INSTANCE,
                TextColor.parseColor("#12abcd").getOrThrow()).getOrThrow().getAsString());
        assertTrue(TextColor.parseColor("#1000000").isError());
        assertTrue(TextColor.parseColor("missing").isError());
    }

    @Test void versionsUseSeparatePackTypesAndDataSeries() {
        var version = new WorldVersion.Simple("fixture", "test", new DataVersion(1, "main"), 1,
                PackFormat.of(104), PackFormat.of(129), new Date(0), false);
        assertEquals(PackFormat.of(104), version.packVersion(PackType.CLIENT_RESOURCES));
        assertEquals(PackFormat.of(129), version.packVersion(PackType.SERVER_DATA));
        assertTrue(version.dataVersion().isCompatible(new DataVersion(2, "main")));
        assertFalse(version.dataVersion().isCompatible(new DataVersion(1, "test")));
    }

    @Test void legacyMajorHasDifferentCutoffsForDataAndAssets() {
        var input = JsonParser.parseString("{\"pack_format\":81}");
        assertTrue(PackFormat.packCodec(PackType.CLIENT_RESOURCES).codec().parse(JsonOps.INSTANCE, input).isError());
        assertEquals(new InclusiveRange<>(PackFormat.of(81)),
                PackFormat.packCodec(PackType.SERVER_DATA).codec().parse(JsonOps.INSTANCE, input).getOrThrow());
    }

    @Test void minorBoundariesAndInvalidRanges() {
        var codec = PackFormat.packCodec(PackType.SERVER_DATA).codec();
        var range = codec.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                {"min_format":[129,2],"max_format":129}
                """)).getOrThrow();
        assertEquals(PackFormat.of(129, 2), range.minInclusive());
        assertEquals(PackFormat.of(129, Integer.MAX_VALUE), range.maxInclusive());
        assertTrue(codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"min_format\":129}")).isError());
        assertTrue(codec.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"min_format\":130,\"max_format\":129}")).isError());
        assertTrue(PackFormat.BOTTOM_CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("-1")).isError());
    }

    @Test void overlaysRejectInvalidDirectoriesAndSelectApplicableEntries() {
        var codec = OverlayMetadataSection.SERVER_TYPE.codec();
        var input = JsonParser.parseString("""
                {"entries":[{"directory":"extra","min_format":[129,1],"max_format":129}]}
                """);
        var overlays = codec.parse(JsonOps.INSTANCE, input).getOrThrow();
        assertTrue(overlays.overlaysForVersion(PackFormat.of(129)).isEmpty());
        assertEquals(java.util.List.of("extra"), overlays.overlaysForVersion(PackFormat.of(129, 1)));
        input.getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject().addProperty("directory", "../extra");
        assertTrue(codec.parse(JsonOps.INSTANCE, input).isError());
    }
}
