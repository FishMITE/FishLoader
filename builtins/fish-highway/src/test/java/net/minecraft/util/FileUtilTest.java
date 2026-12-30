package net.minecraft.util;

import java.io.IOException;
import java.net.URI;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class FileUtilTest {
    @Test void invalidResourcePaths() {
        for (var path : List.of("", ".", "..", "/x", "a/", "a//x", "a/./x", "a/../x", "a/B", "a\\b", "a:b"))
            assertTrue(FileUtil.decomposePath(path).isError(), path);
        assertThrows(IllegalArgumentException.class, FileUtil::validatePath);
        assertThrows(IllegalArgumentException.class, () -> FileUtil.validatePath("dir", "sub/file"));
        FileUtil.validatePath("dir", "pack.mcmeta");
    }

    @Test void resolvesOnTheRootsFileSystem(@TempDir Path dir) throws IOException {
        var segments = FileUtil.decomposePath("a/b-2/c_1.json").getOrThrow();
        assertEquals(List.of("a", "b-2", "c_1.json"), segments);
        try (var zip = FileSystems.newFileSystem(URI.create("jar:" + dir.resolve("pack.zip").toUri()), Map.of("create", "true"))) {
            for (var root : List.of(dir, zip.getPath("/data"))) {
                var file = FileUtil.resolvePath(root, segments);
                FileUtil.createDirectoriesSafe(file.getParent());
                Files.writeString(file, "value");
                assertEquals("value", Files.readString(root.resolve("a/b-2/c_1.json")));
            }
        }
    }
}
