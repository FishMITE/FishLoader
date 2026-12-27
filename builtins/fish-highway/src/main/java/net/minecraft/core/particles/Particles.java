package net.minecraft.core.particles;

import java.io.*;
import net.minecraft.*;
import net.minecraft.resources.Identifier;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import static net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE;

public final class Particles {
    private record Burst(Identifier key, int dimension, double x, double y, double z, int count,
                         double spread, double speed, byte[] args) implements CustomPacketPayload {
        static final Type<Burst> ID = new Type<>(Identifier.parse("fish:particles"));
        public Type<Burst> type() { return ID; }
        Burst {
            if (!Double.isFinite(x+y+z+spread+speed) || count < 1 || count > 256 || spread < 0 || speed < 0
                    || args.length > 2048) throw new IllegalArgumentException("Invalid particle burst");
        }
    }

    @SuppressWarnings("unchecked")
    public static <T extends ParticleOptions> void sendParticles(WorldServer world, T options, double x, double y,
            double z, int count, double spread, double speed) {
        var type = (ParticleType<T>)options.getType();
        var id = java.util.Objects.requireNonNull(PARTICLE_TYPE.getKey(type));
        var bytes = new ByteArrayOutputStream();
        try { type.write(new DataOutputStream(bytes), options); }
        catch (IOException ex) { throw new UncheckedIOException(ex); }
        PacketDistributor.sendToPlayersNear(world, null, x,y,z,32,
                new Burst(id, world.provider.dimensionId,x,y,z,count,spread,speed,bytes.toByteArray()));
    }

    public static void register(PayloadRegistrar registrar) {
        if (PARTICLE_TYPE.keySet().isEmpty()) return;
        StreamCodec<StreamCodec.IO,Burst> codec = StreamCodec.ofIO((out, b) -> {
            out.writeUTF(b.key.toString());
            out.writeInt(b.dimension);
            out.writeDouble(b.x);
            out.writeDouble(b.y);
            out.writeDouble(b.z);
            out.writeInt(b.count);
            out.writeDouble(b.spread);
            out.writeDouble(b.speed);
            out.writeShort(b.args.length);
            out.write(b.args);
        }, in -> {
            var key = Identifier.parse(in.readUTF());
            int dimension = in.readInt();
            double x = in.readDouble(), y = in.readDouble(), z = in.readDouble();
            int count = in.readInt();
            double spread = in.readDouble(), speed = in.readDouble();
            int size = in.readUnsignedShort();
            if (size > 2048) throw new IOException("Oversized particle options");
            byte[] args = new byte[size];
            in.readFully(args);
            return new Burst(key, dimension,x,y,z,count,spread,speed,args);
        });
        registrar.optional().playToClient(Burst.ID, codec, (b, ctx) -> Client.show(b));
    }

    private static final class Client {
        static void show(Burst b) {
            var level = Minecraft.getMinecraft().theWorld;
            var type = PARTICLE_TYPE.getValue(b.key);
            if (level == null || level.provider.dimensionId != b.dimension || type == null) return;
            ParticleOptions options;
            try (var input = new DataInputStream(new ByteArrayInputStream(b.args))) {
                options = type.read(input);
                if (input.available() != 0 || options == null || options.getType() != type) return;
            } catch (IOException | IllegalArgumentException ignored) { return; }
            var r = level.rand;
            for (int i = 0; i < b.count; i++)
                net.minecraft.client.particle.ClientParticles.addParticle(options,
                        b.x+r.nextGaussian()*b.spread,b.y+r.nextGaussian()*b.spread,b.z+r.nextGaussian()*b.spread,
                        r.nextGaussian()*b.speed,r.nextGaussian()*b.speed,r.nextGaussian()*b.speed);
        }
    }
}
