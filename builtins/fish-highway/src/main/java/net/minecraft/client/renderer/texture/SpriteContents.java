package net.minecraft.client.renderer.texture;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.Transparency;
import org.apache.logging.log4j.LogManager;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import net.minecraft.client.resources.metadata.animation.AnimationFrame;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import org.apache.logging.log4j.Logger;
import org.moddedmite.fishloader.builtin.highway.game.client.model.AtlasSprites;

public class SpriteContents implements AutoCloseable, AtlasSprites.FrameSequence {
    private static final Logger LOGGER = LogManager.getLogger();
    private final Identifier name;
    private final int width;
    private final int height;
    private final NativeImage originalImage;
    public NativeImage[] byMipLevel;
    final SpriteContents.AnimatedTexture animatedTexture;
    private final List<MetadataSectionType.WithValue<?>> additionalMetadata;
    private final MipmapStrategy mipmapStrategy;
    private final float alphaCutoffBias;
    private final Transparency transparency;

    public SpriteContents(Identifier name, FrameSize frameSize, NativeImage image) {
        this(name, frameSize, image, Optional.empty(), List.of(), Optional.empty());
    }

    public SpriteContents(
        Identifier name,
        FrameSize frameSize,
        NativeImage image,
        Optional<AnimationMetadataSection> animationInfo,
        List<MetadataSectionType.WithValue<?>> additionalMetadata,
        Optional<TextureMetadataSection> textureInfo
    ) {
        this.name = name;
        this.width = frameSize.width();
        this.height = frameSize.height();
        this.additionalMetadata = additionalMetadata;
        this.animatedTexture = animationInfo.<SpriteContents.AnimatedTexture>map(
                animation -> this.createAnimatedTexture(frameSize, image.getWidth(), image.getHeight(), animation)
            )
            .orElse(null);
        this.originalImage = image;
        this.byMipLevel = new NativeImage[]{this.originalImage};
        this.mipmapStrategy = textureInfo.map(TextureMetadataSection::mipmapStrategy).orElse(MipmapStrategy.AUTO);
        this.alphaCutoffBias = textureInfo.map(TextureMetadataSection::alphaCutoffBias).orElse(0.0F);
        this.transparency = image.computeTransparency();
    }

    /// Neo: {@return the original image backing this sprite contents}
    public NativeImage getOriginalImage() {
        return this.originalImage;
    }

    private int getFrameCount() {
        return this.animatedTexture != null ? this.animatedTexture.frames.size() : 1;
    }

    @Override
    public void highway$frames(java.util.function.BiConsumer<Integer, Integer> consumer) {
        if (animatedTexture != null) animatedTexture.frames.forEach(frame -> consumer.accept(frame.index, frame.time));
    }

    public boolean isAnimated() {
        return this.getFrameCount() > 1;
    }

    public Transparency transparency() {
        return this.transparency;
    }

    private SpriteContents.AnimatedTexture createAnimatedTexture(
        FrameSize frameSize, int fullWidth, int fullHeight, AnimationMetadataSection metadata
    ) {
        int frameRowSize = fullWidth / frameSize.width();
        int frameColumnSize = fullHeight / frameSize.height();
        int totalFrameCount = frameRowSize * frameColumnSize;
        int defaultFrameTime = metadata.defaultFrameTime();
        List<SpriteContents.FrameInfo> frames;
        if (metadata.frames().isEmpty()) {
            frames = new ArrayList<>(totalFrameCount);

            for (int i = 0; i < totalFrameCount; i++) {
                frames.add(new SpriteContents.FrameInfo(i, defaultFrameTime));
            }
        } else {
            List<AnimationFrame> metadataFrames = metadata.frames().get();
            frames = new ArrayList<>(metadataFrames.size());

            for (AnimationFrame frame : metadataFrames) {
                frames.add(new SpriteContents.FrameInfo(frame.index(), frame.timeOr(defaultFrameTime)));
            }

            int index = 0;
            IntSet usedFrameIndices = new IntOpenHashSet();

            for (Iterator<SpriteContents.FrameInfo> iterator = frames.iterator(); iterator.hasNext(); index++) {
                SpriteContents.FrameInfo frame = iterator.next();
                boolean isValid = true;
                if (frame.time <= 0) {
                    LOGGER.warn("Invalid frame duration on sprite {} frame {}: {}", this.name, index, frame.time);
                    isValid = false;
                }

                if (frame.index < 0 || frame.index >= totalFrameCount) {
                    LOGGER.warn("Invalid frame index on sprite {} frame {}: {}", this.name, index, frame.index);
                    isValid = false;
                }

                if (isValid) {
                    usedFrameIndices.add(frame.index);
                } else {
                    iterator.remove();
                }
            }

            int[] unusedFrameIndices = IntStream.range(0, totalFrameCount).filter(i -> !usedFrameIndices.contains(i)).toArray();
            if (unusedFrameIndices.length > 0) {
                LOGGER.warn("Unused frames in sprite {}: {}", this.name, Arrays.toString(unusedFrameIndices));
            }
        }

        return frames.size() <= 1 ? null : new SpriteContents.AnimatedTexture(List.copyOf(frames), frameRowSize, metadata.interpolatedFrames());
    }

