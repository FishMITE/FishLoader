package net.xiaoyu233.fml.config;

import org.junit.jupiter.api.Test;

import static net.xiaoyu233.fml.config.RtxOption.*;
import static org.junit.jupiter.api.Assertions.*;

class RtxOptionTest {
    @Test void installerMarkerMustMatchTheLocalBridge(@org.junit.jupiter.api.io.TempDir java.nio.file.Path root)
            throws java.io.IOException {
        var file = root.resolve("FishRTX.dll");
        String path = file.toString();
        String sha = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
        assertFalse(installed("amd64", path, sha));
        java.nio.file.Files.writeString(file, "abc");
        assertFalse(installed("amd64", path, null));
        assertFalse(installed("amd64", null, sha));
        assertFalse(installed("amd64", "FishRTX.dll", sha));
        assertFalse(installed("aarch64", path, sha));
        assertTrue(installed("amd64", path, sha));
        assertTrue(installed("x86_64", path, sha));
        java.nio.file.Files.writeString(file, "changed");
        assertFalse(installed("amd64", path, sha));
    }

    @Test void staleRtxModeDoesNotLeakIntoVideoSettings() {
        assertEquals("off", VideoOption.normalizeRtMode(" RTX ", false));
        assertEquals("rtx", VideoOption.normalizeRtMode(" RTX ", true));
        assertEquals("cinematic", VideoOption.normalizeRtMode("cinematic", false));
    }

    @Test void presetsPreserveDisplayAndSdkChoices() {
        var draft = selection(true);
        assertEquals(RtxProfile.EXTREME, RtxProfile.match(draft));
        draft.put(HDR,"true");
        draft.put(DLSS,"balanced");
        for (var profile : RtxProfile.values()) {
            profile.apply(draft);
            assertEquals(profile,RtxProfile.match(draft));
            assertEquals("true",draft.get(HDR));
            assertEquals("balanced",draft.get(DLSS));
        }
        draft.put(DEPTH,"4");
        assertNull(RtxProfile.match(draft));
        assertEquals("8",SPP.cycle("1",true));
        assertEquals("1",SPP.cycle("8",false));
    }

    @Test void reconstructionAndPhotoDependencies() {
        var draft = selection(true);
        draft.put(DLSS,"quality");
        assertTrue(FG.available(draft));
        draft.put(REFLEX,"false");
        assertFalse(FG.available(draft));
        draft.put(REFLEX,"true");
        draft.put(HDR,"true");
        assertFalse(FG.available(draft));
        draft.put(NRD,"true");
        assertTrue(SPEC.available(draft));
        assertFalse(RR.available(draft));
        RtxProfile.PHOTO.apply(draft);
        assertFalse(SPEC.available(draft));
        assertFalse(STREAM.available(draft));
        assertTrue(APERTURE.available(draft));
        assertFalse(FOCUS.available(draft));
        draft.put(APERTURE,"0.06");
        assertTrue(FOCUS.available(draft));
    }
}
