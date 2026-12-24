package org.moddedmite.fishloader.builtin.raytracing.scene;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

class MaterialMapsTest {
    @Test void packedChannelsAndIndependentFallbacks() {
        var normal = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        normal.setRGB(0, 0, 0x9030ff);
        normal.setRGB(1, 1, 0x1155ff);
        var orm = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        orm.setRGB(0, 0, 0x12a4e7);
        var maps = new MaterialMaps();
        maps.add(16, null, normal, orm);
        maps.add(17, null, normal, null);
        maps.add(18, null, null, orm);
        int[] data = maps.words();
        assertEquals(32 * 1024, data.length);
        assertEquals(0, data[1]);
        assertEquals(3, data[16]);
        assertEquals(0xe7a43090, data[16 * 1024]);
        assertEquals(0xe7a45511, data[17 * 1024 - 1]);
        assertEquals(1, data[17]);
        assertEquals(0x3090, data[17 * 1024]);
        assertEquals(2, data[18]);
        assertEquals(0xe7a48080, data[18 * 1024]);
        assertThrows(IllegalArgumentException.class, () -> maps.add(15, null, null, null));
    }

    @Test void gradientsWrapAndExplicitNormalsWin() {
        var color = new BufferedImage(16, 16, BufferedImage.TYPE_INT_RGB);
        color.setRGB(15, 0, 0xffffff);
        color.setRGB(0, 1, 0xffffff);
        var maps = new MaterialMaps();
        maps.add(8, color, null, null);
        maps.add(9, color, color, null);
        assertEquals(1, maps.words()[8]);
        int xy = maps.words()[8 * 1024];
        assertTrue((xy & 255) > 128 && (xy >> 8) > 128);
        assertEquals(0x8080, maps.words()[8 * 1024 + 16]);
        assertEquals(0, maps.words()[9 * 1024]);
    }

    @Test void firstFrameOnlyAndRejectInvalidSizes() throws IOException {
        var frame = decode(16, 48);
        assertEquals(16, frame.getHeight());
        assertEquals(16, frame.getWidth());
        assertThrows(IOException.class, () -> decode(16, 17));
        assertThrows(IOException.class, () -> decode(1025, 1025));
        assertThrows(IOException.class, () -> MaterialMaps.read(new ByteArrayInputStream(new byte[6])));
    }

    private static BufferedImage decode(int w, int h) throws IOException {
        var png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB), "png", png);
        return MaterialMaps.read(new ByteArrayInputStream(png.toByteArray()));
    }
}
