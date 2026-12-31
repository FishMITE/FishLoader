package net.minecraft.core.particles;

import java.io.*;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ParticleBurstTest {
    @Test void directedAndRandomParticlesRoundTrip() throws IOException {
        var id = Identifier.parse("minecraft:flame");
        var codec = Particles.burstCodec();
        var bytes = new ByteArrayOutputStream();
        var writer = StreamCodec.IO.writing(new DataOutputStream(bytes));
        codec.encode(writer, new Particles.Burst(id, -1, 1, 2, 3, 0, 0, 0, -1, 0.5, 2, new byte[]{42}));
        codec.encode(writer, new Particles.Burst(id, 0, 4, 5, 6, 8, 0.1, 0.2, 0, 0, 0, new byte[0]));
        var input = new ByteArrayInputStream(bytes.toByteArray());
        var reader = StreamCodec.IO.reading(new DataInputStream(input));
        var directed = codec.decode(reader);
        assertEquals(0, directed.count());
        assertEquals(-1, directed.vx());
        assertEquals(0.5, directed.vy());
        assertEquals(2, directed.vz());
        assertArrayEquals(new byte[]{42}, directed.args());
        var burst = codec.decode(reader);
        assertEquals(8, burst.count());
        assertEquals(0.1, burst.spread());
        assertEquals(0.2, burst.speed());
        assertEquals(0, input.available());
    }

    @Test void rejectsNonFiniteMotion() {
        assertThrows(IllegalArgumentException.class, () -> new Particles.Burst(
                Identifier.parse("minecraft:flame"), 0, 1, 2, 3, 0, 0, 0, 1, Double.NaN, 0, new byte[0]));
    }
}
