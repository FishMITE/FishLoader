package net.xiaoyu233.fml.config;

import org.junit.jupiter.api.Test;

import static net.xiaoyu233.fml.config.RtxOption.*;
import static org.junit.jupiter.api.Assertions.*;

class RtxOptionTest {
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
