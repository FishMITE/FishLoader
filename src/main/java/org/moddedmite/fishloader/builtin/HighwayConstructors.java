package org.moddedmite.fishloader.builtin;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Type;
import org.objectweb.asm.Label;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.TypeInsnNode;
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
    private static final String ITEM_LIKE = "net/minecraft/world/level/ItemLike";
    private static final String STACK = ITEM + "Stack";
    private static final String ITEM_CODECS = "org/moddedmite/fishloader/builtin/highway/game/item/ItemCodecs";
    private static final String COMPONENT = "net/minecraft/core/component/";
    private static final String MAP = "L" + COMPONENT + "DataComponentMap;";
    private static final String PROPERTIES = ITEM + "$Properties";
    private static final String ITEM_BASE = "(ILjava/lang/String;I)V";

    private HighwayConstructors() {}

    public static boolean targets(String name) {
        return name.equals("net.minecraft.server.MinecraftServer") || name.equals("net.minecraft.BlockCake") || name.equals("net.minecraft.Potion")
                || name.equals("net.minecraft.ItemBlock") || name.equals("net.minecraft.ItemBow") || name.equals("net.minecraft.ItemArrow")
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
        if (node.name.equals(BLOCK + "Cake") || node.name.equals("net/minecraft/Potion")) {
            replaceTemporaryFood(node, node.name.equals(BLOCK + "Cake"));
            return;
        }
        if (node.name.equals(ITEM + "Block")) {
            addItemBlockMethods(node);
            return;
        }
        if (node.name.equals(ITEM + "Bow") || node.name.equals(ITEM + "Arrow")) {
            addArcheryConstructor(node);
            return;
        }
        if (node.name.equals("net/minecraft/server/MinecraftServer")) {
            var getter = new MethodNode(ACC_PUBLIC, "getAdvancements", "()Lnet/minecraft/server/ServerAdvancementManager;", null, null);
            String data = "org/moddedmite/fishloader/builtin/highway/game/advancements/AdvancementData";
            getter.visitMethodInsn(INVOKESTATIC, data, "current", "()L" + data + ";", false);
            getter.visitMethodInsn(INVOKEVIRTUAL, data, "manager", getter.desc, false);
            getter.visitInsn(ARETURN);
            getter.visitMaxs(1, 1);
            node.methods.add(getter);
            return;
        }
        if (node.name.equals("net/minecraft/ServerPlayer")) {
            // EntityPlayer's runtime mixin owns the instance, including NBT and respawn hooks.
            var getter = new MethodNode(ACC_PUBLIC, "getAdvancements", "()Lnet/minecraft/server/PlayerAdvancements;", null, null);
            getter.visitVarInsn(ALOAD, 0);
            getter.visitMethodInsn(INVOKEVIRTUAL, node.name, "highway$advancementTracker", getter.desc, false);
            getter.visitInsn(ARETURN);
            getter.visitMaxs(1, 1);
            node.methods.add(getter);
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
            addStackMethods(node);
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
            removeGenericFood(node);
            addPropertiesConstructor(node);
        }
        boolean block = BLOCK.equals(node.name);
        if (!block && !ITEM.equals(node.name)) throw new IllegalArgumentException(node.name);
        addItemLike(node);
        addBuiltInRegistryHolder(node);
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
                // Keep the native constructor and its field initialization, but leave slot zero empty.
                int stores = 0;
                for (var insn : numeric.instructions.toArray()) {
                    if (insn.getOpcode() != AASTORE) continue;
                    numeric.instructions.set(insn, new MethodInsnNode(INVOKESTATIC, CONTEXT,
                            block ? "storeBlock" : "storeItem", "([L" + node.name + ";IL" + node.name + ";)V", false));
                    stores++;
                }
                if (stores != 1) throw new IllegalStateException("Unexpected slot writes in " + node.name);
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

    private static void addItemBlockMethods(ClassNode node) {
        String base = "(L" + BLOCK + ";)V";
        String descriptor = "(L" + BLOCK + ";L" + PROPERTIES + ";)V";
        if (constructor(node, descriptor) != null) return;

        // Intercept the biased item argument only, leaving the later blockID read intact.
        var nativeCtor = constructor(node, base);
        if (nativeCtor == null) throw new IllegalStateException("Missing R196 ItemBlock(Block)");
        int matched = 0;
        for (var insn : nativeCtor.instructions) {
            if (insn.getOpcode() == ISUB) {
                nativeCtor.instructions.insert(insn, new MethodInsnNode(INVOKESTATIC, CONTEXT, "blockItemArgument", "(I)I", false));
                matched++;
            }
        }
        if (matched != 1) throw new IllegalStateException("Unexpected R196 ItemBlock slot calculation");

        var ctor = new MethodNode(ACC_PUBLIC, "<init>", descriptor, null, null);
        ctor.visitVarInsn(ALOAD, 2);
        ctor.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "validate", "()Ljava/lang/String;", false);
        ctor.visitInsn(POP);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitVarInsn(ALOAD, 1);
        ctor.visitMethodInsn(INVOKESPECIAL, node.name, "<init>", base, false);
        ctor.visitVarInsn(ALOAD, 0);
        ctor.visitVarInsn(ALOAD, 2);
        ctor.visitMethodInsn(INVOKEVIRTUAL, ITEM, "highway$applyProperties", "(L" + PROPERTIES + ";)V", false);
        ctor.visitInsn(RETURN);
        ctor.visitMaxs(2, 3);
        node.methods.add(ctor);

        var register = new MethodNode(ACC_PUBLIC, "registerBlocks", "(Ljava/util/Map;L" + ITEM + ";)V",
                "(Ljava/util/Map<L" + BLOCK + ";L" + ITEM + ";>;L" + ITEM + ";)V", null);
        register.visitVarInsn(ALOAD, 1);
        register.visitVarInsn(ALOAD, 0);
        register.visitMethodInsn(INVOKEVIRTUAL, node.name, "getBlock", "()L" + BLOCK + ";", false);
        register.visitVarInsn(ALOAD, 2);
        register.visitMethodInsn(INVOKEINTERFACE, "java/util/Map", "put", "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        register.visitInsn(POP);
        register.visitInsn(RETURN);
        register.visitMaxs(3, 3);
        node.methods.add(register);
    }

    // R196 never reads this field. Its initializer creates an unnamed item with no array slot.
    private static void removeGenericFood(ClassNode node) {
        if (!node.fields.removeIf(field -> field.name.equals("genericFood") && field.desc.equals("L" + ITEM + ";"))) return;
        var code = node.methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow().instructions;
        for (var insn : code) {
            if (!(insn instanceof FieldInsnNode put) || put.getOpcode() != PUTSTATIC
                    || !put.owner.equals(ITEM) || !put.name.equals("genericFood")) continue;
            if (!(put.getPrevious() instanceof MethodInsnNode init) || !init.owner.equals(ITEM + "Food")
                    || !init.name.equals("<init>") || !init.desc.equals("()V")
                    || init.getPrevious().getOpcode() != DUP
                    || !(init.getPrevious().getPrevious() instanceof TypeInsnNode allocation)
                    || allocation.getOpcode() != NEW || !allocation.desc.equals(init.owner)) break;
            code.remove(allocation);
            code.remove(init.getPrevious());
            code.remove(init);
            code.remove(put);
            return;
        }
        throw new IllegalStateException("Unexpected R196 Item.genericFood initializer");
    }

    // Keep the original food arguments, effect dispatch, cake metadata and world updates.
    // Only the two non-inventory meals change representation.
    private static void replaceTemporaryFood(ClassNode node, boolean cake) {
        String meals = "org/moddedmite/fishloader/builtin/highway/game/crafting/MealValues";
        String food = "net/minecraft/world/item/crafting/MiteRules$Food";
        String player = "Lnet/minecraft/EntityPlayer;";
        var method = node.methods.stream().filter(m -> m.name.equals(cake ? "tryEatCakeSlice" : "performEffect"))
                .findFirst().orElseThrow();
        var code = method.instructions;
        int changes = 0;
        for (var insn : code.toArray()) {
            if (insn instanceof TypeInsnNode allocation && allocation.getOpcode() == NEW && allocation.desc.equals(ITEM + "Food")) {
                if (allocation.getNext().getOpcode() != DUP) throw new IllegalStateException("Unexpected ItemFood allocation");
                code.remove(allocation.getNext());
                code.remove(allocation);
                changes++;
            } else if (insn instanceof MethodInsnNode call) {
                if (call.owner.equals(meals)) return; // Already enhanced.
                if (call.owner.equals(ITEM + "Food") && call.name.equals("<init>")
                        && call.desc.equals(cake ? "(IIIZZZ)V" : "(IIZZZ)V")) {
                    code.set(call, new MethodInsnNode(INVOKESTATIC, meals, "food",
                            call.desc.substring(0, call.desc.length() - 1) + "L" + food + ";", false));
                    changes++;
                } else if (cake && call.owner.equals(ITEM + "Food")
                        && (call.name.equals("setPlantProduct") || call.name.equals("setAnimalProduct"))) {
                    code.remove(call); // Both product curses are checked in canEatCake.
                    changes++;
                } else if (cake && call.name.equals("canIngest") && call.desc.equals("(Lnet/minecraft/Item;I)Z")) {
                    if (call.getPrevious().getOpcode() != ICONST_0) throw new IllegalStateException("Unexpected cake subtype");
                    code.remove(call.getPrevious());
                    code.set(call, new MethodInsnNode(INVOKESTATIC, meals, "canEatCake", "(" + player + "L" + food + ";)Z", false));
                    changes++;
                } else if (call.name.equals("addFoodValue") && call.desc.equals("(Lnet/minecraft/Item;)V")) {
                    code.set(call, new MethodInsnNode(INVOKESTATIC, meals, "apply", "(" + player + "L" + food + ";)V", false));
                    changes++;
                }
            } else if (insn instanceof FrameNode frame && frame.local != null) {
                java.util.Collections.replaceAll(frame.local, ITEM + "Food", food);
            }
        }
        if (changes != (cake ? 6 : 3)) throw new IllegalStateException("Unexpected R196 meal in " + node.name);
        if (method.localVariables != null) for (var local : method.localVariables)
            if (local.desc.equals("L" + ITEM + "Food;")) local.desc = "L" + food + ";";
    }

    private static void addStackMethods(ClassNode node) {
        String like = "L" + ITEM_LIKE + ";";
        String instance = "net/minecraft/world/item/ItemInstance";
        if (!node.interfaces.contains(instance)) node.interfaces.add(instance);
        if (constructor(node, "(" + like + ")V") != null) return;
        String holder = "Lnet/minecraft/core/Holder;";
        String typed = "Lnet/minecraft/core/Holder<L" + ITEM + ";>;";
        node.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "EMPTY", "L" + STACK + ";", null, null));
        var empty = new MethodNode();
        empty.visitTypeInsn(NEW, STACK);
        empty.visitInsn(DUP);
        empty.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "()V", false);
        empty.visitFieldInsn(PUTSTATIC, STACK, "EMPTY", "L" + STACK + ";");
        var clinit = node.methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow();
        clinit.instructions.insert(empty.instructions);
        clinit.maxStack = Math.max(clinit.maxStack, 2);

        for (String type : List.of(like, holder)) {
            var one = new MethodNode(ACC_PUBLIC, "<init>", "(" + type + ")V",
                    type.equals(holder) ? "(" + typed + ")V" : null, null);
            one.visitVarInsn(ALOAD, 0);
            one.visitVarInsn(ALOAD, 1);
            one.visitInsn(ICONST_1);
            one.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "(" + type + "I)V", false);
            one.visitInsn(RETURN);
            one.visitMaxs(3, 2);
            node.methods.add(one);
        }

        var fromItem = new MethodNode(ACC_PUBLIC, "<init>", "(" + like + "I)V", null, null);
        fromItem.visitVarInsn(ALOAD, 0);
        fromItem.visitVarInsn(ALOAD, 1);
        fromItem.visitMethodInsn(INVOKEINTERFACE, ITEM_LIKE, "asItem", "()L" + ITEM + ";", true);
        fromItem.visitMethodInsn(INVOKEVIRTUAL, ITEM, "builtInRegistryHolder", "()Lnet/minecraft/core/Holder$Reference;", false);
        fromItem.visitVarInsn(ILOAD, 2);
        fromItem.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "(" + holder + "I)V", false);
        fromItem.visitInsn(RETURN);
        fromItem.visitMaxs(3, 3);
        node.methods.add(fromItem);

        // ItemStackMixin initializes the component map from the supplied holder at RETURN.
        var fromHolder = new MethodNode(ACC_PUBLIC, "<init>", "(" + holder + "I)V", "(" + typed + "I)V", null);
        fromHolder.visitVarInsn(ALOAD, 0);
        fromHolder.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "()V", false);
        fromHolder.visitVarInsn(ALOAD, 0);
        fromHolder.visitVarInsn(ALOAD, 1);
        fromHolder.visitMethodInsn(INVOKEINTERFACE, "net/minecraft/core/Holder", "value", "()Ljava/lang/Object;", true);
        fromHolder.visitTypeInsn(CHECKCAST, ITEM);
        fromHolder.visitFieldInsn(GETFIELD, ITEM, "itemID", "I");
        fromHolder.visitFieldInsn(PUTFIELD, STACK, "itemID", "I");
        fromHolder.visitVarInsn(ALOAD, 0);
        fromHolder.visitVarInsn(ILOAD, 2);
        fromHolder.visitFieldInsn(PUTFIELD, STACK, "stackSize", "I");
        fromHolder.visitInsn(RETURN);
        fromHolder.visitMaxs(2, 3);
        node.methods.add(fromHolder);

        var patch = "L" + COMPONENT + "DataComponentPatch;";
        var patched = new MethodNode(ACC_PUBLIC, "<init>", "(" + holder + "I" + patch + ")V",
                "(" + typed + "I" + patch + ")V", null);
        patched.visitVarInsn(ALOAD, 0);
        patched.visitVarInsn(ALOAD, 1);
        patched.visitVarInsn(ILOAD, 2);
        patched.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "(" + holder + "I)V", false);
        patched.visitVarInsn(ALOAD, 0);
        patched.visitVarInsn(ALOAD, 3);
        patched.visitMethodInsn(INVOKEINTERFACE, COMPONENT + "MutableDataComponentHolder", "applyComponents", "(" + patch + ")V", true);
        patched.visitInsn(RETURN);
        patched.visitMaxs(3, 4);
        node.methods.add(patched);

        var count = new MethodNode(ACC_PUBLIC, "count", "()I", null, null);
        count.visitVarInsn(ALOAD, 0);
        count.visitMethodInsn(INVOKEVIRTUAL, STACK, "getCount", "()I", false);
        count.visitInsn(IRETURN);
        count.visitMaxs(1, 1);
        node.methods.add(count);

        String validation = "(L" + STACK + ";)Lcom/mojang/serialization/DataResult;";
        var validate = new MethodNode(ACC_PUBLIC | ACC_STATIC, "validateStrict", validation,
                "(L" + STACK + ";)Lcom/mojang/serialization/DataResult<L" + STACK + ";>;", null);
        validate.visitVarInsn(ALOAD, 0);
        validate.visitMethodInsn(INVOKESTATIC, ITEM_CODECS, "validateStrict", validation, false);
        validate.visitInsn(ARETURN);
        validate.visitMaxs(1, 1);
        node.methods.add(validate);

        var isEmpty = new MethodNode(ACC_PUBLIC, "isEmpty", "()Z", null, null);
        var yes = new Label();
        isEmpty.visitVarInsn(ALOAD, 0);
        isEmpty.visitFieldInsn(GETSTATIC, STACK, "EMPTY", "L" + STACK + ";");
        isEmpty.visitJumpInsn(IF_ACMPEQ, yes);
        isEmpty.visitVarInsn(ALOAD, 0);
        isEmpty.visitFieldInsn(GETFIELD, STACK, "itemID", "I");
        isEmpty.visitJumpInsn(IFEQ, yes);
        isEmpty.visitVarInsn(ALOAD, 0);
        isEmpty.visitFieldInsn(GETFIELD, STACK, "stackSize", "I");
        isEmpty.visitJumpInsn(IFLE, yes);
        isEmpty.visitInsn(ICONST_0);
        isEmpty.visitInsn(IRETURN);
        isEmpty.visitLabel(yes);
        isEmpty.visitFrame(F_SAME, 0, null, 0, null);
        isEmpty.visitInsn(ICONST_1);
        isEmpty.visitInsn(IRETURN);
        isEmpty.visitMaxs(2, 1);
        node.methods.add(isEmpty);

        var getCount = new MethodNode(ACC_PUBLIC, "getCount", "()I", null, null);
        var present = new Label();
        getCount.visitVarInsn(ALOAD, 0);
        getCount.visitMethodInsn(INVOKEVIRTUAL, STACK, "isEmpty", "()Z", false);
        getCount.visitJumpInsn(IFEQ, present);
        getCount.visitInsn(ICONST_0);
        getCount.visitInsn(IRETURN);
        getCount.visitLabel(present);
        getCount.visitFrame(F_SAME, 0, null, 0, null);
        getCount.visitVarInsn(ALOAD, 0);
        getCount.visitFieldInsn(GETFIELD, STACK, "stackSize", "I");
        getCount.visitInsn(IRETURN);
        getCount.visitMaxs(1, 1);
        node.methods.add(getCount);

        var setCount = new MethodNode(ACC_PUBLIC, "setCount", "(I)V", null, null);
        setCount.visitVarInsn(ALOAD, 0);
        setCount.visitVarInsn(ILOAD, 1);
        setCount.visitFieldInsn(PUTFIELD, STACK, "stackSize", "I");
        setCount.visitInsn(RETURN);
        setCount.visitMaxs(2, 2);
        node.methods.add(setCount);
    }

    private static void addItemLike(ClassNode node) {
        if (node.interfaces.contains(ITEM_LIKE)) return;
        node.interfaces.add(ITEM_LIKE);
        var method = new MethodNode(ACC_PUBLIC, "asItem", "()L" + ITEM + ";", null, null);
        if (node.name.equals(BLOCK)) {
            node.fields.add(new FieldNode(ACC_PRIVATE, "item", "L" + ITEM + ";", null, null));
            var cached = new Label();
            method.visitVarInsn(ALOAD, 0);
            method.visitFieldInsn(GETFIELD, BLOCK, "item", "L" + ITEM + ";");
            method.visitJumpInsn(IFNONNULL, cached);
            method.visitVarInsn(ALOAD, 0);
            method.visitVarInsn(ALOAD, 0);
            method.visitMethodInsn(INVOKESTATIC, ITEM, "byBlock", "(L" + BLOCK + ";)L" + ITEM + ";", false);
            method.visitFieldInsn(PUTFIELD, BLOCK, "item", "L" + ITEM + ";");
            method.visitLabel(cached);
            method.visitFrame(F_SAME, 0, null, 0, null);
            method.visitVarInsn(ALOAD, 0);
            method.visitFieldInsn(GETFIELD, BLOCK, "item", "L" + ITEM + ";");
        } else {
            method.visitVarInsn(ALOAD, 0);
            var instance = new MethodNode(ACC_PUBLIC, "getDefaultInstance", "()L" + STACK + ";", null, null);
            instance.visitTypeInsn(NEW, STACK);
            instance.visitInsn(DUP);
            instance.visitVarInsn(ALOAD, 0);
            instance.visitMethodInsn(INVOKESPECIAL, STACK, "<init>", "(L" + ITEM_LIKE + ";)V", false);
            instance.visitInsn(ARETURN);
            instance.visitMaxs(3, 1);
            node.methods.add(instance);
        }
        method.visitInsn(ARETURN);
        method.visitMaxs(2, 1);
        node.methods.add(method);
    }

    private static void addBuiltInRegistryHolder(ClassNode node) {
        String name = "builtInRegistryHolder";
        String holder = "Lnet/minecraft/core/Holder$Reference;";
        String signature = "Lnet/minecraft/core/Holder$Reference<L" + node.name + ";>;";
        if (node.fields.stream().anyMatch(field -> field.name.equals(name) && field.desc.equals(holder))) return;

        // StatList loads achievements referencing Item fields. Block may be reached from
        // the very first Item constructor, before those fields have been initialized.
        String stats = node.name.equals(BLOCK) ? "initBreakableStats" : "initStats";
        var clinit = node.methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow();
        for (var instruction : clinit.instructions) {
            if (instruction instanceof MethodInsnNode call && call.owner.equals("net/minecraft/StatList")
                    && call.name.equals(stats) && call.desc.equals("()V")) {
                call.owner = "org/moddedmite/fishloader/builtin/highway/game/registry/RegistryBootstrap";
            }
        }
        node.fields.add(new FieldNode(ACC_PRIVATE | ACC_FINAL, name, holder, signature, null));
        var getter = new MethodNode(ACC_PUBLIC | ACC_DEPRECATED, name, "()" + holder, "()" + signature, null);
        getter.visitAnnotation("Ljava/lang/Deprecated;", true).visitEnd();
        getter.visitVarInsn(ALOAD, 0);
        getter.visitFieldInsn(GETFIELD, node.name, name, holder);
        getter.visitInsn(ARETURN);
        getter.visitMaxs(1, 1);
        node.methods.add(getter);

        if (node.name.equals(ITEM)) {
            var components = new MethodNode(ACC_PUBLIC, "components", "()" + MAP, null, null);
            components.visitVarInsn(ALOAD, 0);
            components.visitFieldInsn(GETFIELD, ITEM, name, holder);
            components.visitMethodInsn(INVOKEVIRTUAL, "net/minecraft/core/Holder$Reference", "components", "()" + MAP, false);
            components.visitInsn(ARETURN);
            components.visitMaxs(1, 1);
            node.methods.add(components);

            var limit = new MethodNode(ACC_PUBLIC, "getDefaultMaxStackSize", "()I", null, null);
            limit.visitVarInsn(ALOAD, 0);
            limit.visitMethodInsn(INVOKEVIRTUAL, ITEM, "components", "()" + MAP, false);
            limit.visitFieldInsn(GETSTATIC, COMPONENT + "DataComponents", "MAX_STACK_SIZE", "L" + COMPONENT + "DataComponentType;");
            limit.visitInsn(ICONST_1);
            limit.visitMethodInsn(INVOKESTATIC, "java/lang/Integer", "valueOf", "(I)Ljava/lang/Integer;", false);
            limit.visitMethodInsn(INVOKEINTERFACE, COMPONENT + "DataComponentMap", "getOrDefault",
                    "(L" + COMPONENT + "DataComponentType;Ljava/lang/Object;)Ljava/lang/Object;", true);
            limit.visitTypeInsn(CHECKCAST, "java/lang/Integer");
            limit.visitMethodInsn(INVOKEVIRTUAL, "java/lang/Integer", "intValue", "()I", false);
            limit.visitInsn(IRETURN);
            limit.visitMaxs(3, 1);
            node.methods.add(limit);
        }

        // A this(...) chain must allocate precisely once, immediately after super().
        int roots = 0;
        for (var ctor : node.methods) {
            if (!ctor.name.equals("<init>")) continue;
            for (var insn : ctor.instructions) {
                if (!(insn instanceof MethodInsnNode call) || !call.name.equals("<init>")) continue;
                if (call.owner.equals(node.name)) break;
                if (!call.owner.equals(node.superName)) continue;
                var init = new MethodNode();
                init.visitVarInsn(ALOAD, 0);
                init.visitFieldInsn(GETSTATIC, "net/minecraft/core/registries/BuiltInRegistries", node.name.equals(BLOCK) ? "BLOCK" : "ITEM",
                        "Lnet/minecraft/core/DefaultedRegistry;");
                init.visitVarInsn(ALOAD, 0);
                init.visitMethodInsn(INVOKEINTERFACE, "net/minecraft/core/Registry", "createIntrusiveHolder",
                        "(Ljava/lang/Object;)" + holder, true);
                init.visitFieldInsn(PUTFIELD, node.name, name, holder);
                ctor.instructions.insert(call, init.instructions);
                ctor.maxStack = Math.max(ctor.maxStack, 3);
                roots++;
                break;
            }
        }
        if (roots == 0) throw new IllegalStateException("Missing root constructor in " + node.name);
    }

    private static void addPropertiesConstructor(ClassNode node) {
        String descriptor = "(L" + PROPERTIES + ";)V";
        if (constructor(node, descriptor) != null) return;
        node.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "BY_BLOCK", "Ljava/util/Map;",
                "Ljava/util/Map<L" + BLOCK + ";L" + ITEM + ";>;", null));
        var mapping = new MethodNode();
        for (String name : List.of("CODEC", "STREAM_CODEC", "CODEC_WITH_BOUND_COMPONENTS")) {
            boolean stream = name.equals("STREAM_CODEC");
            String type = stream ? "Lnet/minecraft/network/codec/StreamCodec" : "Lcom/mojang/serialization/Codec";
            String signature = type + "<" + (stream ? "Lnet/minecraft/network/RegistryFriendlyByteBuf;" : "")
                    + "Lnet/minecraft/core/Holder<L" + ITEM + ";>;>;";
            node.fields.add(new FieldNode(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, name, type + ";", signature, null));
            mapping.visitFieldInsn(GETSTATIC, ITEM_CODECS, name, type + ";");
            mapping.visitFieldInsn(PUTSTATIC, ITEM, name, type + ";");
        }
        mapping.visitMethodInsn(INVOKESTATIC, "net/neoforged/neoforge/registries/RegistryManager",
                "getBlockItemMap", "()Ljava/util/Map;", false);
        mapping.visitFieldInsn(PUTSTATIC, ITEM, "BY_BLOCK", "Ljava/util/Map;");
        node.methods.stream().filter(m -> m.name.equals("<clinit>")).findFirst().orElseThrow()
                .instructions.insert(mapping.instructions);
        var byBlock = new MethodNode(ACC_PUBLIC | ACC_STATIC, "byBlock", "(L" + BLOCK + ";)L" + ITEM + ";", null, null);
        byBlock.visitFieldInsn(GETSTATIC, ITEM, "BY_BLOCK", "Ljava/util/Map;");
        byBlock.visitVarInsn(ALOAD, 0);
        byBlock.visitFieldInsn(GETSTATIC, "net/minecraft/Items", "AIR", "L" + ITEM + ";");
        byBlock.visitMethodInsn(INVOKEINTERFACE, "java/util/Map", "getOrDefault",
                "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;", true);
        byBlock.visitTypeInsn(CHECKCAST, ITEM);
        byBlock.visitInsn(ARETURN);
        byBlock.visitMaxs(3, 1);
        node.methods.add(byBlock);

        String template = "Lnet/minecraft/world/item/ItemStackTemplate;";
        node.fields.add(new FieldNode(ACC_PRIVATE, "craftingRemainingItem", template, null, null));
        var remainder = new MethodNode(ACC_PUBLIC | ACC_FINAL, "getCraftingRemainder", "()" + template, null, null);
        remainder.visitVarInsn(ALOAD, 0);
        remainder.visitVarInsn(ALOAD, 0);
        remainder.visitFieldInsn(GETFIELD, ITEM, "craftingRemainingItem", template);
        remainder.visitMethodInsn(INVOKESTATIC, PROPERTIES, "craftingRemainder", "(L" + ITEM + ";" + template + ")" + template, false);
        remainder.visitInsn(ARETURN);
        remainder.visitMaxs(2, 1);
        node.methods.add(remainder);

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
        getter.visitMethodInsn(INVOKESTATIC, "org/moddedmite/fishloader/builtin/highway/game/item/NativeItemDefaults",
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
        method.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "descriptionId", "()Ljava/lang/String;", false);
        method.visitFieldInsn(PUTFIELD, ITEM, "highway$description", "Ljava/lang/String;");
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitMethodInsn(INVOKEVIRTUAL, PROPERTIES, "buildComponents", "()" + MAP, false);
        method.visitFieldInsn(PUTFIELD, ITEM, "highway$defaults", MAP);
        method.visitVarInsn(ALOAD, 0);
        method.visitVarInsn(ALOAD, 1);
        method.visitFieldInsn(GETFIELD, PROPERTIES, "craftingRemainingItem", template);
        method.visitFieldInsn(PUTFIELD, ITEM, "craftingRemainingItem", template);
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
        var missing = new HashSet<>(Set.of(BLOCK + ".class", BLOCK + "Cake.class", "net/minecraft/Potion.class", ITEM + ".class", ITEM + "Stack.class", ITEM + "Block.class", ITEM + "Bow.class", ITEM + "Arrow.class",
                "net/minecraft/EntityLivingBase.class", "net/minecraft/DamageSource.class", "net/minecraft/Enchantment.class",
                "net/minecraft/Material.class", "net/minecraft/Curse.class", "net/minecraft/server/MinecraftServer.class", "net/minecraft/ServerPlayer.class", "net/minecraft/EntityPlayer.class",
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
