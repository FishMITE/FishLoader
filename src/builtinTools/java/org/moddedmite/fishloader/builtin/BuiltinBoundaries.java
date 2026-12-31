package org.moddedmite.fishloader.builtin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/** Validate the assembled class graph without resolving or initializing any application class. */
final class BuiltinBoundaries {
    private record Owner(BuiltinModule module, boolean exported, Set<String> grants, ClassReader reader) {}

    private final Path shared;
    private final Path mixinApi;
    private final MixinOwnership mixins;
    private final Map<String, Path> parents = new HashMap<>();
    private final Map<String, Owner> classes = new HashMap<>();
    private final Map<String, Set<String>> members = new HashMap<>();
    private final Set<String> errors = new TreeSet<>();

    BuiltinBoundaries(Path shared, Path mixinApi, MixinOwnership mixins) {
        this.shared = shared;
        this.mixinApi = mixinApi;
        this.mixins = mixins;
    }

    void parent(Path root) throws IOException {
        if (!Files.isDirectory(root)) return;
        try (var files = Files.walk(root)) {
            for (var file : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                String name = root.relativize(file).toString().replace('\\', '/');
                name = name.substring(0, name.length() - ".class".length()).replace('/', '.');
                if (parents.putIfAbsent(name, file) != null) throw new IOException("Duplicate loader class " + name);
            }
        }
    }

    void module(BuiltinModule mod, Path main, Path api, Set<String> grants) throws IOException {
        for (String grant : grants) {
            String name = grant.substring(0, grant.indexOf('#'));
            if (!members.containsKey(name) && parents.containsKey(name)) {
                members.put(name, declaredMembers(parents.get(name)));
            }
            if (!members.containsKey(name) || !(grant.endsWith("#-") || members.get(name).contains(grant))) {
                errors.add(mod.id() + ": stale grant " + grant + " (gradle/modules/builtin-access.gradle)");
            }
        }
        collect(mod, main, false, grants);
        collect(mod, api, true, grants);
        for (String name : BuiltinExports.names()) {
            if (!mod.id().equals(BuiltinExports.owner(name).module())) continue;
            var owner = classes.get(name);
            if (owner == null || owner.module != mod) errors.add("Missing " + mod.id() + " export " + name);
        }
    }

    private void collect(BuiltinModule mod, Path root, boolean exported, Set<String> grants) throws IOException {
        if (!Files.isDirectory(root)) return;
        String prefix = mod.gamePackage().substring(0, mod.gamePackage().length() - "game.".length());
        try (var files = Files.walk(root)) {
            for (var file : files.filter(Files::isRegularFile).sorted().toList()) {
                if (!file.toString().endsWith(".class")) throw new IOException(mod.id() + " cannot bundle " + file);
                var reader = new ClassReader(Files.readAllBytes(file));
                String name = reader.getClassName().replace('/', '.');
                String location = mod.id() + "/builtin.json: " + name;
                boolean legacy = mod.legacyClasses().containsKey(name.split("[$]", 2)[0]);
                var export = BuiltinExports.owner(name);
                boolean owned = export != null && export.module().equals(mod.id());
                boolean shared = owned && export.parent();
                if (!file.equals(root.resolve(reader.getClassName() + ".class"))
                        || (!legacy && !owned && !name.startsWith(prefix))
                        || exported != (shared || name.startsWith(prefix + "api."))) {
                    errors.add(location + " in wrong package or source set: " + file);
                }
                var owner = new Owner(mod, exported, grants, reader);
                if (parents.containsKey(name) || classes.putIfAbsent(name, owner) != null) {
                    errors.add(location + " duplicate class");
                }
            }
        }
    }

