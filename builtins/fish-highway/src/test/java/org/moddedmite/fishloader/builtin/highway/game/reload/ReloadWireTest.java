package org.moddedmite.fishloader.builtin.highway.game.reload;
import org.moddedmite.fishloader.builtin.highway.game.resources.DataFiles;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReloadWireTest {
    @Test void onlyCompleteCurrentVersionCanApply() {
        var id = UUID.randomUUID();
        var bytes = new byte[ReloadWire.PART + 3];
        var first = new ReloadWire.Snapshot(new ReloadWire.Version(id,1,DataFiles.digest(bytes)),bytes);
        var next = new ReloadWire.Snapshot(new ReloadWire.Version(id,2,DataFiles.digest(bytes)),bytes);
        var receiver = new ReloadWire();
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(ReloadWire.PART)));
        assertNull(receiver.accept(first.frame(0)));
        assertNull(receiver.accept(next.frame(0)));
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(ReloadWire.PART)));
        assertArrayEquals(bytes, receiver.accept(next.frame(ReloadWire.PART)).body());
        assertThrows(IllegalArgumentException.class, () -> receiver.accept(first.frame(0)));
        var corrupt = new ReloadWire();
        corrupt.accept(first.frame(0));
        bytes[ReloadWire.PART]++;
        assertThrows(IllegalArgumentException.class, () -> corrupt.accept(first.frame(ReloadWire.PART)));
    }
}
