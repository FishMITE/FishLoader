package org.moddedmite.fishloader.builtin.highway.game.datagen;

import com.google.common.hash.Hashing;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import net.minecraft.data.PackOutput;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SharedOutputTest {
    @TempDir Path dir;

    private static void write(SharedOutput batch, String owner, Path path, byte value) throws IOException {
        byte[] bytes = {value};
        batch.forProvider(owner).writeIfNeeded(path, bytes, Hashing.sha1().hashBytes(bytes));
    }

    @Test void singleSideCleanupPreservesOtherSideAndHandwrittenResources() throws IOException {
        var output = new PackOutput(dir.resolve("out"));
        var item = output.getOutputFolder().resolve("data/item.json");
        var model = output.getOutputFolder().resolve("assets/model.json");
        var batch = new SharedOutput(output);
        write(batch, "demo/server/items", item, (byte)1);
        write(batch, "demo/client/models", model, (byte)2);
        batch.finish(Set.of("demo/server/items", "demo/client/models"), Set.of(), false);
        var note = Files.writeString(output.getOutputFolder().resolve("note"), "keep");
        var next = new SharedOutput(output);
        assertThrows(IOException.class, () -> next.finish(Set.of(), Set.of("demo/server/"), true));
        assertTrue(Files.exists(item));
        next.finish(Set.of(), Set.of("demo/server/"), false);
        assertFalse(Files.exists(item));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(model));
        assertEquals("keep", Files.readString(note));
    }

    private Path stage(String side, int value) throws IOException {
        Path root = dir.resolve(side);
        var batch = new SharedOutput(new PackOutput(root));
        if (value >= 0) write(batch, "demo/" + side + "/shared", root.resolve("data/shared.json"), (byte)value);
        batch.finish(Set.of(), Set.of("demo/" + side + "/"), false);
        return root;
    }

    @Test void bothSidesRetainOwnershipUntilLastOneDropsTheFile() throws IOException {
        Path target = dir.resolve("combined");
        Path file = target.resolve("data/shared.json");
        SharedOutput.main(new String[]{"--server", stage("server", 1).toString(),
                "--client", stage("client", 1).toString(), "--output", target.toString()});
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(file));
        SharedOutput.main(new String[]{"--server", stage("server", -1).toString(), "--output", target.toString()});
        assertTrue(Files.exists(file));
        SharedOutput.main(new String[]{"--client", stage("client", -1).toString(), "--output", target.toString()});
        assertFalse(Files.exists(file));
    }

    @Test void conflictingOutputsAndValidationNeverPartiallyPublish() throws IOException {
        Path target = dir.resolve("combined");
        Path file = target.resolve("data/shared.json");
        var client = stage("client", 1).toString();
        SharedOutput.main(new String[]{"--client", client, "--output", target.toString()});
        var manifest = dir.resolve(".combined.datagen-cache");
        var original = Files.readAllBytes(manifest);
        var server = stage("server", 2).toString();
        var error = assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--server", server, "--client", client, "--output", target.toString()}));
        assertTrue(error.getMessage().contains("demo/server/shared"));
        assertTrue(error.getMessage().contains("demo/client/shared"));
        assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--server", server, "--output", target.toString()}));
        var changed = stage("client", 3).toString();
        assertThrows(IOException.class, () -> SharedOutput.main(new String[]{
                "--client", changed, "--validate", "--output", target.toString()}));
        assertArrayEquals(original, Files.readAllBytes(manifest));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(file));
    }

    @Test void conflictAndRollback() throws IOException {
        var output = new PackOutput(dir.resolve("out"));
        var batch = new SharedOutput(output);
        var path = output.getOutputFolder().resolve("a");
        write(batch, "p", path, (byte)1);
        assertThrows(IllegalStateException.class, () -> write(batch, "q", path, (byte)0));
        assertThrows(IllegalArgumentException.class, () -> write(batch, "q", dir, (byte)0));
        var stale = output.getOutputFolder().resolve("obsolete");
        write(batch, "p", stale, (byte)4);
        batch.finish(Set.of("p"), Set.of(), false);
        var manifest = dir.resolve(".out.datagen-cache");
        var index = Files.readAllBytes(manifest);
        var blocker = Files.writeString(output.getOutputFolder().resolve("z"), "handwritten");
        var next = new SharedOutput(output);
        write(next, "p", path, (byte)2);
        write(next, "p", stale.resolve("nested/child"), (byte)3);
        write(next, "p", blocker.resolve("child"), (byte)5);
        var failure = assertThrows(IOException.class, () -> next.finish(Set.of("p"), Set.of(), false));
        assertTrue(failure.getMessage().contains(blocker.toString()), failure.toString());
        assertEquals(0, failure.getSuppressed().length);
        assertArrayEquals(index, Files.readAllBytes(manifest));
        assertEquals("handwritten", Files.readString(blocker));
        assertArrayEquals(new byte[]{4}, Files.readAllBytes(stale));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(path));
    }
}
