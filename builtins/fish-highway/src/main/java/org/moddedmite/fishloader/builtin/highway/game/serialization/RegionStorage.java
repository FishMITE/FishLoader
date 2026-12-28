package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.zip.*;

/** Extended dimensions only. Never open a live RegionFile, which can repair short files in place. */
final class RegionStorage {
    static final int MAX_BYTES = 8 << 20;
    private static final int SECTOR = 4096;
    private final Path directory;

    private final Cache cache;
    RegionStorage(Path directory) { this(directory,new Cache(1)); }
    RegionStorage(Path directory, Cache cache) { this.directory = directory; this.cache = cache; }

    /** Recheck the R196 session token on the worker immediately before publishing the replacement. */
    record Session(Path lock,long token) {
        static Session open(Path save) throws IOException {
            var file = save.resolve("session.lock");
            try (var in = new DataInputStream(Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS))) {
                return new Session(file,in.readLong());
            }
        }
        void check() throws IOException {
            if (!equals(open(lock.getParent()))) throw new IOException("Lost world session "+lock);
        }
    }

    record Pos(int x,int z) {
        int index() { return (x&31) | ((z&31)<<5); }
    }
    record Update(Pos pos,String expected,byte[] bytes) {}

    static String stamp(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private record Version(Object key, long size, FileTime modified) {
        static Version of(Path file) throws IOException {
            try {
                var a = Files.readAttributes(file,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
                if (!a.isRegularFile()) throw new IOException("Unsafe region "+file);
                return new Version(a.fileKey(),a.size(),a.lastModifiedTime());
            } catch (NoSuchFileException absent) {
                return null;
            }
        }
    }

    private record Header(int[] addresses, BitSet used) {}
    private record Reader(RandomAccessFile file,Version version,Header header) {}

    /** Shared across a save. The writer holds this lock only while publishing the header. */
    static final class Cache implements Closeable {
        private final LinkedHashMap<Path,Reader> readers = new LinkedHashMap<>(16,.75f,true);
        private final int capacity;
        private final Set<Path> publishing = new HashSet<>();
        Cache(int capacity) {
            if (capacity<1) throw new IllegalArgumentException("Invalid cache size");
            this.capacity = capacity;
        }

        void evict(Path path) throws IOException {
            var old = readers.remove(path);
            if (old!=null) old.file.close();
        }

        synchronized int size() { return readers.size(); }

        synchronized byte[] payload(Path path, Pos pos) throws IOException {
            if (!publishing.contains(path) && !Files.notExists(RecoveryJournal.path(path),LinkOption.NOFOLLOW_LINKS))
                throw new IOException("Region needs recovery "+path);
            var version = Version.of(path);
            var reader = readers.get(path);
            if (reader!=null && !reader.version.equals(version)) {
                evict(path);
                reader = null;
            }
            if (version==null) return null;
            if (reader==null) {
                if (readers.size()>=capacity) evict(readers.firstEntry().getKey());
                var in = new RandomAccessFile(path.toFile(),"r");
                try {
                    reader = new Reader(in,version,validate(in));
                    readers.put(path,reader);
                } catch (IOException | RuntimeException e) {
                    in.close();
                    throw e;
                }
            }
            return compressed(reader.file,reader.header.addresses[pos.index()],pos);
        }

        @Override public synchronized void close() throws IOException {
            IOException first = null;
            while (!readers.isEmpty()) {
                try { evict(readers.firstEntry().getKey()); }
                catch (IOException e) {
                    if (first==null) first=e;
                    else first.addSuppressed(e);
                }
            }
            if (first!=null) throw first;
        }
    }

    private Path path(int x, int z) throws IOException {
        if (Files.isSymbolicLink(directory)) throw new IOException("Unsafe region directory "+directory);
        return directory.resolve("r."+(x>>5)+"."+(z>>5)+".mca");
    }

    private static Header validate(RandomAccessFile file) throws IOException {
        return validate(file.length(),RecoveryJournal.header(file));
    }

    private static Header validate(long length,byte[] header) throws IOException {
        if (length<8192 || length%SECTOR!=0 || length/SECTOR>2+2*1024*255)
            throw new IOException("Invalid region length "+length);
        var used = new BitSet();
        used.set(0,2);
        var addresses = new int[1024];
        ByteBuffer.wrap(header).asIntBuffer().get(addresses);
        for (int i=0;i<1024;i++) {
            int address = addresses[i];
            if (address==0) continue;
            int start = address>>>8, size = address&255;
            int conflict = used.nextSetBit(start);
            if (start<2 || size==0 || (start+size)*4096L>length || conflict>=0 && conflict<start+size)
                throw new IOException("Bad sector span at slot "+i);
            used.set(start,start+size);
        }
        return new Header(addresses,used);
    }

    static BitSet occupied(Path path) throws IOException {
        if (Version.of(path)==null || !Files.notExists(RecoveryJournal.path(path),LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Missing region or pending journal "+path);
        try (var file = new RandomAccessFile(path.toFile(),"r")) {
            var header = validate(file);
            var slots = new BitSet(1024);
            for (int i=0;i<1024;i++) if (header.addresses[i]!=0) slots.set(i);
            return slots;
        }
    }

    Optional<byte[]> read(int x, int z) throws IOException {
        var payload = cache.payload(path(x,z),new Pos(x,z));
        return payload==null ? Optional.empty() : Optional.of(inflate(payload));
    }

    private static byte[] compressed(RandomAccessFile in,int address,Pos pos) throws IOException {
        if (address==0) return null;
        in.seek((address>>>8)*4096L);
        int size = in.readInt();
        if (size<2 || size>(address&255)*SECTOR-4 || in.readUnsignedByte()!=2)
            throw new IOException("Invalid extended record at "+pos);
        var payload = new byte[size-1];
        in.readFully(payload);
        return payload;
    }

    private static byte[] inflate(byte[] payload) throws IOException {
        var inflater = new Inflater();
        try {
            inflater.setInput(payload);
            var out = new ByteArrayOutputStream();
            var buffer = new byte[8192];
            while (!inflater.finished()) {
                int count = inflater.inflate(buffer);
                if (count==0 || out.size()+count>MAX_BYTES) throw new IOException("Invalid or oversized region payload");
                out.write(buffer,0,count);
            }
            if (inflater.getRemaining()!=0) throw new IOException("Trailing compressed bytes");
            return out.toByteArray();
        } catch (DataFormatException e) {
            throw new IOException("Corrupt compressed chunk",e);
        } finally {
            inflater.end();
        }
    }

    static int sectors(int bytes) throws IOException {
        if (bytes<=0 || bytes>=255*SECTOR-5) throw new IOException("Invalid compressed chunk length "+bytes);
        return (bytes+5)/SECTOR+1;
    }

    void write(int x,int z,byte[] bytes) throws IOException {
        writeBatch(List.of(new Update(new Pos(x,z),read(x,z).map(RegionStorage::stamp).orElse(null),bytes)));
    }

    /** Compare each record against the bytes validated on the owner thread, then publish one complete MCA. */
    void writeBatch(List<Update> updates) throws IOException {
        writeBatch(updates,null);
    }

    /** Only an owning save may replay a journal. Offline readers must fail closed. */
    void recover(Session session) throws IOException {
        if (Files.notExists(directory,LinkOption.NOFOLLOW_LINKS)) return;
        if (!Files.isDirectory(directory,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe region directory "+directory);
        try (var files = Files.newDirectoryStream(directory,"*.wal")) {
            for (var wal : files) {
                var name = wal.getFileName().toString();
                if (!name.matches("r[.]-?[0-9]+[.]-?[0-9]+[.]wal")) throw new IOException("Unknown journal "+wal);
                var file = wal.resolveSibling(name.replace(".wal",".mca"));
                if (Version.of(file)==null) throw new IOException("Missing journal target "+file);
                session.check();
                try (var data = new RandomAccessFile(file.toFile(),"rw"); var lock = data.getChannel().lock()) {
                    synchronized (cache) {
                        var next = RecoveryJournal.replay(file,data);
                        validate(data.length(),next);
                        session.check();
                        cache.evict(file);
                        RecoveryJournal.install(file,data,next,cache);
                    }
                }
            }
        }
    }

    private static void createEmpty(Path file) throws IOException {
        var temp = Files.createTempFile(file.getParent(),"highway-",".tmp");
        try {
            try (var out = new RandomAccessFile(temp.toFile(),"rw")) {
                out.setLength(8192);
                out.getFD().sync();
            }
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE);
            RecoveryJournal.syncDirectory(file.getParent());
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    void writeBatch(List<Update> updates,Session session) throws IOException {
        var first = updates.getFirst().pos;
        Path file = path(first.x,first.z);
        if (session!=null) session.check();
        Files.createDirectories(directory);
        if (!Files.notExists(RecoveryJournal.path(file),LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Region needs recovery "+file);
        if (Version.of(file)==null) {
            if (updates.stream().anyMatch(u -> u.expected!=null)) throw new IOException("Missing region "+file);
            createEmpty(file);
        }
        try (var out = new RandomAccessFile(file.toFile(),"rw"); var lock = out.getChannel().lock()) {
            var version = Version.of(file);
            byte[] before = RecoveryJournal.header(out);
            var header = validate(out.length(),before);
            var slots = new BitSet(1024);
            for (var update : updates) {
                var pos = update.pos;
                int index = pos.index();
                if ((pos.x>>5)!=(first.x>>5) || (pos.z>>5)!=(first.z>>5) || slots.get(index))
                    throw new IOException("Invalid region batch "+pos);
                slots.set(index);
                var old = compressed(out,header.addresses[index],pos);
                if (!Objects.equals(update.expected,old==null ? null : stamp(inflate(old))))
                    throw new IOException("Stale region record "+pos);
            }
            // Keep every live sector reserved until the entire batch has been committed.
            var next = ByteBuffer.wrap(before.clone());
            for (var update : updates) put(out,header.used,update,next);
            validate(out.length(),next.array());
            out.getFD().sync();
            synchronized (cache) {
                var current = Version.of(file);
                if (current==null || !Objects.equals(version.key,current.key) || current.size!=out.length()
                        || !Arrays.equals(before,RecoveryJournal.header(out)))
                    throw new IOException("Region changed during write "+file);
                if (session!=null) session.check();
                if (!cache.publishing.add(file)) throw new IOException("Concurrent region write "+file);
            }
            try {
                // Reads can still use the old header while the journal is being synced.
                RecoveryJournal.publish(file,out,before,next.array());
                if (session!=null) session.check();
                RecoveryJournal.install(file,out,next.array(),cache);
            } finally {
                synchronized (cache) { cache.publishing.remove(file); }
            }
        }
    }

    private static void put(RandomAccessFile out,BitSet used,Update update,ByteBuffer header) throws IOException {
        if (update.bytes.length==0 || update.bytes.length>MAX_BYTES) throw new IOException("Invalid uncompressed chunk size");
        var compressed = new ByteArrayOutputStream();
        try (var stream = new DeflaterOutputStream(compressed)) { stream.write(update.bytes); }
        int count = sectors(compressed.size());
        int start = 2;
        while (true) {
            start = used.nextClearBit(start);
            int next = used.nextSetBit(start);
            if (next<0 || next>=start+count) break;
            start = next;
        }
        long end = SECTOR*(long)(start+count);
        if (end>SECTOR*(2L+2*1024*255)) throw new IOException("Region too fragmented");
        if (end>out.length()) out.setLength(end);
        out.seek(SECTOR*(long)start);
        out.writeInt(compressed.size()+1);
        out.writeByte(2);
        out.write(compressed.toByteArray());
        used.set(start,start+count);
        int index = update.pos.index();
        header.putInt(index*4,(start<<8)|count);
        header.putInt(SECTOR+index*4,(int)(System.currentTimeMillis()/1000));
    }
}
