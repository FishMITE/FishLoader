package net.minecraft.client.renderer.texture.atlas;

import com.mojang.blaze3d.platform.NativeImage;
import org.apache.logging.log4j.LogManager;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.metadata.MetadataSectionType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.util.Mth;
import org.apache.logging.log4j.Logger;

import net.neoforged.neoforge.client.extensions.SpriteResourceLoaderExtension;

@FunctionalInterface
public interface SpriteResourceLoader extends SpriteResourceLoaderExtension {
    Logger LOGGER = LogManager.getLogger();

    static SpriteResourceLoader create(Set<MetadataSectionType<?>> additionalMetadataSections) {
        return (spriteLocation, resource, constructor) -> {
            Optional<AnimationMetadataSection> animationInfo;
            Optional<TextureMetadataSection> textureInfo;
            List<MetadataSectionType.WithValue<?>> additionalMetadata;
            try {
                ResourceMetadata metadata = resource.metadata();
                animationInfo = metadata.getSection(AnimationMetadataSection.TYPE);
                textureInfo = metadata.getSection(TextureMetadataSection.TYPE);
                additionalMetadata = metadata.getTypedSections(additionalMetadataSections);
            } catch (Exception e) {
                LOGGER.error("Unable to parse metadata from {}", spriteLocation, e);
                return null;
            }

            NativeImage image;
            try (InputStream is = resource.open()) {
                image = NativeImage.read(is);
            } catch (IOException e) {
                LOGGER.error("Using missing texture, unable to load {}", spriteLocation, e);
                return null;
            }

            FrameSize frameSize;
            if (animationInfo.isPresent()) {
                frameSize = animationInfo.get().calculateFrameSize(image.getWidth(), image.getHeight());
                if (!Mth.isMultipleOf(image.getWidth(), frameSize.width()) || !Mth.isMultipleOf(image.getHeight(), frameSize.height())) {
                    LOGGER.error(
                        "Image {} size {},{} is not multiple of frame size {},{}",
                        spriteLocation,
                        image.getWidth(),
                        image.getHeight(),
                        frameSize.width(),
                        frameSize.height()
                    );
                    image.close();
                    return null;
                }
            } else {
                frameSize = new FrameSize(image.getWidth(), image.getHeight());
            }

            try {
                var contents = constructor.create(spriteLocation, frameSize, image, animationInfo, additionalMetadata, textureInfo);
                if (contents == null) image.close();
                return contents;
            } catch (Throwable failure) {
                image.close();
                throw failure;
            }
        };
    }

    default SpriteContents loadSprite(Identifier spriteLocation, Resource resource) {
        return this.loadSprite(spriteLocation, resource, SpriteContents::new);
    }
}
