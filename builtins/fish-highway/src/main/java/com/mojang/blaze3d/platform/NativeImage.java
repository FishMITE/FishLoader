package com.mojang.blaze3d.platform;

import java.io.*;
import java.nio.*;
import java.lang.foreign.*;
import javax.imageio.ImageIO;
import java.util.Locale;
import java.util.function.IntUnaryOperator;
import net.minecraft.util.ARGB;

/** CPU image storage for R196. Shared arenas allow decoding and stitching on different threads. */
public final class NativeImage implements AutoCloseable {
    private final Arena arena = Arena.ofShared();
    private final MemorySegment pixels;
    private static final ValueLayout.OfInt ABGR = ValueLayout.JAVA_INT.withOrder(ByteOrder.LITTLE_ENDIAN);
    private final NativeImage.Format format;
    private final int width;
    private final int height;

    public NativeImage(int width, int height, boolean zero) {
        this(NativeImage.Format.RGBA, width, height, zero);
    }

    public NativeImage(NativeImage.Format format, int width, int height, boolean zero) {
        if (width > 0 && height > 0) {
            this.format = format;
            this.width = width;
            this.height = height;
            int bytes = Math.multiplyExact(Math.multiplyExact(width, height), format.components());
            this.pixels = arena.allocate(bytes, 4);
        } else {
            throw new IllegalArgumentException("Invalid image dimensions " + width + "x" + height);
        }
    }

    private boolean isOutsideBounds(int x, int y) {
        return x < 0 || x >= this.width || y < 0 || y >= this.height;
    }

    public static NativeImage read(InputStream inputStream) throws IOException {
        try (inputStream) {
            var image = ImageIO.read(inputStream);
            if (image == null) throw new IOException("Cannot decode image");
            int width = image.getWidth();
            int height = image.getHeight();
            var result = new NativeImage(width, height, false);
            try {
                int[] row = new int[width];
                IntBuffer buffer = result.getPixelBytes().asIntBuffer();
                for (int y = 0; y < height; y++) {
                    image.getRGB(0, y, width, 1, row, 0, width);
                    for (int pixel : row) buffer.put(ARGB.toABGR(pixel));
                }
                return result;
            } catch (Throwable failure) {
                result.close();
                throw failure;
            }
        }
    }

    public static NativeImage read(byte[] bytes) throws IOException {
        return read(new ByteArrayInputStream(bytes));
    }

    public static NativeImage read(ByteBuffer bytes) throws IOException {
        byte[] data = new byte[bytes.remaining()];
        bytes.duplicate().get(data);
        return read(data);
    }

    private void checkAllocated() {
        if (isClosed()) throw new IllegalStateException("Image is closed");
    }

    @Override
    public synchronized void close() {
        if (!isClosed()) arena.close();
    }

    public boolean isClosed() {
        return !arena.scope().isAlive();
    }

    public long getPointer() {
        return isClosed() ? 0 : pixels.address();
    }

    public ByteBuffer getPixelBytes() {
        checkAllocated();
        return pixels.asByteBuffer().order(ByteOrder.LITTLE_ENDIAN);
    }

    public int getWidth() {
        return this.width;
    }

    public int getHeight() {
        return this.height;
    }

    public NativeImage.Format format() {
        return this.format;
    }

