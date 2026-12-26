package net.xiaoyu233.fml.reload.utils;

/** Packet 97 stores x, y, z, a one-, two- or four-byte big-endian block ID, and metadata. */
public final class MultiBlockChanges {
    private static final int LEGACY = 5;
    private static final int EXTENDED = 6;

    private MultiBlockChanges() {}

    public static byte[] encode(byte[] vanilla, byte[] highBytes) {
        if (highBytes == null) return vanilla;

        byte[] result = new byte[highBytes.length * EXTENDED];
        for (int i = 0; i < highBytes.length; i++) {
            int src = i * LEGACY;
            int dst = i * EXTENDED;
            System.arraycopy(vanilla, src, result, dst, 3);
            result[dst + 3] = highBytes[i];
            result[dst + 4] = vanilla[src + 3];
            result[dst + 5] = vanilla[src + 4];
        }
        return result;
    }

    public static byte[] encodeWide(byte[] vanilla, int[] high) {
        if (high == null) return vanilla;
        var out = java.nio.ByteBuffer.allocate(high.length * 8);
        for (int i = 0; i < high.length; i++) {
            int start = i * LEGACY;
            out.put(vanilla, start, 3).putInt(high[i] << 8 | (vanilla[start + 3] & 255)).put(vanilla[start + 4]);
        }
        return out.array();
    }

    public static void decode(byte[] bytes, int count, int chunkX, int chunkZ, Update update) {
        // There is no version flag. Partial records cannot be distinguished safely.
        if (bytes == null || count <= 0 || bytes.length % count != 0) return;
        int size = bytes.length / count;
        if (size != LEGACY && size != EXTENDED && size != 8) return;

        for (int offset = 0; offset < bytes.length; offset += size) {
            int x = chunkX * 16 + (bytes[offset] & 255);
            int y = bytes[offset + 1] & 255;
            int z = chunkZ * 16 + (bytes[offset + 2] & 255);
            int id = bytes[offset + 3] & 255;
            for (int i = 4; i < size - 1; i++) id = (id << 8) | (bytes[offset + i] & 255);
            update.apply(x, y, z, id, bytes[offset + size - 1] & 255);
        }
    }

    @FunctionalInterface
    public interface Update {
        void apply(int x, int y, int z, int blockId, int metadata);
    }
}
