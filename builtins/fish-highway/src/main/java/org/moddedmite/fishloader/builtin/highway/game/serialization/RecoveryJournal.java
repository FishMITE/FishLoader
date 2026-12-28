package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.security.*;
import java.util.*;

/** Redo log for a single region. A published log commits exactly one old -> new header transition. */
final class RecoveryJournal {
    static final int HEADER = 8192;
    private static final int MAGIC = 0x46574131; // FWA1
    private static final int LENGTH = 4 + 8 + 2*HEADER + 32;

    private RecoveryJournal() {}

    static Path path(Path mca) {
        return mca.resolveSibling(mca.getFileName().toString().replace(".mca",".wal"));
    }

    static byte[] header(RandomAccessFile file) throws IOException {
        var bytes = new byte[HEADER];
        file.seek(0);
        file.readFully(bytes);
        return bytes;
    }

    // Bind the log to this region, the exact transition and the new sectors, including their framing.
    private static byte[] digest(Path file,RandomAccessFile data,byte[] journal) throws IOException {
        MessageDigest sha;
        try { sha = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
        sha.update(file.getFileName().toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
        sha.update(journal,0,LENGTH-32);
        var buffer = ByteBuffer.wrap(journal);
        byte[] sector = new byte[4096];
        for (int i=12;i<12+4096;i+=4) {
            int address = buffer.getInt(i+HEADER);
            if (address==buffer.getInt(i)) continue;
            if ((address>>>8)<2 || (address&255)==0) throw new IOException("Invalid WAL sector");
            data.seek((address>>>8)*4096L);
            for (int n=address&255;n>0;n--) {
                data.readFully(sector);
                sha.update(sector);
            }
        }
        return sha.digest();
    }

    static void syncDirectory(Path directory) throws IOException {
        // Java's Windows provider does not support opening directories as channels.
        if (File.separatorChar=='\\') return;
        try (var channel = FileChannel.open(directory,StandardOpenOption.READ)) {
            channel.force(true);
        }
    }

    static void publish(Path file,RandomAccessFile data,byte[] before,byte[] after) throws IOException {
        var wal = path(file);
        if (!Files.notExists(wal,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unresolved journal "+wal);
        var buffer = ByteBuffer.allocate(LENGTH).putInt(MAGIC).putLong(data.length()).put(before).put(after);
        buffer.put(digest(file,data,buffer.array()));
        var temp = Files.createTempFile(file.getParent(),"highway-wal-",".tmp");
        try {
            try (var out = new RandomAccessFile(temp.toFile(),"rw")) {
                out.write(buffer.array());
                out.getFD().sync();
            }
            Files.move(temp,wal,StandardCopyOption.ATOMIC_MOVE);
            syncDirectory(file.getParent());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    static byte[] replay(Path file,RandomAccessFile data) throws IOException {
        var wal = path(file);
        if (!Files.isRegularFile(wal,LinkOption.NOFOLLOW_LINKS) || Files.size(wal)!=LENGTH)
            throw new IOException("Invalid journal "+wal);
        byte[] bytes = Files.readAllBytes(wal);
        var buffer = ByteBuffer.wrap(bytes);
        if (bytes.length!=LENGTH || buffer.getInt()!=MAGIC || buffer.getLong()!=data.length()
                || !Arrays.equals(digest(file,data,bytes),Arrays.copyOfRange(bytes,LENGTH-32,LENGTH)))
            throw new IOException("Damaged journal or sector data "+wal);
        var old = new byte[HEADER];
        var next = new byte[HEADER];
        buffer.get(old).get(next);
        var current = header(data);
        for (int i=0;i<HEADER;i++)
            if (current[i]!=old[i] && current[i]!=next[i]) throw new IOException("Unrelated region header "+wal);
        return next;
    }

    static void install(Path file, RandomAccessFile data, byte[] next, RegionStorage.Cache cache) throws IOException {
        synchronized (cache) {
            cache.evict(file);
            data.seek(0);
            data.write(next);
        }
        data.getFD().sync();
        Files.delete(path(file));
        syncDirectory(file.getParent());
    }
}
