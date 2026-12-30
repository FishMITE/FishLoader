package org.moddedmite.fishloader.builtin.highway.game.events;

import org.moddedmite.fishloader.builtin.highway.api.diagnostics.HighwayDebug;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.loader.api.ModContainer;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.IModBusEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.moddedmite.fishloader.api.Loader;
import org.moddedmite.fishloader.api.event.ModEvents;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.AnnotationNode;

/** Inspect class annotations before resolving any side-specific subscriber class. */
public final class EventBootstrap implements Consumer<List<ModContainer>> {
    @Override
    public void accept(List<ModContainer> mods) {
        net.minecraft.core.registries.BuiltInRegistries.bootStrap();
        ModEvents.initialize(mods.stream().map(mod -> mod.getMetadata().getId()).toList());
        var seen = new HashSet<String>();
        for (var mod : mods) {
            if ("builtin".equals(mod.getMetadata().getType())) continue;
            String id = mod.getMetadata().getId();
            for (Path root : mod.getRootPaths()) {
                try (var paths = Files.walk(root)) {
                    for (Path file : paths.filter(p -> p.toString().endsWith(".class"))
                            .filter(p -> !root.relativize(p).startsWith("META-INF")).sorted().toList()) {
                        scan(id, file, seen);
                    }
                } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError ex) {
                    throw new IllegalStateException("Subscriber discovery failed for " + id + " in " + root, ex);
                }
            }
        }
    }

    private void scan(String id, Path file, Set<String> seen) throws IOException, ReflectiveOperationException {
        // Ignore methods, fields and unrelated annotations on the common non-subscriber path.
        var node = new ClassVisitor(Opcodes.ASM9) {
            AnnotationNode subscriber;
            String name;

            @Override
            public void visit(int version, int access, String name, String signature, String parent, String[] interfaces) {
                this.name = name;
            }

            @Override
            public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                if (!visible || !descriptor.equals(Type.getDescriptor(EventBusSubscriber.class))) return null;
                subscriber = new AnnotationNode(descriptor);
                return subscriber;
            }
        };
        new ClassReader(Files.readAllBytes(file)).accept(node,
                ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (node.subscriber == null) return;
        var values = node.subscriber.values;
        for (int i = 0; values != null && i < values.size(); i += 2) {
            Object value = values.get(i + 1);
            if ("modid".equals(values.get(i)) && !"".equals(value) && !id.equals(value)) return;
            if ("value".equals(values.get(i)) && ((List<?>) value).stream().noneMatch(side ->
                    ((String[]) side)[1].equals(Loader.getInstance().getEnvironmentType().name()))) return;
        }
        if (!seen.add(node.name)) return;
        Class<?> type = Class.forName(node.name.replace('/', '.'), false, getClass().getClassLoader());
        for (Method method : Arrays.stream(type.getDeclaredMethods()).sorted(Comparator.comparing(Method::toString)).toList()) {
            var sub = method.getAnnotation(SubscribeEvent.class);
            if (sub == null) continue;
            if (!Modifier.isStatic(method.getModifiers()) || method.getParameterCount() != 1
                    || method.getReturnType() != void.class || !method.trySetAccessible())
                throw new IllegalArgumentException("Expected static void subscriber " + method);
            var event = method.getParameterTypes()[0].asSubclass(Event.class);
            if (Modifier.isAbstract(event.getModifiers()))
                throw new IllegalArgumentException("Subscribe to a concrete event in " + method);
            boolean local = IModBusEvent.class.isAssignableFrom(event);
            var bus = local ? ModEvents.get(id) : NeoForge.EVENT_BUS;
            var handle = java.lang.invoke.MethodHandles.lookup().unreflect(method);
            bus.addListener(sub.priority(), sub.receiveCanceled(), event, instance -> {
                try {
                    handle.invoke(instance);
                } catch (Error error) {
                    throw error;
                } catch (Throwable failure) {
                    throw new IllegalStateException(id + " subscriber " + method, failure);
                }
            });
            if (HighwayDebug.EVENTS.enabled()) {
                System.out.println("[fish-highway] mod=%s bus=%s event=%s priority=%s receiveCanceled=%s handler=%s#%s".formatted(
                        id, local ? "mod" : "game", event.getName(), sub.priority(), sub.receiveCanceled(),
                        type.getName(), method.getName()));
            }
        }
    }
}