    void verify() throws IOException {
        classes.forEach((name, owner) -> {
            // A full visitor is needed for code, annotations, generic signatures and bootstrap handles.
            var references = new References();
            owner.reader.accept(new ClassRemapper(new ClassWriter(0), references), 0);
            for (String target : references.types) {
                String reason = violation(owner, target);
                if (reason != null) errors.add(owner.module.id() + "/builtin.json: " + name + " -> " + target + ": " + reason);
            }
            for (String access : references.members) {
                String type = access.substring(0, access.indexOf('#'));
                // javac can name a subclass for inherited JDK methods, e.g. VideoOption.ordinal().
                if (members.containsKey(type) && members.get(type).contains(access) && !owner.grants.contains(access)) {
                    errors.add(owner.module.id() + "/builtin.json: " + name + " -> " + access + ": ungranted member");
                }
            }
        });
        if (!errors.isEmpty()) throw new IOException(String.join("\n", errors));
    }

    private boolean internal(String name) {
        String path = name.replace('.', '/') + ".class";
        return parents.containsKey(name) && !Files.isRegularFile(shared.resolve(path))
                && !Files.isRegularFile(mixinApi.resolve(path));
    }

    private String violation(Owner source, String name) {
        var target = classes.get(name);
        if (source.exported) {
            if (source.module.id().equals("fish-resource")) {
                String owner = source.reader.getClassName();
                if (name.startsWith("com.mojang.serialization.")) return null;
                if (owner.equals("net/minecraft/world/flag/FeatureFlagSet") && name.equals("it.unimi.dsi.fastutil.HashCommon")) return null;
                // RecordCodecBuilder groups one field for the filter section and two for each pattern.
                if (owner.equals("net/minecraft/server/packs/resources/ResourceFilterSection")
                        || owner.equals("net/minecraft/util/IdentifierPattern")) {
                    if (name.equals("com.mojang.datafixers.Products")
                            || name.equals("com.mojang.datafixers.kinds.App")
                            || name.equals("com.mojang.datafixers.kinds.Applicative")
                            || name.equals(owner.endsWith("ResourceFilterSection")
                                    ? "com.mojang.datafixers.Products$P1" : "com.mojang.datafixers.Products$P2")) return null;
                }
                if (owner.startsWith("net/minecraft/util/StringRepresentable$")
                        && name.equals("com.mojang.datafixers.util.Pair")) return null;
                if ((owner.equals("org/moddedmite/fishloader/builtin/resource/api/ResourceCodecs")
                        || owner.equals("net/minecraft/server/packs/metadata/pack/PackFormat$IntermediaryFormat"))
                        && switch (name) {
                            case "com.mojang.datafixers.Products", "com.mojang.datafixers.Products$P2",
                                 "com.mojang.datafixers.Products$P3", "com.mojang.datafixers.util.Function3",
                                 "com.mojang.datafixers.Products$P4", "com.mojang.datafixers.util.Function4",
                                 "com.mojang.datafixers.kinds.App", "com.mojang.datafixers.kinds.Applicative",
                                 "com.mojang.datafixers.util.Pair", "com.mojang.datafixers.util.Either" -> true;
                            default -> false;
                        }) return null;
                // The shared language reader consumes StrictJsonParser's tree. Only shared resource types and JDK collections cross the boundary.
                if (owner.equals("org/moddedmite/fishloader/builtin/resource/api/LanguageFile")
                        && (name.equals("com.google.gson.JsonElement") || name.equals("com.google.gson.JsonObject"))) return null;
                if ((owner.equals("net/minecraft/util/StrictJsonParser")
                        || owner.equals("net/minecraft/DetectedVersion")
                        || owner.startsWith("net/minecraft/server/packs/resources/ResourceMetadata"))
                        && name.startsWith("com.google.gson.")) return null;
            }
            if (source.module.id().equals("fish-highway") && name.startsWith("net.neoforged.bus.api.")) return null;
            // Registry-aware stream codecs use the same JSON representation as RegistryOps.
            if (source.module.id().equals("fish-highway")
                    && source.reader.getClassName().equals("net/minecraft/network/codec/ByteBufCodecs")
                    && (name.equals("com.google.gson.JsonElement") || name.equals("com.google.gson.JsonParser"))) return null;
            // ICondition exposes JSON helpers shared by game loaders and standalone data providers.
            if (source.module.id().equals("fish-highway")
                    && source.reader.getClassName().equals("net/neoforged/neoforge/common/conditions/ICondition")
                    && (name.equals("com.google.gson.JsonElement") || name.equals("com.google.gson.JsonObject")
                    || name.equals("com.google.gson.JsonParseException"))) return null;
            if (source.module.id().equals("fish-highway")) {
                String owner = source.reader.getClassName();
                if ((owner.equals("net/minecraft/core/MappedRegistry") || owner.startsWith("net/minecraft/core/MappedRegistry$"))
                        && (name.equals("com.google.common.collect.ImmutableMap")
                        || name.equals("com.google.common.collect.ImmutableMap$Builder")
                        || name.equals("com.google.common.collect.ImmutableCollection"))) return null;
                if (owner.startsWith("net/minecraft/core/component/DataComponentLookup")
                        && (name.startsWith("com.google.common.collect.ImmutableMultimap")
                        || name.equals("com.google.common.collect.Multimap"))) return null;
                if (owner.equals("net/minecraft/util/DependencySorter")
                        && (name.equals("com.google.common.collect.Multimap")
                        || name.equals("com.google.common.collect.HashMultimap"))) return null;
                if (owner.equals("net/minecraft/core/HolderGetter") && name.equals("com.mojang.datafixers.DataFixUtils")) return null;
                if (owner.startsWith("net/minecraft/server/packs/resources/Resource") && name.startsWith("com.google.gson.")) return null;
                if ((owner.equals("net/minecraft/core/HolderLookup$Provider") || owner.equals("net/minecraft/resources/RegistryOps")
                        || owner.equals("net/minecraft/tags/TagLoader")) && name.equals("com.google.gson.JsonElement")) return null;
                if (owner.equals("net/minecraft/core/Holder$Reference")
                        && (name.equals("it.unimi.dsi.fastutil.objects.ReferenceSet")
                        || name.equals("it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet"))) return null;
                if (owner.startsWith("net/minecraft/tags/TagNetworkSerialization")
                        && name.startsWith("it.unimi.dsi.fastutil.ints.")) return null;
                if (owner.equals("net/minecraft/tags/TagKey")
                        && (name.equals("com.google.common.collect.Interner")
                        || name.equals("com.google.common.collect.Interners"))) return null;
                // RecordCodecBuilder uses the DFU applicative products for one through four fields.
                if ((owner.equals("net/minecraft/tags/TagEntry") || owner.equals("net/minecraft/tags/TagFile")
                        || owner.equals("net/minecraft/advancements/predicates/TagPredicate")
                        || owner.equals("net/minecraft/util/ExtraCodecs")
                        || owner.equals("net/minecraft/server/packs/OverlayMetadataSection")
                        || owner.equals("net/minecraft/server/packs/OverlayMetadataSection$OverlayEntry$IntermediateEntry")
                        || owner.equals("net/neoforged/neoforge/registries/holdersets/NotHolderSet$Type"))
                        && switch (name) {
                            case "com.mojang.datafixers.Products", "com.mojang.datafixers.Products$P1",
                                 "com.mojang.datafixers.Products$P2", "com.mojang.datafixers.Products$P4",
                                 "com.mojang.datafixers.util.Function4",
                                 "com.mojang.datafixers.Products$P3", "com.mojang.datafixers.kinds.App",
                                 "com.mojang.datafixers.kinds.Applicative", "com.mojang.datafixers.util.Function3" -> true;
                            default -> false;
                        }) return null;
            }
            if (source.module.id().equals("fish-highway")
                    && Set.of("net/minecraft/util/ARGB", "net/minecraft/util/ExtraCodecs").contains(source.reader.getClassName())
                    && Set.of("org.joml.Vector3f", "org.joml.Vector3fc", "org.joml.Vector4f", "org.joml.Vector4fc").contains(name)) return null;
            if (source.module.id().equals("fish-highway") && (name.startsWith("com.mojang.serialization.")
                    || name.equals("com.mojang.datafixers.util.Pair") || name.equals("com.mojang.datafixers.util.Either"))) {
                return null;
            }
            if (source.module.id().equals("conditional-mixin")
                    && (name.startsWith("org.spongepowered.asm.mixin.extensibility.")
                    || name.startsWith("org.spongepowered.asm.service.")
                    || name.equals("org.spongepowered.asm.util.Annotations")
                    || name.equals("org.objectweb.asm.Type")
                    || name.equals("org.objectweb.asm.tree.AnnotationNode")
                    || name.equals("org.objectweb.asm.tree.ClassNode")
                    || name.startsWith("org.apache.logging.log4j.")
                    || name.equals("net.fabricmc.loader.util.version.VersionParsingException"))) {
                return null;
            }
            if (target != null && target.exported && (source.module == target.module
                    || source.module.id().equals("fish-highway") && target.module.id().equals("fish-resource")
                    && source.module.depends().containsKey(target.module.id()))) return null;
            String path = name.replace('.', '/') + ".class";
            if (Files.isRegularFile(shared.resolve(path)) || ClassLoader.getPlatformClassLoader().getResource(path) != null) {
                return null;
            }
            return "API may reference only its own exports, shared API and JDK";
        }
        if (target == null) {
            if (source.module.id().equals("mixinextras") && name.startsWith("org.spongepowered.asm.")) return null;
            if (internal(name) && source.grants.stream().noneMatch(g -> g.startsWith(name + "#"))) {
                return "ungranted Loader class";
            }
            if (!parents.containsKey(name) && name.startsWith("org.moddedmite.fishloader.builtin.")) {
                return "missing builtin class";
            }
            return null;
        }
        if (source.module == target.module) return null;
        if (target.module.id().equals("mixinextras")) return null;
        if (mixins.isMixin(name)) return "cross-module Mixin";
        if (!target.exported) return "private implementation of " + target.module.id();
        if (!source.module.depends().containsKey(target.module.id())) return "missing direct dependency on " + target.module.id();
        return null;
    }

