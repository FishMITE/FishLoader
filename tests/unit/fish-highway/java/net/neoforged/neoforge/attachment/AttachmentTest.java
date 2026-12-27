package net.neoforged.neoforge.attachment;

import com.mojang.serialization.Codec;
import net.minecraft.core.Registry;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class AttachmentTest {
    static class Owner extends AttachmentHolder {
        int changes;
        @Override public void syncData(AttachmentType<?> type) { changes++; }
    }

    @Test void isolatedLazyValues() {
        var type = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, "first:mana",
                AttachmentType.builder(() -> new ArrayList<Integer>()).build());
        var other = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, "second:mana",
                AttachmentType.builder(() -> 2).build());
        Supplier<AttachmentType<ArrayList<Integer>>> key = () -> type;
        var a = new Owner();
        var b = new Owner();
        assertTrue(a.getExistingData(key).isEmpty());
        assertFalse(a.hasAttachments());
        assertEquals(0, a.changes);
        var list = a.getData(key);
        assertSame(list, a.getData(type));
        assertNotSame(list, b.getData(type));
        assertEquals(1, a.changes);
        assertNull(a.setData(other, 5));
        assertSame(list, a.removeData(key));
        assertEquals(5, a.removeData(other));
        assertFalse(a.hasAttachments());
        assertEquals(4, a.changes);
    }

    @Test void fieldExposesRealOwner() {
        var owner = new Owner();
        var field = new AttachmentHolder.AsField(owner);
        var type = Registry.register(NeoForgeRegistries.ATTACHMENT_TYPES, "test:owner",
                AttachmentType.builder(holder -> holder).build());
        assertSame(owner, field.getData(type));
        assertEquals(1, owner.changes);
        assertThrows(NullPointerException.class, () -> field.setData(type, null));
        assertSame(owner, field.getData(type));
    }

    @Test void checksRegistrationAndBuilder() {
        var builder = AttachmentType.builder(() -> 0);
        assertThrows(IllegalStateException.class, builder::copyOnDeath);
        assertThrows(IllegalStateException.class, () -> builder.copyHandler((v,h,p) -> v));
        var codec = Codec.INT.fieldOf("value");
        var type = builder.serialize(codec, v -> v != 0).copyOnDeath().build();
        assertThrows(IllegalStateException.class, () -> builder.serialize(codec));
        assertTrue(type.copyOnDeath);
        assertFalse(type.serializer.write(0, null));
        assertThrows(IllegalArgumentException.class, () -> new Owner().getData(type));
    }
}