    public int width() {
        return this.width;
    }

    public int height() {
        return this.height;
    }

    public Identifier name() {
        return this.name;
    }

    public IntList getUniqueFrames() {
        return this.animatedTexture != null ? this.animatedTexture.getUniqueFrames() : IntList.of(1);
    }

    public <T> Optional<T> getAdditionalMetadata(MetadataSectionType<T> type) {
        for (MetadataSectionType.WithValue<?> metadata : this.additionalMetadata) {
            Optional<T> result = metadata.unwrapToType(type);
            if (result.isPresent()) {
                return result;
            }
        }

        return Optional.empty();
    }

    @Override
    public void close() {
        for (NativeImage image : this.byMipLevel) {
            image.close();
        }
    }

    @Override
    public String toString() {
        return "SpriteContents{name=" + this.name + ", frameCount=" + this.getFrameCount() + ", height=" + this.height + ", width=" + this.width + "}";
    }

    public boolean isTransparent(int frame, int x, int y) {
        int actualX = x;
        int actualY = y;
        if (this.animatedTexture != null) {
            actualX += this.animatedTexture.getFrameX(frame) * this.width;
            actualY += this.animatedTexture.getFrameY(frame) * this.height;
        }

        return ARGB.alpha(this.originalImage.getPixel(actualX, actualY)) == 0;
    }

    public Transparency computeTransparency(float u0, float v0, float u1, float v1) {
        if (this.transparency.isOpaque()) {
            return this.transparency;
        }

        if (u0 == 0.0F && v0 == 0.0F && u1 == 1.0F && v1 == 1.0F) {
            return this.transparency;
        }

        int x0 = Mth.floor(u0 * this.width);
        int y0 = Mth.floor(v0 * this.height);
        int x1 = Mth.ceil(u1 * this.width);
        int y1 = Mth.ceil(v1 * this.height);
        if (this.animatedTexture == null) {
            return this.originalImage.computeTransparency(x0, y0, x1, y1);
        }

        IntList uniqueFrames = this.animatedTexture.uniqueFrames;
        Transparency transparency = Transparency.NONE;

        for (int i = 0; i < uniqueFrames.size(); i++) {
            int frame = uniqueFrames.getInt(i);
            int frameX = this.animatedTexture.getFrameX(frame) * this.width;
            int frameY = this.animatedTexture.getFrameY(frame) * this.height;
            transparency = transparency.or(this.originalImage.computeTransparency(frameX + x0, frameY + y0, frameX + x1, frameY + y1));
        }

        return transparency;
    }

    class AnimatedTexture {
        private final List<SpriteContents.FrameInfo> frames;
        private final IntList uniqueFrames;
        private final int frameRowSize;
        private final boolean interpolateFrames;

        private AnimatedTexture(List<SpriteContents.FrameInfo> frames, int frameRowSize, boolean interpolateFrames) {
            this.frames = frames;
            this.frameRowSize = frameRowSize;
            this.interpolateFrames = interpolateFrames;
            this.uniqueFrames = IntArrayList.toList(frames.stream().mapToInt(SpriteContents.FrameInfo::index).distinct());
        }

        int getFrameX(int index) {
            return index % this.frameRowSize;
        }

        int getFrameY(int index) {
            return index / this.frameRowSize;
        }

        public IntList getUniqueFrames() {
            return this.uniqueFrames;
        }
    }

    private record FrameInfo(int index, int time) {}
}
