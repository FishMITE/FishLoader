package net.minecraft.core;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import net.minecraft.resources.Identifier;

public interface ClientAsset {
    Identifier id();

    record DownloadedTexture(Identifier texturePath, String url) implements ClientAsset.Texture {
        @Override
        public Identifier id() {
            return this.texturePath;
        }
    }

    record ResourceTexture(Identifier id, Identifier texturePath) implements ClientAsset.Texture {
        public static final Codec<ClientAsset.ResourceTexture> CODEC = Identifier.CODEC.xmap(ClientAsset.ResourceTexture::new, ClientAsset.ResourceTexture::id);
        public static final MapCodec<ClientAsset.ResourceTexture> DEFAULT_FIELD_CODEC = CODEC.fieldOf("asset_id");


        public ResourceTexture(Identifier texture) {
            this(texture, Identifier.fromNamespaceAndPath(texture.getNamespace(), "textures/" + texture.getPath() + ".png"));
        }
    }

    interface Texture extends ClientAsset {
        Identifier texturePath();
    }
}
