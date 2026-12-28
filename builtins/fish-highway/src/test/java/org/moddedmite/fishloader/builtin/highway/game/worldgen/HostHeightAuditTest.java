package org.moddedmite.fishloader.builtin.highway.game.worldgen;

import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class HostHeightAuditTest {
    @Test void mapped196() throws Exception {
        audit("r196", Path.of(net.minecraft.World.class.getProtectionDomain().getCodeSource().getLocation().toURI()));
    }

    @Test void mapped195() throws Exception {
        String path = System.getProperty("fish.test.mapped195");
        assumeTrue(path != null, "R195 未测，缺少 -Pfish.test.mapped195");
        audit("r195", Path.of(path));
    }

    private static boolean matches(Instruction instruction, String anchor) {
        return switch (anchor.charAt(0)) {
            case '#' -> instruction instanceof ConstantInstruction c &&
                    Integer.valueOf(anchor.substring(1)).equals(c.constantValue());
            case '$' -> instruction instanceof ConstantInstruction c &&
                    Double.valueOf(anchor.substring(1)).equals(c.constantValue());
            case '@' -> instruction instanceof InvokeInstruction call &&
                    call.name().equalsString(anchor.substring(1));
            default -> instruction.opcode().name().equals(anchor);
        };
    }

    private static void audit(String version, Path jar) throws Exception {
        // A previously unseen host is compared against the candidate sites, never silently accepted.
        var table = HostHeightAuditTest.class.getResource("/worldgen-m0/" + version + ".tsv");
        boolean reviewed = table != null;
        if (!reviewed) table = HostHeightAuditTest.class.getResource("/worldgen-m0/r196.tsv");
        var models = new HashMap<String,ClassModel>();
        var errors = new ArrayList<String>();
        var report = Files.createDirectories(Path.of("../reports/worldgen-m0")).resolve(version + ".tsv");
        try (var host = new JarFile(jar.toFile());
             var input = new BufferedReader(new InputStreamReader(table.openStream(), java.nio.charset.StandardCharsets.UTF_8));
             var out = Files.newBufferedWriter(report)) {
            out.write(input.readLine() + "\tactual\n");
            for (String line : input.lines().toList()) {
                var fields = line.split("\t");
                String path = "net/minecraft/" + fields[0] + ".class";
                var entry = host.getJarEntry(path);
                if (entry != null && !models.containsKey(path)) {
                    try (var in = host.getInputStream(entry)) {
                        models.put(path, ClassFile.of().parse(in.readAllBytes()));
                    }
                }
                long hits = entry == null ? -1 : models.get(path).methods().stream()
                        .filter(m -> m.methodName().equalsString(fields[1]) && m.methodType().equalsString(fields[2]))
                        .flatMap(m -> m.code().stream()).flatMap(CodeModel::elementStream)
                        .filter(e -> e instanceof Instruction i && matches(i, fields[3])).count();
                out.write(line + "\t" + hits + "\n");
                if (hits != Integer.parseInt(fields[4])) errors.add(line + " actual=" + hits);
            }
        }
        assertFalse(models.isEmpty());
        assertTrue(errors.isEmpty(), () -> version + " " + jar + "\n" + String.join("\n", errors));
        assertTrue(reviewed, "Review host-specific baseline before enabling " + version + " " + report);
    }
}
