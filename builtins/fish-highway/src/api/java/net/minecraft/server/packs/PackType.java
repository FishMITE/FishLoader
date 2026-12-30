package net.minecraft.server.packs;



public enum PackType {
    CLIENT_RESOURCES("assets"),
    SERVER_DATA("data");

    private final String directory;

    PackType(String directory) {
        this.directory = directory;
    }

    public String getDirectory() {
        return this.directory;
    }

    /// Neo: {@return the serialized name of this pack type}
    public String getSerializedName() {
        return this.name().toLowerCase(java.util.Locale.ROOT);
    }
}