    private int getPixelABGR(int x, int y) {
        if (this.format != NativeImage.Format.RGBA) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "getPixelRGBA only works on RGBA images; have %s", this.format));
        }

        if (this.isOutsideBounds(x, y)) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "(%s, %s) outside of image bounds (%s, %s)", x, y, this.width, this.height));
        }

        this.checkAllocated();
        long offset = (x + (long)y * this.width) * 4L;
        return pixels.get(ABGR, offset);
    }

    public int getPixel(int x, int y) {
        return ARGB.fromABGR(this.getPixelABGR(x, y));
    }

    public void setPixelABGR(int x, int y, int pixel) {
        if (this.format != NativeImage.Format.RGBA) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "setPixelRGBA only works on RGBA images; have %s", this.format));
        }

        if (this.isOutsideBounds(x, y)) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "(%s, %s) outside of image bounds (%s, %s)", x, y, this.width, this.height));
        }

        this.checkAllocated();
        long offset = (x + (long)y * this.width) * 4L;
        pixels.set(ABGR, offset, pixel);
    }

    public void setPixel(int x, int y, int pixel) {
        this.setPixelABGR(x, y, ARGB.toABGR(pixel));
    }

    public NativeImage mappedCopy(IntUnaryOperator function) {
        if (this.format != NativeImage.Format.RGBA) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "function application only works on RGBA images; have %s", this.format));
        }

        this.checkAllocated();
        NativeImage result = new NativeImage(this.width, this.height, false);
        try {
            int pixelCount = this.width * this.height;
            IntBuffer sourceBuffer = this.getPixelBytes().asIntBuffer();
            IntBuffer targetBuffer = result.getPixelBytes().asIntBuffer();

            for (int i = 0; i < pixelCount; i++) {
                int pixel = ARGB.fromABGR(sourceBuffer.get(i));
                int modified = function.applyAsInt(pixel);
                targetBuffer.put(i, ARGB.toABGR(modified));
            }

            return result;
        } catch (Throwable failure) {
            result.close();
            throw failure;
        }
    }

    public int[] getPixelsABGR() {
        if (this.format != NativeImage.Format.RGBA) {
            throw new IllegalArgumentException(String.format(Locale.ROOT, "getPixels only works on RGBA images; have %s", this.format));
        }

        this.checkAllocated();
        int[] result = new int[this.width * this.height];
        this.getPixelBytes().asIntBuffer().get(result);
        return result;
    }

    public int[] getPixels() {
        int[] result = this.getPixelsABGR();

        for (int i = 0; i < result.length; i++) {
            result[i] = ARGB.fromABGR(result[i]);
        }

        return result;
    }

    public void fillRect(int xs, int ys, int width, int height, int pixel) {
        for (int y = ys; y < ys + height; y++) {
            for (int x = xs; x < xs + width; x++) {
                this.setPixel(x, y, pixel);
            }
        }
    }

    public void copyRect(int startX, int startY, int offsetX, int offsetY, int sizeX, int sizeY, boolean swapX, boolean swapY) {
        this.copyRect(this, startX, startY, startX + offsetX, startY + offsetY, sizeX, sizeY, swapX, swapY);
    }

    public void copyRect(NativeImage target, int sourceX, int sourceY, int targetX, int targetY, int sizeX, int sizeY, boolean swapX, boolean swapY) {
        for (int y = 0; y < sizeY; y++) {
            for (int x = 0; x < sizeX; x++) {
                int dx = swapX ? sizeX - 1 - x : x;
                int dy = swapY ? sizeY - 1 - y : y;
                int source = this.getPixelABGR(sourceX + x, sourceY + y);
                target.setPixelABGR(targetX + dx, targetY + dy, source);
            }
        }
    }

    public Transparency computeTransparency(int x0, int y0, int x1, int y1) {
        this.checkAllocated();
        if (this.format != NativeImage.Format.RGBA) {
            return Transparency.NONE;
        }

        if (x0 >= 0 && y0 >= 0 && x1 <= this.width && y1 <= this.height) {
            if ((long)this.width * this.height * 4L > 2147483647L) {
                throw new IllegalArgumentException("Image of size " + this.width + "x" + this.height + " is too large to compute translucency");
            }

            boolean hasTransparentPixel = false;
            boolean hasTranslucentPixel = false;
            IntBuffer buffer = this.getPixelBytes().asIntBuffer();

            for (int y = y0; y < y1; y++) {
                for (int x = x0; x < x1; x++) {
                    int alpha = ARGB.alpha(buffer.get(x + y * this.width));
                    if (alpha == 0) {
                        hasTransparentPixel = true;
                    } else if (alpha != 255) {
                        hasTranslucentPixel = true;
                    }
                }
            }

            return Transparency.of(hasTransparentPixel, hasTranslucentPixel);
        } else {
            throw new IllegalArgumentException(
                "Cannot compute translucency out of bounds: [" + x0 + ", " + y0 + ", " + x1 + ", " + y1 + "] in " + this.width + "x" + this.height + " image"
            );
        }
    }

    public Transparency computeTransparency() {
        return this.computeTransparency(0, 0, this.width, this.height);
    }

    public enum Format {
        RGBA(4, true, true, true, false, true, 0, 8, 16, 255, 24),
        RGB(3, true, true, true, false, false, 0, 8, 16, 255, 255),
        LUMINANCE_ALPHA(2, false, false, false, true, true, 255, 255, 255, 0, 8),
        LUMINANCE(1, false, false, false, true, false, 0, 0, 0, 0, 255);

        private final int components;
        private final boolean hasRed;
        private final boolean hasGreen;
        private final boolean hasBlue;
        private final boolean hasLuminance;
        private final boolean hasAlpha;
        private final int redOffset;
        private final int greenOffset;
        private final int blueOffset;
        private final int luminanceOffset;
        private final int alphaOffset;

        Format(
            int components,
            boolean hasRed,
            boolean hasGreen,
            boolean hasBlue,
            boolean hasLuminance,
            boolean hasAlpha,
            int redOffset,
            int greenOffset,
            int blueOffset,
            int luminanceOffset,
            int alphaOffset
        ) {
            this.components = components;
            this.hasRed = hasRed;
            this.hasGreen = hasGreen;
            this.hasBlue = hasBlue;
            this.hasLuminance = hasLuminance;
            this.hasAlpha = hasAlpha;
            this.redOffset = redOffset;
            this.greenOffset = greenOffset;
            this.blueOffset = blueOffset;
            this.luminanceOffset = luminanceOffset;
            this.alphaOffset = alphaOffset;
        }

        public int components() {
            return this.components;
        }

        public boolean hasRed() {
            return this.hasRed;
        }

        public boolean hasGreen() {
            return this.hasGreen;
        }

        public boolean hasBlue() {
            return this.hasBlue;
        }

        public boolean hasLuminance() {
            return this.hasLuminance;
        }

        public boolean hasAlpha() {
            return this.hasAlpha;
        }

        public int redOffset() {
            return this.redOffset;
        }

        public int greenOffset() {
            return this.greenOffset;
        }

        public int blueOffset() {
            return this.blueOffset;
        }

        public int luminanceOffset() {
            return this.luminanceOffset;
        }

        public int alphaOffset() {
            return this.alphaOffset;
        }

        public boolean hasLuminanceOrRed() {
            return this.hasLuminance || this.hasRed;
        }

        public boolean hasLuminanceOrGreen() {
            return this.hasLuminance || this.hasGreen;
        }

        public boolean hasLuminanceOrBlue() {
            return this.hasLuminance || this.hasBlue;
        }

        public boolean hasLuminanceOrAlpha() {
            return this.hasLuminance || this.hasAlpha;
        }

        public int luminanceOrRedOffset() {
            return this.hasLuminance ? this.luminanceOffset : this.redOffset;
        }

        public int luminanceOrGreenOffset() {
            return this.hasLuminance ? this.luminanceOffset : this.greenOffset;
        }

        public int luminanceOrBlueOffset() {
            return this.hasLuminance ? this.luminanceOffset : this.blueOffset;
        }

        public int luminanceOrAlphaOffset() {
            return this.hasLuminance ? this.luminanceOffset : this.alphaOffset;
        }

    }
}
