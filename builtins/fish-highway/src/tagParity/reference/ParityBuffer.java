import io.netty.buffer.ByteBufUtil;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.minecraft.network.RegistryFriendlyByteBuf;

final class ParityBuffer implements AutoCloseable {
    final RegistryFriendlyByteBuf buffer;

    static <T> MappedRegistry<T> registry(ResourceKey<Registry<T>> key) {
        return new net.neoforged.neoforge.registries.BaseMappedRegistry<>(key);
    }

    ParityBuffer(RegistryAccess access, byte[] bytes, ConnectionType connection) {
        buffer = new RegistryFriendlyByteBuf(Unpooled.buffer().writeBytes(bytes), access, connection);
    }

    byte[] bytes() { return ByteBufUtil.getBytes(buffer); }
    int remaining() { return buffer.readableBytes(); }
    public void close() { buffer.release(); }
}