    private static String method(String name, String descriptor) {
        return name + Arrays.stream(Type.getArgumentTypes(descriptor))
                .map(Type::getClassName).collect(Collectors.joining(",", "(", ")"));
    }

    // Verify the grant still names a real declaration, including fields folded away by javac.
    private static Set<String> declaredMembers(Path file) throws IOException {
        var reader = new ClassReader(Files.readAllBytes(file));
        String prefix = reader.getClassName().replace('/', '.') + "#";
        var result = new HashSet<String>();
        reader.accept(new ClassVisitor(Opcodes.ASM9) {
            @Override public FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                result.add(prefix + name);
                return null;
            }
            @Override public MethodVisitor visitMethod(int access, String name, String desc, String signature, String[] exceptions) {
                result.add(prefix + method(name, desc));
                return null;
            }
        }, ClassReader.SKIP_CODE);
        return result;
    }

    private static final class References extends Remapper {
        final Set<String> types = new HashSet<>();
        final Set<String> members = new HashSet<>();

        References() { super(Opcodes.ASM9); }

        @Override public String map(String name) {
            types.add(name.replace('/', '.'));
            return name;
        }

        @Override public String mapFieldName(String owner, String name, String descriptor) {
            members.add(owner.replace('/', '.') + "#" + name);
            return name;
        }

        @Override public String mapMethodName(String owner, String name, String descriptor) {
            members.add(owner.replace('/', '.') + "#" + method(name, descriptor));
            return name;
        }
    }
}
