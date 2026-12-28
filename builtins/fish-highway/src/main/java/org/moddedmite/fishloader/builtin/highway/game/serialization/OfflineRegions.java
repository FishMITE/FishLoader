package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;

/** Read-only traversal of extended regions, optionally writing a separate, verified copy. */
public final class OfflineRegions {
    private static final Pattern NAME = Pattern.compile("r[.](-?[0-9]+)[.](-?[0-9]+)[.]mca");
    private OfflineRegions() {}

    @FunctionalInterface public interface Converter {
        byte[] convert(byte[] original,int x,int z) throws IOException;
    }

    public static int convert(Path source, Path target, Converter converter) throws IOException {
        if (Files.notExists(source,LinkOption.NOFOLLOW_LINKS)) return 0;
        if (!Files.isDirectory(source,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe region path "+source);
        int chunks = 0;
        try (var files = Files.newDirectoryStream(source); var cache = new RegionStorage.Cache(2)) {
            var from = new RegionStorage(source,cache);
            var to = target==null ? null : new RegionStorage(target,cache);
            for (var file : files) {
                var match = NAME.matcher(file.getFileName().toString());
                if (!match.matches()) {
                    if (file.getFileName().toString().equals(".DS_Store")) continue;
                    throw new IOException("Unexpected region file or pending recovery "+file);
                }
                int rx = Integer.parseInt(match.group(1)), rz = Integer.parseInt(match.group(2));
                if (!file.getFileName().toString().equals("r."+rx+"."+rz+".mca")
                        || !Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe region "+file);
                var updates = new ArrayList<RegionStorage.Update>();
                var occupied = RegionStorage.occupied(file);
                for (int slot=occupied.nextSetBit(0);slot>=0;slot=occupied.nextSetBit(slot+1)) {
                    int x = Math.addExact(Math.multiplyExact(rx,32),slot&31);
                    int z = Math.addExact(Math.multiplyExact(rz,32),slot>>5);
                    var original = from.read(x,z);
                    if (original.isEmpty()) throw new IOException("Disappearing region record "+file);
                    try {
                        var bytes = converter.convert(original.get(),x,z);
                        if (to!=null) {
                            updates.add(new RegionStorage.Update(new RegionStorage.Pos(x,z),null,bytes));
                            if (updates.size()==8) commit(to,updates);
                        }
                        chunks++;
                    } catch (IOException | RuntimeException error) {
                        throw new IOException(file+" ["+x+","+z+"]: "+error.getMessage(),error);
                    }
                }
                if (!updates.isEmpty()) commit(to,updates);
            }
        }
        return chunks;
    }

    private static void commit(RegionStorage store,List<RegionStorage.Update> updates) throws IOException {
        store.writeBatch(updates);
        for (var update : updates) {
            var pos = update.pos();
            if (!Arrays.equals(store.read(pos.x(),pos.z()).orElseThrow(),update.bytes()))
                throw new IOException("Migration readback failed at "+pos);
        }
        updates.clear();
    }
}
