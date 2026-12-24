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

    @Test void rtxMaterialPlanesAndPrecedence() {
        var maps = new MaterialMaps(true);
        var normal = new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB);
        var spec = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);
        var orm = new BufferedImage(1,1,BufferedImage.TYPE_INT_RGB);
        var emission = new BufferedImage(1,1,BufferedImage.TYPE_INT_ARGB);
        normal.setRGB(0,0,0x80903d);
        spec.setRGB(0,0,0x7f80e701);
        orm.setRGB(0,0,0x3377aa);
        emission.setRGB(0,0,0x80994123);
        int plane = 32 * 1024;
        int[] words = maps.words();
        assertEquals(plane * 3,words.length);
        maps.addPbr(17,null,normal,null,spec,null);
        int i = 17 * 1024;
        assertEquals(13,words[17]);
        assertEquals(0x007f9080,words[i]);
        assertEquals(0x007fe73d,words[plane+i]);
        assertEquals(0,words[2*plane+i]);

        maps.addPbr(18,null,normal,orm,spec,emission);
        i = 18 * 1024 + 1023;
        assertEquals(23,words[18]);
        assertEquals(0xaa779080,words[i]);
        assertEquals(0x33,words[plane+i]);
        assertEquals(0x80234199,words[2*plane+i]);

        spec.setRGB(0,0,0xff000a00);
        maps.addPbr(1,null,null,null,spec,null);
        assertEquals(0x0aff,words[plane+1024], "opaque specular alpha must not emit");
        spec.setRGB(0,0,0xfe000a00);
        maps.addPbr(1,null,null,null,spec,emission);
        assertEquals(0x0aff,words[plane+1024], "explicit emission replaces scalar emission");
        maps.addPbr(30,null,null,null,null,null);
        assertEquals(255,words[plane+31*1024-1], "missing AO is neutral");
        assertThrows(IllegalStateException.class, () -> new MaterialMaps().addPbr(1,null,null,null,null,null));
    }

    @Test void detailPlanesKeepLegacyOffsetsAndHeight() {
        var normal = new BufferedImage(128,128,BufferedImage.TYPE_INT_ARGB);
        normal.setRGB(127,127,0xfea0b0ff);
        for (int size : new int[]{32,64,128}) {
            var maps = new MaterialMaps(true,size);
            maps.addPbr(1,null,normal,null,null,null);
            int base = size == 32 ? 0 : 3*32768;
            int plane = 32*size*size;
            assertEquals(base+3*plane,maps.words().length);
            if (size==128) {
                assertEquals(32,maps.words()[1]&32);
                assertEquals(0xb0a0,maps.words()[base+2*128*128-1]);
                assertEquals(0xfe0000ff,maps.words()[base+plane+2*128*128-1]);
            }
            assertEquals(0,maps.words()[2047]);
        }
        assertEquals(32768,new MaterialMaps(false,128).words().length);
        assertEquals(32,new MaterialMaps(true,256).resolution());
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
