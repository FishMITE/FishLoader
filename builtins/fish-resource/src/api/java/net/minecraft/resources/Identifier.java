package net.minecraft.resources;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * Immutable namespaced resource name. Parsing checks the identifier alphabet,
 * not whether a path is safe to open on a filesystem.
 */
public final class Identifier implements Comparable<Identifier>, net.neoforged.neoforge.common.extensions.IdentifierExtension {
    public static final char NAMESPACE_SEPARATOR = ':';
    public static final String DEFAULT_NAMESPACE = "minecraft";
    public static final String REALMS_NAMESPACE = "realms";

    public static final Codec<Identifier> CODEC = Codec.STRING.comapFlatMap(Identifier::read, Identifier::toString);

    public static DataResult<Identifier> read(String value) {
        var id = tryParse(value);
        return id == null ? DataResult.error(() -> "Invalid identifier: " + value) : DataResult.success(id);
    }

    public static final net.minecraft.network.codec.StreamCodec<net.minecraft.network.codec.StreamCodec.IO, Identifier>
            STREAM_CODEC = net.minecraft.network.Utf8String.STRING_UTF8.map(Identifier::parse, Identifier::toString);

    private final String namespace;
    private final String path;

    private Identifier(String namespace, String path) {
        this.namespace = namespace;
        this.path = path;
    }

    public static Identifier fromNamespaceAndPath(String namespace, String path) {
        if (!isValidNamespace(namespace)) throw new IllegalArgumentException("Invalid namespace: " + namespace);
        if (!isValidPath(path)) throw new IllegalArgumentException("Invalid path: " + path);
        return new Identifier(namespace, path);
    }

    public static Identifier withDefaultNamespace(String path) {
        return fromNamespaceAndPath(DEFAULT_NAMESPACE, path);
    }

    public static Identifier parse(String value) {
        return bySeparator(value, NAMESPACE_SEPARATOR);
    }

    public static Identifier tryParse(String value) {
        return tryBySeparator(value, NAMESPACE_SEPARATOR);
    }

    public static Identifier tryBuild(String namespace, String path) {
        return isValidNamespace(namespace) && isValidPath(path) ? new Identifier(namespace, path) : null;
    }

    public static Identifier bySeparator(String value, char separator) {
        Identifier result = tryBySeparator(value, separator);
        if (result == null) throw new IllegalArgumentException("Invalid identifier: " + value);
        return result;
    }

    public static Identifier tryBySeparator(String value, char separator) {
        if (value == null) return null;
        int split = value.indexOf(separator);
        String namespace = split <= 0 ? DEFAULT_NAMESPACE : value.substring(0, split);
        return tryBuild(namespace, value.substring(split + 1));
    }

    public String getNamespace() {
        return namespace;
    }

    public String getPath() {
        return path;
    }

    public Identifier withPath(String path) {
        return fromNamespaceAndPath(namespace, path);
    }

    public Identifier withPath(UnaryOperator<String> operation) {
        return withPath(operation.apply(path));
    }

    public Identifier withPrefix(String prefix) {
        return withPath(prefix + path);
    }

    public Identifier withSuffix(String suffix) {
        return withPath(path + suffix);
    }

    public Path resolveAgainst(Path root) {
        Path resultingPath = root.resolve(this.getNamespace(), this.getPath());
        Path normalizedPath = resultingPath.normalize();
        Path normalizedRoot = root.normalize();
        if (!normalizedPath.startsWith(normalizedRoot)) {
            throw new IllegalStateException(
                String.format(Locale.ROOT, "Identifier \"%s\" tried to access path \"%s\" from root \"%s\"", this, normalizedPath, normalizedRoot)
            );
        } else {
            return resultingPath;
        }
    }

    public String toDebugFileName() {
        return namespace + '_' + path.replace('/', '_');
    }

    public String toLanguageKey() {
        return namespace + '.' + path;
    }

    public String toShortLanguageKey() {
        return DEFAULT_NAMESPACE.equals(namespace) ? path : toLanguageKey();
    }

    public String toShortString() {
        return DEFAULT_NAMESPACE.equals(namespace) ? path : toString();
    }

    public String toLanguageKey(String prefix) {
        return prefix + '.' + toLanguageKey();
    }

    public String toLanguageKey(String prefix, String suffix) {
        return toLanguageKey(prefix) + '.' + suffix;
    }

    public static boolean isAllowedInIdentifier(char c) {
        return c == NAMESPACE_SEPARATOR || validPathChar(c);
    }

    public static boolean isValidPath(String path) {
        if (path == null) return false;
        for (int i = 0; i < path.length(); i++) {
            if (!validPathChar(path.charAt(i))) return false;
        }
        return true;
    }

    public static boolean isValidNamespace(String namespace) {
        if (namespace == null) return false;
        for (int i = 0; i < namespace.length(); i++) {
            if (!validNamespaceChar(namespace.charAt(i))) return false;
        }
        return true;
    }

    public static boolean validPathChar(char c) {
        return c == '/' || validNamespaceChar(c);
    }

    private static boolean validNamespaceChar(char c) {
        return c >= 'a' && c <= 'z' || c >= '0' && c <= '9' || c == '_' || c == '-' || c == '.';
    }

    @Override
    public int compareTo(Identifier other) {
        int order = path.compareTo(other.path);
        return order != 0 ? order : namespace.compareTo(other.namespace);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Identifier id && namespace.equals(id.namespace) && path.equals(id.path);
    }

    @Override
    public int hashCode() {
        return 31 * namespace.hashCode() + path.hashCode();
    }

    @Override
    public String toString() {
        return namespace + NAMESPACE_SEPARATOR + path;
    }
}
