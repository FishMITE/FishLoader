package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RecoveryJournalTest {
    @TempDir Path dir;

    private RegionStorage.Session session() throws IOException {
        Files.write(dir.resolve("session.lock"),new byte[8]);
        return RegionStorage.Session.open(dir);
    }

    private Path interrupted(RegionStorage store,int prefix) throws IOException {
        var file = dir.resolve("r.-1.0.mca");
        store.write(-32,0,new byte[]{1});
        store.write(-1,31,new byte[]{2});
        var before = Files.readAllBytes(file);
        store.writeBatch(List.of(new RegionStorage.Update(new RegionStorage.Pos(-32,0),RegionStorage.stamp(new byte[]{1}),new byte[]{3}),
                new RegionStorage.Update(new RegionStorage.Pos(-1,31),RegionStorage.stamp(new byte[]{2}),new byte[]{4})));
        try (var out = new RandomAccessFile(file.toFile(),"rw")) {
            var next = RecoveryJournal.header(out);
            var old = Arrays.copyOf(before,8192);
            assertNotEquals(ByteBuffer.wrap(old).getInt(),ByteBuffer.wrap(next).getInt());
            out.seek(0);
            out.write(old);
            assertArrayEquals(before,Arrays.copyOf(Files.readAllBytes(file),before.length));
            RecoveryJournal.publish(file,out,old,next);
            out.seek(0);
            out.write(next,0,prefix);
        }
        return file;
    }

    @Test void replaysBeforeDuringAndAfterHeaderWrite() throws IOException {
        for (int prefix : List.of(0,4,4095,8192)) {
            dir = Files.createTempDirectory(dir,"pass");
            var store = new RegionStorage(dir);
            var file = interrupted(store,prefix);
            assertThrows(IOException.class,() -> store.read(-32,0));
            store.recover(session());
            assertFalse(Files.exists(RecoveryJournal.path(file)));
            store.recover(session());
            assertArrayEquals(new byte[]{3},store.read(-32,0).orElseThrow());
            assertArrayEquals(new byte[]{4},store.read(-1,31).orElseThrow());
            var size = Files.size(file);
            for (int i=0;i<12;i++) store.write(-32,0,new byte[]{(byte)i});
            assertEquals(size,Files.size(file));
        }
    }

    @Test void refusesDamagedJournalSectorOrForeignHeaderAndRetainsEvidence() throws IOException {
        for (int offset : List.of(-1,7,4*4096+7)) {
            dir = Files.createTempDirectory(dir,"pass");
            var store = new RegionStorage(dir);
            var file = interrupted(store,0);
            var session = session();
            try (var out = new RandomAccessFile((offset<0 ? RecoveryJournal.path(file) : file).toFile(),"rw")) {
                out.seek(Math.max(0,offset));
                out.writeByte(123);
            }
            var before = Files.readAllBytes(file);
            assertThrows(IOException.class,() -> store.recover(session));
            assertArrayEquals(before,Files.readAllBytes(file));
            assertTrue(Files.exists(RecoveryJournal.path(file)));
        }
    }
}
