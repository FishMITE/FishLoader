package org.moddedmite.fishloader.builtin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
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
    private static final String CONTEXT = "org/moddedmite/fishloader/builtin/highway/game/registry/ConstructionContext";
    private static final String BLOCK = "net/minecraft/Block";
    private static final String ITEM = "net/minecraft/Item";
    private static final String COMPONENT = "net/minecraft/core/component/";
    private static final String MAP = "L" + COMPONENT + "DataComponentMap;";
    private static final String PROPERTIES = ITEM + "$Properties";
    private static final String ITEM_BASE = "(ILjava/lang/String;I)V";

    private HighwayConstructors() {}

    public static boolean targets(String name) {
        return name.equals("net.minecraft.ItemBow") || name.equals("net.minecraft.ItemArrow")
                || name.equals("net.minecraft.Enchantment") || name.equals("net.minecraft.Material") || name.equals("net.minecraft.Curse")
                || name.equals("net.minecraft.EntityPlayer") || name.equals("net.minecraft.ServerPlayer") || name.equals("net.minecraft.DamageSource")
                || name.equals("net.minecraft.EntityLivingBase") || name.equals("net.minecraft.World")
                || name.equals("net.minecraft.Chunk") || name.equals("net.minecraft.ItemStack")
                || name.equals("net.minecraft.Entity") || name.equals("net.minecraft.TileEntity")
                || name.equals("net.minecraft.Item$Properties") || name.equals("net.minecraft.Block") || name.equals("net.minecraft.Item");
    }

    private static void addSynchedData(ClassNode node) {
        String data = "net/minecraft/network/syncher/SynchedEntityData";
        String builder = data + "$Builder";
        String descriptor = "L" + data + ";";
        String define = "(L" + builder + ";)V";
        if (node.methods.stream().anyMatch(m -> m.name.equals("getEntityData") && m.desc.equals("()" + descriptor))) return;

        node.fields.add(new FieldNode(ACC_PRIVATE | ACC_FINAL, "highway$entityData", descriptor, null, null));
        var hook = new MethodNode(ACC_PROTECTED, "defineSynchedData", define, null, null);
        hook.visitInsn(RETURN);
        hook.visitMaxs(0, 2);
        node.methods.add(hook);
        var getter = new MethodNode(ACC_PUBLIC, "getEntityData", "()" + descriptor, null, null);
        getter.visitVarInsn(ALOAD, 0);
        getter.visitFieldInsn(GETFIELD, node.name, "highway$entityData", descriptor);
        getter.visitInsn(ARETURN);
        getter.visitMaxs(1, 1);
        node.methods.add(getter);

        // Let the original virtual entityInit finish reserving its watcher slots first.
        for (var ctor : node.methods) {
            if (!ctor.name.equals("<init>")) continue;
            for (var insn : ctor.instructions) {
                if (!(insn instanceof MethodInsnNode call) || !call.name.equals("entityInit")) continue;
                int local = ctor.maxLocals++;
                var init = new MethodNode();
                init.visitTypeInsn(NEW, builder);
                init.visitInsn(DUP);
                init.visitVarInsn(ALOAD, 0);
                init.visitMethodInsn(INVOKESPECIAL, builder, "<init>", "(L" + node.name + ";)V", false);
                init.visitVarInsn(ASTORE, local);
                init.visitVarInsn(ALOAD, 0);
                init.visitVarInsn(ALOAD, local);
                init.visitMethodInsn(INVOKEVIRTUAL, node.name, "defineSynchedData", define, false);
                init.visitVarInsn(ALOAD, 0);
                init.visitVarInsn(ALOAD, local);
                init.visitMethodInsn(INVOKEVIRTUAL, builder, "build", "()" + descriptor, false);
                init.visitFieldInsn(PUTFIELD, node.name, "highway$entityData", descriptor);
                ctor.instructions.insert(call, init.instructions);
                ctor.maxStack = Math.max(ctor.maxStack, 3);
                return;
            }
        }
        throw new IllegalStateException("Missing R196 Entity.entityInit call");
    }

    public static void apply(ClassNode node) {
        apply(node, true);
    }

    private static void apply(ClassNode node, boolean extensions) {
        if (node.name.equals(ITEM + "Bow") || node.name.equals(ITEM + "Arrow")) {
            addArcheryConstructor(node);
            return;
        }
        String extension = switch (node.name) {
            case "net/minecraft/EntityLivingBase" -> "net/neoforged/neoforge/common/extensions/ILivingEntityExtension";
            case "net/minecraft/DamageSource" -> "net/neoforged/neoforge/common/extensions/IDamageSourceExtension";
            case "net/minecraft/Enchantment" -> "net/neoforged/neoforge/common/extensions/IEnchantmentExtension";
            case "net/minecraft/Material" -> "net/neoforged/neoforge/common/extensions/IMaterialExtension";
            case "net/minecraft/Curse" -> "net/neoforged/neoforge/common/extensions/ICurseExtension";
            case ITEM -> "net/neoforged/neoforge/common/extensions/IItemExtension";
            case BLOCK -> "net/neoforged/neoforge/common/extensions/IBlockExtension";
            case "net/minecraft/ServerPlayer" -> "net/neoforged/neoforge/common/extensions/ServerPlayerExtension";
            case "net/minecraft/TileEntity" -> "net/neoforged/neoforge/common/extensions/IBlockEntityExtension";
            case "net/minecraft/EntityPlayer" -> "net/neoforged/neoforge/common/extensions/IPlayerExtension";
            case "net/minecraft/World" -> "net/neoforged/neoforge/common/extensions/ILevelExtension";
            case "net/minecraft/Entity" -> "net/neoforged/neoforge/common/extensions/IEntityExtension";
            case "net/minecraft/ItemStack" -> "net/neoforged/neoforge/common/extensions/IItemStackExtension";
            default -> null;
        };
        if (extensions && extension != null && !node.interfaces.contains(extension)) node.interfaces.add(extension);
        if (node.name.equals("net/minecraft/EntityLivingBase")) return;
        if (node.name.equals("net/minecraft/DamageSource") || node.name.equals("net/minecraft/Enchantment")
                || node.name.equals("net/minecraft/Material") || node.name.equals("net/minecraft/Curse")) return;
        if (node.name.equals("net/minecraft/ServerPlayer") || node.name.equals("net/minecraft/EntityPlayer")) return;
        if (Set.of("net/minecraft/World", "net/minecraft/Chunk", "net/minecraft/Entity", "net/minecraft/TileEntity").contains(node.name)) {
            String holder = "net/neoforged/neoforge/attachment/IAttachmentHolder";
            if (!node.interfaces.contains(holder)) node.interfaces.add(holder);
            String provider = "net/neoforged/neoforge/attachment/SessionData$Provider";
            if (node.name.endsWith("/World") && !node.interfaces.contains(provider)) node.interfaces.add(provider);
            if (node.name.endsWith("/World") || node.name.endsWith("/Chunk")) return;
        }
        if (node.name.equals(ITEM + "Stack")) {
            // The runtime implementations are supplied by ItemStackMixin.
            String holder = COMPONENT + "MutableDataComponentHolder";
            if (!node.interfaces.contains(holder)) node.interfaces.add(holder);
            return;
        }
        if (node.name.equals("net/minecraft/Entity") || node.name.equals("net/minecraft/TileEntity")) {
            boolean tile = node.name.endsWith("/TileEntity");
            if (!tile) addSynchedData(node);
            String result = tile ? "Lnet/minecraft/world/level/block/entity/BlockEntityType"
                    : "Lnet/minecraft/world/entity/EntityType";
            String desc = "()" + result + ";";
            if (node.methods.stream().anyMatch(m -> m.name.equals("getType") && m.desc.equals(desc))) return;
            var method = new MethodNode(ACC_PUBLIC, "getType", desc, "()" + result + "<*>;", null);
            method.visitVarInsn(ALOAD, 0);
            method.visitMethodInsn(INVOKESTATIC, "org/moddedmite/fishloader/builtin/highway/game/entity/EntityBindings",
                    "typeOf", "(L" + node.name + ";)" + result + ";", false);
            method.visitInsn(ARETURN);
            method.visitMaxs(1, 1);
            node.methods.add(method);
            return;
        }
        if (ITEM.equals(node.name) || PROPERTIES.equals(node.name)) {
            if (node.innerClasses.stream().noneMatch(c -> PROPERTIES.equals(c.name))) {
                node.visitInnerClass(PROPERTIES, ITEM, "Properties", ACC_PUBLIC | ACC_STATIC | ACC_FINAL);
            }
            if (PROPERTIES.equals(node.name)) return;
            addPropertiesConstructor(node);
        }
        boolean block = BLOCK.equals(node.name);
        if (!block && !ITEM.equals(node.name)) throw new IllegalArgumentException(node.name);
        if (block) addBlockConstructor(node);
        addDescription(node);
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
            // Only ID-free overloads opt into defaults. Subclasses can still override them.
            overload.visitVarInsn(ALOAD, 0);
            overload.visitMethodInsn(INVOKESTATIC, CONTEXT, "defaultName", "()Ljava/lang/String;", false);
            overload.visitFieldInsn(PUTFIELD, node.name, "unlocalizedName", "Ljava/lang/String;");
            overload.visitVarInsn(ALOAD, 0);
            overload.visitLdcInsn(block ? "block." : "item.");
            overload.visitVarInsn(ALOAD, 0);
            overload.visitFieldInsn(GETFIELD, node.name, "unlocalizedName", "Ljava/lang/String;");
            overload.visitMethodInsn(INVOKEVIRTUAL, "java/lang/String", "concat", "(Ljava/lang/String;)Ljava/lang/String;", false);
            overload.visitFieldInsn(PUTFIELD, node.name, "highway$description", "Ljava/lang/String;");
            String texture = block ? "textureName" : "iconString";
            overload.visitVarInsn(ALOAD, 0);
            overload.visitVarInsn(ALOAD, 0);
            overload.visitFieldInsn(GETFIELD, node.name, texture, "Ljava/lang/String;");
            overload.visitMethodInsn(INVOKESTATIC, CONTEXT, "defaultTexture", "(Ljava/lang/String;)Ljava/lang/String;", false);
            overload.visitFieldInsn(PUTFIELD, node.name, texture, "Ljava/lang/String;");
            overload.visitInsn(RETURN);
            overload.visitMaxs(Math.max(3, local + 1), local);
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

    private static void addBlockConstructor(ClassNode node) {
        String properties = "net/minecraft/world/level/block/state/BlockBehaviour$Properties";
        String descriptor = "(L" + properties + ";)V";
        if (constructor(node, descriptor) != null) return;
        var method = new MethodNode(ACC_PUBLIC, "<init>", descriptor, null, null);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, properties, "validate", "()Lnet/minecraft/Material;", false);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, properties, "constants", "()Lnet/minecraft/BlockConstants;", false);
        method.visitMethodInsn(INVOKESPECIAL, BLOCK, "<init>", "(Lnet/minecraft/Material;Lnet/minecraft/BlockConstants;)V", false);
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 0);
        method.visitMethodInsn(INVOKEVIRTUAL, properties, "apply", "(Lnet/minecraft/Block;)V", false);
        method.visitInsn(RETURN);
        method.visitMaxs(3, 2);
        node.methods.add(method);
    }

    private static void addArcheryConstructor(ClassNode node) {
        String descriptor = "(L" + PROPERTIES + ";)V";
        if (constructor(node, descriptor) != null) return;
        var ctor = new MethodNode(ACC_PUBLIC, "<init>", descriptor, null, null);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitMethodInsn(INVOKESTATIC, CONTEXT, "takeItemId", "()I", false);
        ctor.visitVarInsn(ALOAD, 1);
        ctor.visitInsn(node.name.equals(ITEM + "Arrow") ? ICONST_1 : ICONST_0);
        ctor.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "archeryMaterial", "(Z)Lnet/minecraft/Material;", false);
        ctor.visitMethodInsn(INVOKESPECIAL, node.name, "<init>", "(ILnet/minecraft/Material;)V", false);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitVarInsn(ALOAD, 1);
        ctor.visitMethodInsn(INVOKEVIRTUAL, ITEM, "highway$applyProperties", descriptor, false);
        ctor.visitInsn(RETURN);
        ctor.visitMaxs(4, 2);
        node.methods.add(ctor);
    }

    private static void addPropertiesConstructor(ClassNode node) {
        String descriptor = "(L" + PROPERTIES + ";)V";
        if (constructor(node, descriptor) != null) return;
        node.interfaces.add(COMPONENT + "DataComponentHolder");
        node.fields.add(new FieldNode(ACC_PRIVATE, "highway$defaults", MAP, null, null));
        var getter = new MethodNode(ACC_PUBLIC, "getComponents", "()" + MAP, null, null);
        getter.visitVarInsn(ALOAD, 0);
        getter.visitVarInsn(ALOAD, 0);
        getter.visitFieldInsn(GETFIELD, ITEM, "highway$defaults", MAP);
        getter.visitFieldInsn(GETSTATIC, COMPONENT + "DataComponentMap", "EMPTY", MAP);
        getter.visitMethodInsn(INVOKESTATIC, "java/util/Objects", "requireNonNullElse",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", false);
        getter.visitTypeInsn(CHECKCAST, COMPONENT + "DataComponentMap");
        getter.visitMethodInsn(INVOKESTATIC, "net/neoforged/neoforge/event/ModifyDefaultComponentsEvent",
                "resolve", "(L" + ITEM + ";" + MAP + ")" + MAP, false);
        getter.visitInsn(ARETURN);
        getter.visitMaxs(3, 1);
        node.methods.add(getter);

        var method = new MethodNode(ACC_PUBLIC, "<init>", descriptor, null, null);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "validate", "()Ljava/lang/String;", false);
        method.visitMethodInsn(INVOKESPECIAL, ITEM, "<init>", "(Ljava/lang/String;)V", false);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, ITEM, "highway$applyProperties", descriptor, false);
        method.visitInsn(RETURN);
        method.visitMaxs(2, 2);
        node.methods.add(method);

        method = new MethodNode(ACC_FINAL, "highway$applyProperties", descriptor, null, null);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "buildComponents", "()" + MAP, false);
        method.visitFieldInsn(PUTFIELD, ITEM, "highway$defaults", MAP);
        method.visitVarInsn(ALOAD, 1);
        method.visitVarInsn(ALOAD, 0);
        method.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "apply", "(Lnet/minecraft/Item;)V", false);
        method.visitInsn(RETURN);
        method.visitMaxs(2, 2);
        node.methods.add(method);
    }

    private static void addDescription(ClassNode node) {
        if (node.fields.stream().anyMatch(f -> f.name.equals("highway$description"))) return;
        if (node.methods.stream().anyMatch(m -> m.name.equals("getDescriptionId") && m.desc.equals("()Ljava/lang/String;"))) {
            throw new IllegalStateException("Conflicting getDescriptionId on " + node.name);
        }
        node.fields.add(new FieldNode(ACC_PRIVATE | ACC_SYNTHETIC, "highway$description", "Ljava/lang/String;", null, null));
        var method = new MethodNode(ACC_PUBLIC, "getDescriptionId", "()Ljava/lang/String;", null, null);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 0);
        method.visitFieldInsn(GETFIELD, node.name, "highway$description", "Ljava/lang/String;");
        method.visitMethodInsn(INVOKESTATIC, CONTEXT, "description",
                "(L" + node.name + ";Ljava/lang/String;)Ljava/lang/String;", false);
        method.visitInsn(ARETURN);
        method.visitMaxs(2, 1);
        node.methods.add(method);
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
        var missing = new HashSet<>(Set.of(BLOCK + ".class", ITEM + ".class", ITEM + "Stack.class", ITEM + "Bow.class", ITEM + "Arrow.class",
                "net/minecraft/EntityLivingBase.class", "net/minecraft/DamageSource.class", "net/minecraft/Enchantment.class",
                "net/minecraft/Material.class", "net/minecraft/Curse.class", "net/minecraft/ServerPlayer.class", "net/minecraft/EntityPlayer.class",
                "net/minecraft/World.class", "net/minecraft/Chunk.class", "net/minecraft/Entity.class", "net/minecraft/TileEntity.class"));
        try (var in = new ZipInputStream(Files.newInputStream(input));
             var out = new ZipOutputStream(Files.newOutputStream(output))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) {
                var result = new ZipEntry(entry.getName());
                result.setTime(entry.getTime());
                out.putNextEntry(result);
                if (missing.remove(entry.getName())) {
                    var node = new ClassNode();
                    new ClassReader(in.readAllBytes()).accept(node, 0);
                    apply(node, !Boolean.getBoolean("fish.compileBuiltins"));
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
