package net.minecraft.client.resources.palette;

import com.google.common.annotations.VisibleForTesting;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.IntArrays;
import java.io.IOException;
import java.io.InputStream;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.server.packs.resources.Resource;

public class Palette {
    public static final Palette EMPTY = new Palette(IntArrays.EMPTY_ARRAY);
    public static final FileToIdConverter ID_CONVERTER = new FileToIdConverter("textures/palettes", ".png");
    private final int[] colors;

    private Palette(int[] colors) {
        this.colors = colors;
    }

    public static Palette load(Resource resource) throws IOException {
        try (
            InputStream input = resource.open();
            NativeImage image = NativeImage.read(input);
        ) {
            return from(image);
        }
    }

    public static Palette from(NativeImage image) {
        return new Palette(image.getPixels());
    }

    @VisibleForTesting
    public static Palette of(int... colors) {
        return new Palette(IntArrays.copy(colors));
    }

    public int get(int index) {
        return this.colors[index];
    }

    public int size() {
        return this.colors.length;
    }

    public boolean isEmpty() {
        return this.colors.length == 0;
    }
}
