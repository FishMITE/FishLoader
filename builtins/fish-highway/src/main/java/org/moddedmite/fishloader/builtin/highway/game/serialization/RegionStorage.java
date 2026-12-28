package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Extended dimensions only. Never open a live RegionFile, which can repair short files in place. */
final class RegionStorage {
    static final int MAX_BYTES = 8 << 20;
    private static final int SECTOR = 4096;
    private final Path directory;

    RegionStorage(Path directory) { this.directory = directory; }

    private Path path(int x, int z) throws IOException {
        if (Files.isSymbolicLink(directory)) throw new IOException("Unsafe region directory "+directory);
        Path file = directory.resolve("r."+(x>>5)+"."+(z>>5)+".mca");
        if (!Files.notExists(file,LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Unsafe region "+file);
        return file;
    }

    private static int slot(int x, int z) { return (x&31) | ((z&31)<<5); }

    private static BitSet validate(RandomAccessFile file) throws IOException {
        long length = file.length();
        if (length<8192 || length%SECTOR!=0 || length/SECTOR>2+1024*255)
            throw new IOException("Invalid region length "+length);
        var used = new BitSet();
        used.set(0,2);
        file.seek(0);
        for (int i=0;i<1024;i++) {
            int address = file.readInt();
            if (address==0) continue;
            int start = address>>>8, size = address&255;
            int conflict = used.nextSetBit(start);
            if (start<2 || size==0 || (start+size)*4096L>length || conflict>=0 && conflict<start+size)
                throw new IOException("Bad sector span at slot "+i);
            used.set(start,start+size);
        }
        return used;
    }

    synchronized Optional<byte[]> read(int x, int z) throws IOException {
        Path file = path(x,z);
        if (Files.notExists(file,LinkOption.NOFOLLOW_LINKS)) return Optional.empty();
        try (var in = new RandomAccessFile(file.toFile(),"r")) {
            validate(in);
            in.seek(slot(x,z)*4L);
            int address = in.readInt();
            if (address==0) return Optional.empty();
            in.seek((address>>>8)*4096L);
            int size = in.readInt();
            if (size<2 || size>(address&255)*SECTOR-4 || in.readUnsignedByte()!=2)
                throw new IOException("Invalid extended record at "+x+","+z);
            byte[] payload = new byte[size-1];
            in.readFully(payload);
            return Optional.of(inflate(payload));
        }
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

    /** The caller validates the decoded previous revision before replacement. */
    synchronized void write(int x,int z,byte[] bytes) throws IOException {
        if (bytes.length==0 || bytes.length>MAX_BYTES) throw new IOException("Invalid uncompressed chunk size");
        var compressed = new ByteArrayOutputStream();
        try (var stream = new DeflaterOutputStream(compressed)) { stream.write(bytes); }
        int count = sectors(compressed.size());
        Path file = path(x,z);
        Files.createDirectories(directory);
        var previous = read(x,z);
        Path temp = Files.createTempFile(directory,"highway-", ".tmp");
        try {
            boolean exists = !Files.notExists(file,LinkOption.NOFOLLOW_LINKS);
            if (exists) Files.copy(file,temp,StandardCopyOption.REPLACE_EXISTING);
            try (var out = new RandomAccessFile(temp.toFile(),"rw")) {
                if (!exists) out.setLength(8192);
                var used = validate(out);
                int index = slot(x,z);
                out.seek(index*4L);
                int address = out.readInt();
                if (address!=0) used.clear(address>>>8,(address>>>8)+(address&255));
                if (previous.isPresent() != (address!=0)) throw new IOException("Stale region");
                int start = 2;
                while (true) {
                    start = used.nextClearBit(start);
                    int next = used.nextSetBit(start);
                    if (next<0 || next>=start+count) break;
                    start = next;
                }
                out.seek(4096L*start);
                out.writeInt(compressed.size()+1);
                out.writeByte(2);
                out.write(compressed.toByteArray());
                used.set(start,start+count);
                out.setLength(4096L*used.length());
                out.seek(index*4L);
                out.writeInt((start<<8)|count);
                out.seek(4096L+index*4L);
                out.writeInt((int)(System.currentTimeMillis()/1000));
                validate(out);
                out.getFD().sync();
            }
            Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
