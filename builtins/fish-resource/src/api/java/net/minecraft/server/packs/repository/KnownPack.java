package net.minecraft.server.packs.repository;

import net.minecraft.network.Utf8String;
import net.minecraft.network.codec.StreamCodec;

public record KnownPack(String namespace, String id, String version) {
    public static final StreamCodec<StreamCodec.IO, KnownPack> STREAM_CODEC = StreamCodec.composite(
        Utf8String.STRING_UTF8,
        KnownPack::namespace,
        Utf8String.STRING_UTF8,
        KnownPack::id,
        Utf8String.STRING_UTF8,
        KnownPack::version,
        KnownPack::new
    );
    public static final String VANILLA_NAMESPACE = "minecraft";

    public static KnownPack vanilla(String id) {
        return new KnownPack("minecraft", id, net.minecraft.SharedConstants.getCurrentVersion().id());
    }

    public boolean isVanilla() {
        return this.namespace.equals("minecraft");
    }

    @Override
    public String toString() {
        return this.namespace + ":" + this.id + ":" + this.version;
    }
}
