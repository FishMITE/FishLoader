package org.moddedmite.fishloader.builtin;

import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.VarInsnNode;
import org.objectweb.asm.Opcodes;

import java.util.Map;

import static org.objectweb.asm.Opcodes.ISHL;
import static org.objectweb.asm.Opcodes.ISHR;

/** Widen only the ID operations. All three integral types occupy one JVM stack slot. */
public final class HighwayPacketFields {
    private HighwayPacketFields() {}

    private static final int BLOCK_BITS = 23;
    private static final int BLOCK_MASK = (1 << BLOCK_BITS) - 1;

    // SFX 2001 uses bits 0..22 for the block, 23..26 for metadata, and 27..31 for flags.
    private static final Map<String, String> BREAK_EFFECT = Map.of(
            "net.minecraft.World", "destroyBlock",
            "net.minecraft.EntityAnimalWatcher", "partiallyDestroyBlock",
            "net.minecraft.EntityAIBreakDoor", "updateTask",
            "net.minecraft.ItemInWorldManager", "tryHarvestBlock",
            "net.minecraft.ServerPlayer", "onUpdate",
            "net.minecraft.PlayerControllerMP", "onPlayerDestroyBlock",
            "net.minecraft.RenderGlobal", "playAuxSFX");

    private static void widenBreakEffect(ClassNode node, String name) {
        int shifts = 0, masks = 0;
        boolean render = node.name.endsWith("/RenderGlobal");
        for (var method : node.methods) {
            if (!method.name.equals(name) && !(render && method.name.equals("<clinit>"))) continue;
            for (var insn : method.instructions.toArray()) {
                if (!(insn instanceof IntInsnNode number)) continue;
                if (render && number.operand >= 16 && number.operand <= 20
                        && insn.getNext() instanceof MethodInsnNode call && call.name.equals("getBitValue")) {
                    number.operand += 11;
                } else if (render && number.operand == 4095) {
                    method.instructions.set(number, new LdcInsnNode(BLOCK_MASK));
                    masks++;
                } else if (number.operand == 12 && (insn.getNext().getOpcode() == ISHL
                        || render && insn.getNext().getOpcode() == ISHR)) {
                    number.operand = BLOCK_BITS;
                    shifts++;
                }
            }
        }
        if (shifts != (render || node.name.endsWith("/EntityAIBreakDoor") ? 2 : 1) || masks != (render ? 1 : 0)) {
            throw new IllegalStateException("Unexpected break effect layout " + node.name);
        }
    }

    // Keep R196's terrain sampling. Replace only counts[id] += weight and the initial best ID.
    private static void compactMapSamples(ClassNode node) {
        String helper = "org/moddedmite/fishloader/builtin/highway/game/item/map/MapSamples";
        int updates = 0, selections = 0;
        for (var method : node.methods) {
            if (!method.name.equals("updateMapData")) continue;
            var code = method.instructions;
            for (var op : code.toArray()) {
                if (op.getOpcode() == Opcodes.IASTORE) {
                    var add = op.getPrevious();
                    var load = add.getPrevious().getPrevious();
                    if (add.getOpcode() != Opcodes.IADD || load.getOpcode() != Opcodes.IALOAD
                            || load.getPrevious().getOpcode() != Opcodes.DUP2) {
                        throw new IllegalStateException("Unexpected map sample update");
                    }
                    code.remove(load.getPrevious());
                    code.remove(load);
                    code.remove(add);
                    code.set(op, new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "add", "([III)V", false));
                    updates++;
                } else if (updates == 3 && op instanceof VarInsnNode var && var.var == 32
                        && op.getOpcode() == Opcodes.ISTORE && op.getPrevious().getOpcode() == Opcodes.ICONST_0) {
                    code.set(op.getPrevious(), new VarInsnNode(Opcodes.ALOAD, 24));
                    code.insertBefore(op, new MethodInsnNode(Opcodes.INVOKESTATIC, helper, "winner", "([I)I", false));
                    selections++;
                }
            }
        }
        if (updates != 3 || selections != 1) throw new IllegalStateException("Unexpected R196 map sampling loop");
    }

    public static boolean targets(String name) {
        return switch (name) {
            case "net.minecraft.ItemMap", "net.minecraft.Packet", "net.minecraft.Packet20NamedEntitySpawn",
                 "net.minecraft.Packet23VehicleSpawn", "net.minecraft.Packet53BlockChange",
                 "net.minecraft.Packet54PlayNoteBlock", "net.minecraft.EntityTrackerEntry",
                 "net.minecraft.NetClientHandler", "net.minecraft.EntityMinecart" -> true;
            default -> BREAK_EFFECT.containsKey(name);
        };
    }

    public static void apply(ClassNode node) {
        if (node.name.equals("net/minecraft/ItemMap")) {
            compactMapSamples(node);
            return;
        }
        String effect = BREAK_EFFECT.get(node.name.replace('/', '.'));
        if (effect != null) {
            widenBreakEffect(node, effect);
            return;
        }
        if (node.name.endsWith("/EntityTrackerEntry") || node.name.endsWith("/NetClientHandler")
                || node.name.endsWith("/EntityMinecart")) {
            for (var method : node.methods) {
                if (!switch (method.name) {
                    case "getPacketForThisEntity", "handleVehicleSpawn", "getDisplayTile", "getDisplayTileData",
                         "setDisplayTile", "setDisplayTileData" -> true;
                    default -> false;
                }) continue;
                for (var insn : method.instructions) {
                    if (insn instanceof LdcInsnNode mask && Integer.valueOf(65535).equals(mask.cst)) mask.cst = BLOCK_MASK;
                    if (insn instanceof IntInsnNode shift && shift.operand == 16
                            && (insn.getNext().getOpcode() == ISHL || insn.getNext().getOpcode() == ISHR))
                        shift.operand = BLOCK_BITS;
                }
            }
            return;
        }
        boolean stack = node.name.equals("net/minecraft/Packet");
        boolean note = node.name.endsWith("/Packet54PlayNoteBlock");
        boolean block = note || node.name.endsWith("/Packet53BlockChange");
        int reads = 0, writes = 0;
        for (var method : node.methods) {
            if (block && method.name.equals("getPacketSize")) {
                for (var insn : method.instructions) {
                    if (insn instanceof IntInsnNode size) size.operand = note ? 16 : 14;
                }
            }
            int skip = note ? 1 : 0;
            boolean read = method.name.equals(stack ? "readItemStack" : "readPacketData");
            boolean write = method.name.equals(stack ? "writeItemStack" : "writePacketData");
            if (!read && !write) continue;
            for (var insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (read && call.owner.equals("java/io/DataInput") && call.name.equals("readShort")) {
                    if (skip-- > 0) continue;
                    call.name = "readInt";
                    call.desc = "()I";
                    reads++;
                    break;
                }
                if (write && call.owner.equals("java/io/DataOutput") && call.name.equals("writeShort")) {
                    if (skip-- > 0) continue;
                    call.name = "writeInt";
                    // Both the null marker and the item ID precede the subtype.
                    if (++writes == (stack ? 2 : 1)) break;
                }
            }
        }
        if (reads != 1 || writes != (stack ? 2 : 1)) {
            throw new IllegalStateException("Unexpected Highway packet layout " + node.name);
        }
    }
}
