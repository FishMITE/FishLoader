package org.moddedmite.fishloader.builtin;

import com.google.gson.GsonBuilder;
import java.nio.file.*;
import java.util.*;
import org.objectweb.asm.*;

/** Read class files without resolving client or game classes on the build JVM. */
public final class GenerateEventIndex {
    private static final String BASE = "net/neoforged/bus/api/Event";
    private static final String CANCEL = "net/neoforged/bus/api/ICancellableEvent";
    private static final String MOD = "net/neoforged/fml/event/IModBusEvent";

    private record Entry(String type, String bus, boolean cancellable, String environment,
                         Set<String> methods, String legacyCounterpart) {}

    public static void main(String[] args) throws Exception {
        var classes = new TreeMap<String, ClassReader>();
        for (int i = 1; i < args.length; i++) {
            Path root = Path.of(args[i]);
            if (!Files.isDirectory(root)) continue;
            try (var files = Files.walk(root)) {
                for (var path : files.filter(p -> p.toString().endsWith(".class")).toList()) {
                    var reader = new ClassReader(Files.readAllBytes(path));
                    classes.put(reader.getClassName(), reader);
                }
            }
        }
        var events = new ArrayList<Entry>();
        for (var c : classes.values()) {
            if ((c.getAccess() & (Opcodes.ACC_PUBLIC | Opcodes.ACC_ABSTRACT)) != Opcodes.ACC_PUBLIC) continue;
            var chain = new ArrayList<ClassReader>();
            var current = c;
            while (current != null && !BASE.equals(current.getClassName())) {
                chain.add(current);
                if (BASE.equals(current.getSuperName())) break;
                current = classes.get(current.getSuperName());
            }
            if (current == null) continue;
            var markers = new HashSet<String>();
            var methods = new TreeSet<String>();
            for (var parent : chain) {
                Collections.addAll(markers, parent.getInterfaces());
                parent.accept(new ClassVisitor(Opcodes.ASM9) {
                    @Override public MethodVisitor visitMethod(int flags, String name, String desc, String signature, String[] exceptions) {
                        if ((flags & (Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC)) == Opcodes.ACC_PUBLIC
                                && !name.startsWith("<")) methods.add(name + desc);
                        return null;
                    }
                }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
            }
            String name = c.getClassName().replace('/', '.');
            String side = name.contains(".client.") || name.endsWith("TooltipEvent") || name.endsWith("TooltipsEvent")
                    || name.endsWith(".RegisterTooltipAppendersEvent") || name.endsWith(".FMLClientSetupEvent")
                    ? "client" : name.endsWith(".FMLDedicatedServerSetupEvent") ? "dedicated_server" : "common";
            String legacy = switch (name) {
                case "net.neoforged.neoforge.event.CommandEvent" -> "net.xiaoyu233.fml.reload.event.HandleChatCommandEvent";
                case "net.neoforged.neoforge.event.entity.player.PlayerEvent$PlayerLoggedInEvent" -> "net.xiaoyu233.fml.reload.event.PlayerLoggedInEvent";
                default -> null;
            };
            events.add(new Entry(name, markers.contains(MOD) ? "mod" : "game", markers.contains(CANCEL), side, methods, legacy));
        }
        if (events.stream().noneMatch(e -> e.cancellable && e.legacyCounterpart != null)
                || events.stream().noneMatch(e -> e.bus.equals("mod") && e.environment.equals("client")))
            throw new IllegalStateException("Missing event classes");
        Path output = Path.of(args[0]);
        Files.createDirectories(output.getParent());
        Files.writeString(output, new GsonBuilder().setPrettyPrinting().create().toJson(events) + "\n");
    }
}
