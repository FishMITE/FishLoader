package net.minecraft.util;

import com.mojang.serialization.DataResult;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

public class FileUtil {
    private static final Pattern STRICT_PATH_SEGMENT_CHECK = Pattern.compile("[-._a-z0-9]+");

    public static DataResult<List<String>> decomposePath(String path) {
        int segmentEnd = path.indexOf(47);
        if (segmentEnd == -1) {
            return switch (path) {
                case "", ".", ".." -> DataResult.error(() -> "Invalid path '" + path + "'");
                default -> !containsAllowedCharactersOnly(path) ? DataResult.error(() -> "Invalid path '" + path + "'") : DataResult.success(List.of(path));
            };
        } else {
            List<String> result = new ArrayList<>();
            int segmentStart = 0;
            boolean lastSegment = false;

            while (true) {
                String segment = path.substring(segmentStart, segmentEnd);
                switch (segment) {
                    case "":
                    case ".":
                    case "..":
                        return DataResult.error(() -> "Invalid segment '" + segment + "' in path '" + path + "'");
                }

                if (!containsAllowedCharactersOnly(segment)) {
                    return DataResult.error(() -> "Invalid segment '" + segment + "' in path '" + path + "'");
                }

                result.add(segment);
                if (lastSegment) {
                    return DataResult.success(result);
                }

                segmentStart = segmentEnd + 1;
                segmentEnd = path.indexOf(47, segmentStart);
                if (segmentEnd == -1) {
                    segmentEnd = path.length();
                    lastSegment = true;
                }
            }
        }
    }

    public static Path resolvePath(Path root, List<String> segments) {
        int size = segments.size();

        return switch (size) {
            case 0 -> root;
            case 1 -> root.resolve(segments.get(0));
            default -> {
                String[] rest = new String[size - 1];

                for (int i = 1; i < size; i++) {
                    rest[i - 1] = segments.get(i);
                }

                yield root.resolve(root.getFileSystem().getPath(segments.get(0), rest));
            }
        };
    }

    private static boolean containsAllowedCharactersOnly(String segment) {
        return STRICT_PATH_SEGMENT_CHECK.matcher(segment).matches();
    }

    public static boolean isValidPathSegment(String segment) {
        return !segment.equals("..") && !segment.equals(".") && containsAllowedCharactersOnly(segment);
    }

    public static void validatePath(String... path) {
        if (path.length == 0) {
            throw new IllegalArgumentException("Path must have at least one element");
        }

        for (String segment : path) {
            if (!isValidPathSegment(segment)) {
                throw new IllegalArgumentException("Illegal segment " + segment + " in path " + Arrays.toString(path));
            }
        }
    }

    public static void createDirectoriesSafe(Path dir) throws IOException {
        Files.createDirectories(Files.exists(dir) ? dir.toRealPath() : dir);
    }

    public static boolean isEmptyPath(Path path) {
        return path.getNameCount() == 1 && path.getFileName().toString().isEmpty();
    }
}
