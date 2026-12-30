import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.minecraft.network.RegistryFriendlyByteBuf;

final class ParityBuffer implements AutoCloseable {
    private final ByteArrayOutputStream output = new ByteArrayOutputStream();
    private final ByteArrayInputStream input;
    final RegistryFriendlyByteBuf buffer;

    static <T> MappedRegistry<T> registry(ResourceKey<Registry<T>> key) {
        return new MappedRegistry<>(key, com.mojang.serialization.Lifecycle.stable());
    }

    ParityBuffer(RegistryAccess access, byte[] bytes, ConnectionType connection) {
        input = new ByteArrayInputStream(bytes);
        buffer = bytes.length == 0 ? new RegistryFriendlyByteBuf(new DataOutputStream(output), access, connection)
                : new RegistryFriendlyByteBuf(new DataInputStream(input), access, connection);
    }

    byte[] bytes() { return output.toByteArray(); }
    int remaining() { return input.available(); }
    public void close() {}
}
