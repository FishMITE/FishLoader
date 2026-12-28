package org.moddedmite.fishloader.builtin.highway.game.serialization;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.CompressedStreamTools;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;
import net.minecraft.NBTTagString;
import net.minecraft.resources.Identifier;
import org.moddedmite.fishloader.builtin.highway.api.dimensions.DimensionManifest;

/** Per SaveHandler. Keep unknown keys and their complete dimension files, never instantiate a substitute. */
public final class RegistryPreservation {
    public interface Access {
        RegistryPreservation highway$preservation();
    }

    private static final Set<String> SUPPORTED = Set.of("minecraft:block","minecraft:item",
            "minecraft:entity_type","minecraft:block_entity_type");
    private RegistrySnapshot retained;
    private List<WorldPreview.Missing> missing;
    private Set<Identifier> offline = Set.of();

    public Set<Identifier> prepare(Path save, Map<Identifier,DimensionManifest.Entry> entries) throws IOException {
        if (!Boolean.getBoolean("fish.dimensions.preserveMissing")) return Set.of();
        var file = save.resolve("level.dat");
        if (Files.notExists(file)) file = save.resolve("level.dat_old");
        if (Files.notExists(file)) return Set.of();
        var root = read(file);
        var absent = WorldRegistryValidator.missing(root);
        if (!absent.isEmpty()) {
            if (entries.isEmpty()) throw new MissingRegistryEntryException("Missing registry entries: "+absent);
            var keys = new HashSet<String>();
            for (var group : absent) {
                if (!SUPPORTED.contains(group.registry()) || group.namespace().equals("minecraft"))
                    throw new MissingRegistryEntryException("Unsupported missing entries: "+group);
                keys.addAll(group.keys());
            }
            var data = root.getCompoundTag("Data");
            var union = RegistrySnapshot.capture().retain(RegistrySnapshot.read(data.getCompoundTag("FishHighway")));
            var check = new NBTTagCompound();
            check.setInteger("DataVersion",10);
            union.write(check);
            RegistrySnapshot.read(check); // including runtime table capacity limits
            data.removeTag("FishHighway");
            if (references(data,keys)) throw new MissingRegistryEntryException("Missing registry key in level.dat or player");
            var blocked = inspect(save,entries,keys);
            retained = union;
            offline = Set.copyOf(blocked);
            missing = absent;
            System.getLogger(getClass().getName()).log(System.Logger.Level.WARNING,
                    "Preserving missing registry entries "+absent+" with offline dimensions "+offline);
        }
        return offline;
    }

    public NBTTagCompound validate(NBTTagCompound root) {
        if (retained==null) return WorldRegistryValidator.validate(root);
        if (!missing.equals(WorldRegistryValidator.missing(root)))
            throw new MissingRegistryEntryException("Registry requirements changed after dimension inspection");
        return root.getCompoundTag("Data");
    }

    public void write(NBTTagCompound data) {
        WorldRegistryValidator.write(data);
        if (retained!=null) retained.write(data.getCompoundTag("FishHighway"));
    }

    private static NBTTagCompound read(Path path) throws IOException {
        if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unsafe world data "+path);
        try (var in = new BufferedInputStream(Files.newInputStream(path))) {
            if (path.getFileName().toString().equals("idcounts.dat"))
                return CompressedStreamTools.read(new DataInputStream(in));
            return CompressedStreamTools.readCompressed(in);
        }
    }

    static boolean references(NBTBase tag,Set<String> keys) {
        if (keys.contains(tag.getName())) return true;
        if (tag instanceof NBTTagString text) return keys.contains(text.data);
        if (tag instanceof NBTTagCompound compound) {
            for (Object child : compound.getTags()) if (references((NBTBase)child,keys)) return true;
        } else if (tag instanceof NBTTagList list) {
            for (int i=0;i<list.tagCount();i++) if (references(list.tagAt(i),keys)) return true;
        }
        return false;
    }

    static Set<Identifier> inspect(Path save,Map<Identifier,DimensionManifest.Entry> entries,
                                   Set<String> keys) throws IOException {
        var directories = new HashMap<Path,Identifier>();
        var blocked = new HashSet<Identifier>();
        for (var pair : entries.entrySet()) {
            var entry = pair.getValue();
            var key = pair.getKey();
            var directory = entry.directory(save,key);
            if (directories.put(directory,key)!=null) throw new IOException("Duplicate dimension path");
            if (!entry.snapshot().isEmpty()) {
                var path = save.resolve("fish-worldgen").resolve(entry.snapshot()+".json");
                if (Files.isSymbolicLink(path.getParent()) || !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)
                        || Files.size(path)>64L<<20) throw new IOException("Unsafe snapshot "+path);
                var bytes = Files.readAllBytes(path);
                if (!RegionStorage.stamp(bytes).equals(entry.snapshot())) throw new IOException("Damaged snapshot "+path);
                var text = new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
                if (keys.stream().anyMatch(text::contains)) blocked.add(key);
            }
        }
        var regions = new HashMap<Path,Identifier>();
        try (var paths = Files.walk(save)) {
            for (var path : (Iterable<Path>)paths::iterator) {
                if (Files.isSymbolicLink(path)) throw new IOException("Unsafe save path "+path);
                if (Files.isDirectory(path)) continue;
                var file = path.getFileName().toString();
                var owner = directories.get(path.getParent().getParent());
                if (file.endsWith(".wal")) {
                    // Do not open a potentially torn header or mutate an offline dimension.
                    mark(blocked,owner,path);
                    continue;
                }
                if (file.endsWith(".mcr") || file.equals("level.dat_new"))
                    throw new IOException("Recover or convert before inspecting "+path);
                if (file.endsWith(".mca")) {
                    var region = path.getParent();
                    if (!region.endsWith("region")) throw new IOException("Unsupported region path "+path);
                    regions.put(region,owner);
                } else if (file.endsWith(".dat") && !path.equals(save.resolve("level.dat"))) {
                    if (references(read(path),keys)) mark(blocked,owner,path);
                }
            }
        }
        for (var pair : regions.entrySet()) {
            var owner = pair.getValue();
            if (blocked.contains(owner)) continue;
            OfflineRegions.convert(pair.getKey(),null,(bytes,x,z) -> {
                if (references(BoundedNbt.parse(bytes),keys)) mark(blocked,owner,pair.getKey());
                return bytes;
            });
        }
        return blocked;
    }

    private static void mark(Set<Identifier> blocked,Identifier owner,Path location) {
        if (owner==null) throw new MissingRegistryEntryException("Missing registry reference outside a custom dimension: "+location);
        blocked.add(owner);
    }
}
