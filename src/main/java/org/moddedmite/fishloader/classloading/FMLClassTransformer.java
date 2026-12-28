package org.moddedmite.fishloader.classloading;

import com.chocohead.mm.AsmTransformer;
import net.fabricmc.accesswidener.AccessWidenerClassVisitor;
import net.xiaoyu233.fml.FishLoader;
import org.moddedmite.fishloader.diagnostics.dump.ClassDumper;
import org.moddedmite.fishloader.diagnostics.dump.DumpStage;
import org.moddedmite.fishloader.builtin.HighwayConstructors;
import org.moddedmite.fishloader.builtin.HighwayPacketFields;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

import static org.objectweb.asm.Opcodes.ASM9;

public class FMLClassTransformer {

    public static byte[] transform(String name, byte[] bytes, AsmTransformer asmTransformer) {
        boolean isMinecraftClass = name.startsWith("net.minecraft.") || name.startsWith("com.mojang.blaze3d.") || name.indexOf('.') < 0;
        var classModifier = asmTransformer.getClassModifier(name);
        boolean applyAccessWidener = isMinecraftClass && FishLoader.getAccessWidener().getTargets().contains(name);

        boolean packets = HighwayPacketFields.targets(name);
        boolean highway = packets || HighwayConstructors.targets(name);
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
            if (packets) HighwayPacketFields.apply(node);
            if (HighwayConstructors.targets(name)) HighwayConstructors.apply(node);
            classModifier.ifPresent(modifier -> modifier.accept(node));
            node.accept(classWriter);
        }

        byte[] result = classWriter.toByteArray();
        ClassDumper.dumpClassStaged(result, name, node == null ? DumpStage.ACCESS_WIDENER : DumpStage.CLASS_TINKER);
        return result;
    }
}
