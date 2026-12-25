package org.moddedmite.fishloader.builtin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.objectweb.asm.Opcodes.*;

/** Shared by Knot and the development jar tool. Never resolve game classes in the parent loader. */
public final class HighwayConstructors {
    private static final String CONTEXT = "org/moddedmite/fishloader/builtin/highway/game/ConstructionContext";
    private static final String BLOCK = "net/minecraft/Block";
    private static final String ITEM = "net/minecraft/Item";
    private static final String ITEM_BASE = "(ILjava/lang/String;I)V";

    private HighwayConstructors() {}

    public static boolean targets(String name) {
        return name.equals("net.minecraft.Block") || name.equals("net.minecraft.Item");
    }

    public static void apply(ClassNode node) {
        boolean block = BLOCK.equals(node.name);
        if (!block && !ITEM.equals(node.name)) throw new IllegalArgumentException(node.name);
        var signatures = block ? List.of("(ILnet/minecraft/Material;Lnet/minecraft/BlockConstants;)V")
                : List.of("(ILjava/lang/String;)V", ITEM_BASE, "(ILnet/minecraft/Material;Ljava/lang/String;)V",
                         "(I[Lnet/minecraft/Material;Ljava/lang/String;)V");
        for (String original : signatures) {
            MethodNode numeric = constructor(node, original);
            if (numeric == null) throw new IllegalStateException("Missing MITE constructor " + node.name + original);
            String descriptor = "(" + original.substring(2);
            MethodNode existing = constructor(node, descriptor);
            if (existing != null) {
                // An already enhanced development jar may also be used as a launch input.
                if (existing.instructions.getFirst() instanceof VarInsnNode first && first.getOpcode() == ALOAD
                        && first.getNext() instanceof MethodInsnNode call && CONTEXT.equals(call.owner)
                        && call.name.equals(block ? "takeBlockId" : "takeItemId")) continue;
                throw new IllegalStateException("Conflicting constructor " + node.name + descriptor);
            }

            MethodNode overload = new MethodNode(ACC_PROTECTED, "<init>", descriptor, null, null);
            overload.visitVarInsn(ALOAD, 0);
            overload.visitMethodInsn(INVOKESTATIC, CONTEXT, block ? "takeBlockId" : "takeItemId", "()I", false);
            int local = 1;
            for (Type type : Type.getArgumentTypes(descriptor)) {
                overload.visitVarInsn(type.getOpcode(ILOAD), local);
                local += type.getSize();
            }
            overload.visitMethodInsn(INVOKESPECIAL, node.name, "<init>", original, false);
            overload.visitInsn(RETURN);
            overload.visitMaxs(local + 1, local);
            node.methods.add(overload);

            // R196 only prints CONFLICT before overwriting itemsList. Protect Highway's claimed slots.
            if (block || original.equals(ITEM_BASE)) {
                var guard = new MethodNode();
                guard.visitVarInsn(ILOAD, 1);
                guard.visitMethodInsn(INVOKESTATIC, CONTEXT, block ? "checkBlockWrite" : "checkItemWrite", "(I)V", false);
                numeric.instructions.insert(guard.instructions);
            }
        }
    }

    private static MethodNode constructor(ClassNode node, String descriptor) {
        return node.methods.stream().filter(m -> m.name.equals("<init>") && m.desc.equals(descriptor))
                .findFirst().orElse(null);
    }

    /** Enhance a local, named, access-widened game jar for javac. Never distribute the result. */
    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Expected input.jar output.jar");
        Path input = Path.of(args[0]);
        Path output = Path.of(args[1]);
        if (Files.exists(output) && Files.isSameFile(input, output)) throw new IllegalArgumentException("Same jar");
        Path temporary = Files.createTempFile(output.toAbsolutePath().getParent(), ".highway-", ".jar");
        try {
            enhance(input, temporary);
            Files.move(temporary, output, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void enhance(Path input, Path output) throws IOException {
        var missing = new HashSet<>(Set.of(BLOCK + ".class", ITEM + ".class"));
        try (var in = new ZipInputStream(Files.newInputStream(input));
             var out = new ZipOutputStream(Files.newOutputStream(output))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                var result = new ZipEntry(entry.getName());
                result.setTime(entry.getTime());
                out.putNextEntry(result);
                if (missing.remove(entry.getName())) {
                    var node = new ClassNode();
                    new ClassReader(in.readAllBytes()).accept(node, 0);
                    apply(node);
                    var writer = new ClassWriter(0);
                    node.accept(writer);
                    out.write(writer.toByteArray());
                } else {
                    in.transferTo(out);
                }
                out.closeEntry();
            }
        }
        if (!missing.isEmpty()) throw new IOException("Missing game classes: " + missing);
    }
}
