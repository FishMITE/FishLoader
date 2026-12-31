package org.moddedmite.fishloader.classloading;

import com.chocohead.mm.AsmTransformer;
import net.fabricmc.accesswidener.AccessWidenerClassVisitor;
import net.xiaoyu233.fml.FishLoader;
import net.xiaoyu233.fml.mapping.FishMappingResolver;
import net.xiaoyu233.fml.mapping.RuntimeNamespace;
import org.moddedmite.fishloader.diagnostics.dump.ClassDumper;
import org.moddedmite.fishloader.diagnostics.dump.DumpStage;
import org.moddedmite.fishloader.builtin.HighwayConstructors;
import org.moddedmite.fishloader.builtin.HighwayPacketFields;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;
import org.objectweb.asm.tree.ClassNode;

import static org.objectweb.asm.Opcodes.ASM9;

public class FMLClassTransformer {

    public static byte[] transform(String name, byte[] bytes, AsmTransformer asmTransformer) {
        boolean isMinecraftClass = name.startsWith("net.minecraft.") || name.startsWith("com.mojang.blaze3d.") || name.indexOf('.') < 0;
        var classModifier = asmTransformer.getClassModifier(name);
        boolean applyAccessWidener = isMinecraftClass && FishLoader.getAccessWidener().getTargets().contains(name);

        boolean named = FishLoader.getRuntimeNamespace() == RuntimeNamespace.NAMED;
        var resolver = named && isMinecraftClass ? (FishMappingResolver) FishLoader.getMappingResolver() : null;
        String highwayName = resolver != null ? resolver.unmapClassName("intermediary", name) : name;

        boolean packets = HighwayPacketFields.targets(highwayName);
        boolean highway = packets || HighwayConstructors.targets(highwayName);
        if (!applyAccessWidener && !highway && classModifier.isEmpty()) {
            return bytes;
        }

        ClassReader classReader = new ClassReader(bytes);
        ClassWriter classWriter = new ClassWriter(classReader, 0);
        // Access wideners run first. Highway and ClassTinkerers share one mutable tree.
        ClassNode node = highway || classModifier.isPresent() ? new ClassNode() : null;
        ClassVisitor visitor = node != null ? node : classWriter;
        if (applyAccessWidener) {
            visitor = AccessWidenerClassVisitor.createClassVisitor(ASM9, visitor, FishLoader.getAccessWidener());
            FishLoader.LOGGER.debug("[AW] Widened class: {}", name);
        }
        classReader.accept(visitor, 0);
        if (node != null) {
            if (applyAccessWidener) ClassDumper.dumpClassStaged(node, name, DumpStage.ACCESS_WIDENER);
            if (highway) {
                if (resolver != null) {
                    var intermediary = new ClassNode();
                    node.accept(new ClassRemapper(intermediary, remapper(resolver, "named", "intermediary")));
                    if (packets) HighwayPacketFields.apply(intermediary);
                    if (HighwayConstructors.targets(highwayName)) HighwayConstructors.apply(intermediary);
                    node = new ClassNode();
                    intermediary.accept(new ClassRemapper(node, remapper(resolver, "intermediary", "named")));
                } else {
                    if (packets) HighwayPacketFields.apply(node);
                    if (HighwayConstructors.targets(highwayName)) HighwayConstructors.apply(node);
                }
            }
            ClassNode output = node;
            classModifier.ifPresent(modifier -> modifier.accept(output));
            output.accept(classWriter);
        }

        byte[] result = classWriter.toByteArray();
        ClassDumper.dumpClassStaged(result, name, node == null ? DumpStage.ACCESS_WIDENER : DumpStage.CLASS_TINKER);
        return result;
    }

    private static Remapper remapper(FishMappingResolver resolver, String from, String to) {
        return new Remapper(ASM9) {
            @Override
            public String map(String internalName) {
                return resolver.mapClassName(from, to, internalName);
            }

            @Override
            public String mapMethodName(String owner, String name, String descriptor) {
                return resolver.mapMethodName(from, to, owner, name, descriptor);
            }

            @Override
            public String mapFieldName(String owner, String name, String descriptor) {
                return resolver.mapFieldName(from, to, owner, name, descriptor);
            }
        };
    }
}
